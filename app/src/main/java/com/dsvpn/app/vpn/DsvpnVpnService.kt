package com.dsvpn.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.dsvpn.app.MainActivity
import com.dsvpn.app.R
import com.dsvpn.app.data.PskStore
import com.dsvpn.app.data.ProfileRepository
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import dagger.hilt.android.AndroidEntryPoint
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@AndroidEntryPoint
class DsvpnVpnService : VpnService(), TunnelConnection.Callbacks {

    @Inject lateinit var profileRepository: ProfileRepository

    @Inject lateinit var pskStore: PskStore

    @Inject lateinit var tunnelState: TunnelState

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var connection: TunnelConnection? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private var profile: VpnProfile? = null

    private val tearingDown = AtomicBoolean(false)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                stopTunnel(DisconnectInfo.Code.STOPPED_BY_USER, "Stopped by user")
                return START_NOT_STICKY
            }

            else -> {
                val profileId = intent?.getStringExtra(EXTRA_PROFILE_ID)
                if (profileId == null) {
                    stopTunnel(DisconnectInfo.Code.MISSING_CONFIGURATION, "No profile selected")
                    return START_NOT_STICKY
                }
                startTunnel(profileId)
            }
        }
        return START_NOT_STICKY
    }

    private fun startTunnel(profileId: String) {
        if (connection != null) {
            Log.i(TAG, "already running")
            return
        }
        tearingDown.set(false)
        tunnelState.clearDisconnect()
        tunnelState.update(ConnectionState.Connecting)

        // Foreground first: on API 26+ we have a few seconds to call this or the
        // system kills us, and connecting can take much longer than that.
        startForegroundNotification(ConnectionState.Connecting, profileName = null)

        scope.launch { connect(profileId) }
    }

    private suspend fun connect(profileId: String) {
        val profile = profileRepository.getProfile(profileId)
        if (profile == null) {
            stopTunnel(DisconnectInfo.Code.MISSING_CONFIGURATION, "Profile $profileId not found")
            return
        }
        this.profile = profile
        startForegroundNotification(ConnectionState.Connecting, profile.name)

        val psk = pskStore.load(profileId)
        if (psk == null) {
            stopTunnel(DisconnectInfo.Code.MISSING_KEY, "No key stored for '${profile.name}'")
            return
        }

        // Resolve *before* the tun interface exists. Once it is up, a DNS lookup
        // would be routed into the tunnel that is not connected yet. The
        // resolved address is then reused for every reconnect.
        val address = try {
            InetAddress.getByName(profile.serverAddress)
        } catch (error: Exception) {
            stopTunnel(
                DisconnectInfo.Code.TCP_CONNECT_FAILED,
                "Couldn't resolve ${profile.serverAddress}: ${error.message}"
            )
            return
        }

        Log.i(TAG, "Connecting to ${profile.serverAddress} ($address):${profile.serverPort}")
        connection = TunnelConnection(
            serverAddress = address,
            serverPort = profile.serverPort,
            psk = psk,
            profileId = profileId,
            callbacks = this
        ).also { it.start() }
    }

    override fun protectSocket(socket: Socket): Boolean = protect(socket)

    override fun onHandshakeSucceeded(): ParcelFileDescriptor? {
        val profile = profile ?: return null
        return try {
            establishTunnel(profile).also { tunInterface = it }
        } catch (error: Exception) {
            Log.e(TAG, "establish() failed", error)
            null
        }
    }

    private fun establishTunnel(profile: VpnProfile): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession(profile.name)
            .setMtu(profile.mtu)
            .addAddress(profile.localTunIp, 32)
            .addRoute("0.0.0.0", 0)

        // Mirror the iOS client: map the tun IPv4 into 64:ff9b::/96 and take the
        // default v6 route too, so IPv6 traffic enters the tunnel instead of
        // leaking around it on a dual-stack network.
        profile.localTunIp.split(".").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 4 }
            ?.let { octets ->
                val local6 = "64:ff9b::%02x%02x:%02x%02x".format(
                    octets[0], octets[1], octets[2], octets[3]
                )
                runCatching {
                    builder.addAddress(local6, 128)
                    builder.addRoute("::", 0)
                }.onFailure { Log.w(TAG, "IPv6 setup skipped", it) }
            }

        profile.dnsServers.filter { it.isNotBlank() }.forEach { builder.addDnsServer(it) }

        builder.setBlocking(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        builder.setConfigureIntent(activityPendingIntent())

        // Note: we deliberately do *not* exclude our own package. protect() on
        // the tunnel socket is what keeps the tunnel out of itself; excluding
        // the whole app would quietly route the user's in-app traffic around
        // the VPN too.
        return builder.establish()
    }

    override fun onConnected() {
        val profile = profile ?: return
        tunnelState.update(ConnectionState.Connected(profile.id))
        startForegroundNotification(ConnectionState.Connected(profile.id), profile.name)
    }

    override fun onReconnecting(attempt: Int) {
        val profile = profile ?: return
        val state = ConnectionState.Reconnecting(
            profileId = profile.id,
            attempt = attempt,
            maxAttempts = DsvpnConstants.RECONNECT_ATTEMPTS
        )
        tunnelState.update(state)
        startForegroundNotification(state, profile.name)
    }

    override fun onStopped(info: DisconnectInfo) {
        if (!tearingDown.compareAndSet(false, true)) return
        Log.i(TAG, "tunnel stopped: ${info.code} — ${info.detail}")
        tunnelState.recordStopped(info)
        closeResources()
        stopForegroundCompat()
        stopSelf()
    }

    private fun stopTunnel(code: DisconnectInfo.Code, detail: String) {
        if (!tearingDown.compareAndSet(false, true)) return
        Log.i(TAG, "stopping: $code — $detail")
        tunnelState.recordStopped(DisconnectInfo.of(code, detail, profile?.id))
        closeResources()
        stopForegroundCompat()
        stopSelf()
    }

    private fun closeResources() {
        connection?.stop()
        connection = null
        runCatching { tunInterface?.close() }
        tunInterface = null
    }

    override fun onRevoke() {
        Log.i(TAG, "consent revoked")
        stopTunnel(DisconnectInfo.Code.REVOKED, "VPN permission revoked")
        super.onRevoke()
    }

    override fun onDestroy() {
        if (tearingDown.compareAndSet(false, true)) {
            tunnelState.recordStopped(
                DisconnectInfo.of(DisconnectInfo.Code.STOPPED_BY_USER, "Service destroyed", profile?.id)
            )
        }
        closeResources()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundNotification(state: ConnectionState, profileName: String?) {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.vpn_notification_channel),
                    NotificationManager.IMPORTANCE_LOW
                ).apply { setShowBadge(false) }
            )
        }

        val text = when (state) {
            ConnectionState.Connecting -> getString(R.string.vpn_status_connecting)
            is ConnectionState.Connected -> getString(R.string.vpn_status_connected)
            is ConnectionState.Reconnecting ->
                getString(R.string.vpn_status_reconnecting, state.attempt, state.maxAttempts)

            ConnectionState.Disconnected -> getString(R.string.vpn_status_disconnected)
        }

        val disconnect = PendingIntent.getService(
            this,
            0,
            Intent(this, DsvpnVpnService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(profileName ?: getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_shield_lock_filled)
            .setContentIntent(activityPendingIntent())
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    getString(R.string.vpn_action_disconnect),
                    disconnect
                ).build()
            )
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun activityPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        private const val TAG = "DsvpnService"
        private const val CHANNEL_ID = "dsvpn_tunnel"
        private const val NOTIFICATION_ID = 1

        const val ACTION_CONNECT = "com.dsvpn.app.action.CONNECT"
        const val ACTION_DISCONNECT = "com.dsvpn.app.action.DISCONNECT"
        const val EXTRA_PROFILE_ID = "com.dsvpn.app.extra.PROFILE_ID"

        fun connectIntent(context: Context, profileId: String): Intent =
            Intent(context, DsvpnVpnService::class.java)
                .setAction(ACTION_CONNECT)
                .putExtra(EXTRA_PROFILE_ID, profileId)

        fun disconnectIntent(context: Context): Intent =
            Intent(context, DsvpnVpnService::class.java).setAction(ACTION_DISCONNECT)
    }
}
