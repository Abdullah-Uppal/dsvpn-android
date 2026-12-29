package com.dsvpn.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.dsvpn.app.MainActivity
import com.dsvpn.app.R
import com.dsvpn.app.data.PskStore
import com.dsvpn.app.data.ProfileRepository
import com.dsvpn.app.data.UserDataRepository
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import dagger.hilt.android.AndroidEntryPoint
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@AndroidEntryPoint
class DsvpnVpnService : VpnService(), TunnelConnection.Callbacks {

    @Inject lateinit var profileRepository: ProfileRepository

    @Inject lateinit var pskStore: PskStore

    @Inject lateinit var tunnelState: TunnelState

    @Inject lateinit var userDataRepository: UserDataRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var networkMonitor: NetworkMonitor

    /** Guards [connectJob] and [connection]. */
    private val lock = Any()

    private var connectJob: Job? = null
    private var connection: TunnelConnection? = null
    private var profile: VpnProfile? = null

    @Volatile
    private var autoReconnect = true

    @Volatile
    private var onlySelectedApps = false

    @Volatile
    private var lastStartId = 0

    private val tearingDown = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        networkMonitor = NetworkMonitor(this).also { it.start() }
        scope.launch { userDataRepository.autoReconnectEnabled.collect { autoReconnect = it } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                stopTunnel(DisconnectInfo.Code.STOPPED_BY_USER, "Stopped by user")
                return START_NOT_STICKY
            }

            else -> startTunnel(intent?.getStringExtra(EXTRA_PROFILE_ID))
        }
        return START_NOT_STICKY
    }

    private fun startTunnel(profileId: String?) {
        val alreadyRunning = synchronized(lock) { connection != null || connectJob?.isActive == true }
        if (alreadyRunning) {
            Log.i(TAG, "already running")
            // Every startForegroundService() call must be answered, or the system kills the app.
            startForegroundNotification(tunnelState.connectionState.value, profile?.name)
            return
        }
        tearingDown.set(false)
        tunnelState.clearDisconnect()
        val connecting = ConnectionState.Connecting(profileId ?: profileRepository.activeProfileId.value)
        tunnelState.update(connecting)

        // Must run first: the system kills the service if this is delayed.
        startForegroundNotification(connecting, profileName = null)

        synchronized(lock) { connectJob = scope.launch { connect(profileId) } }
    }

    private suspend fun connect(requestedProfileId: String?) {
        profileRepository.awaitLoaded()
        autoReconnect = userDataRepository.autoReconnectEnabled.first()

        val profileId = requestedProfileId ?: profileRepository.activeProfileId.value
        val profile = profileId?.let(profileRepository::getProfile)
        if (profile == null) {
            stopTunnel(DisconnectInfo.Code.MISSING_CONFIGURATION, "Profile $profileId not found")
            return
        }
        this.profile = profile
        startForegroundNotification(ConnectionState.Connecting(profile.id), profile.name)

        val psk = pskStore.load(profile.id)
        if (psk == null) {
            stopTunnel(DisconnectInfo.Code.MISSING_KEY, "No key stored for '${profile.name}'")
            return
        }

        val job = currentCoroutineContext()
        synchronized(lock) {
            // The user may have cancelled while the profile and key were loading.
            if (tearingDown.get() || !job.isActive) return

            // An always-on start may not have known the profile yet.
            tunnelState.update(ConnectionState.Connecting(profile.id))
            Log.i(TAG, "Connecting to ${profile.serverAddress}:${profile.serverPort}")
            connection = TunnelConnection(
                resolveServer = { resolve(profile.serverAddress) },
                serverPort = profile.serverPort,
                psk = psk,
                profileId = profile.id,
                autoReconnect = { autoReconnect },
                callbacks = this
            ).also { it.start() }
        }
    }

    private fun resolve(host: String): InetAddress {
        val blocked = LocalNetwork.isBlocked(this)
        // Looking up a .local name needs the permission too.
        if (blocked && LocalNetwork.isLocalHost(host)) throw LocalNetworkBlockedException()
        val address = InetAddress.getByName(host)
        if (blocked && LocalNetwork.isLocal(address)) throw LocalNetworkBlockedException()
        return address
    }

    override fun protectSocket(socket: Socket): Boolean = protect(socket)

    override fun onHandshakeSucceeded(): ParcelFileDescriptor? {
        val profile = profile ?: return null
        return try {
            establishTunnel(profile)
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

        // Route IPv6 into the tunnel too, so it cannot leak around it.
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

        // With no DNS server set, Android uses the underlying network's, outside the tunnel's protection.
        profile.dnsServers.filter { it.isNotBlank() }.ifEmpty { VpnProfile.DEFAULT_DNS }
            .forEach { builder.addDnsServer(it) }

        builder.setBlocking(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        builder.setConfigureIntent(activityPendingIntent())

        onlySelectedApps = limitToSelectedApps(builder, profile)
        return builder.establish()
    }

    /** Returns false, leaving every app on the VPN, if none of the selected apps are installed. */
    private fun limitToSelectedApps(builder: Builder, profile: VpnProfile) = profile.vpnApps.allowed.count { packageName ->
        try {
            // addAllowedApplication() accepts missing apps, which would leave no app on the VPN.
            packageManager.getApplicationInfo(packageName, 0)
            builder.addAllowedApplication(packageName)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            Log.w(TAG, "Selected app $packageName is not installed")
            false
        }
    } > 0

    override fun onConnected() {
        val profile = profile ?: return
        val state = ConnectionState.Connected(profile.id, onlySelectedApps)
        tunnelState.update(state)
        startForegroundNotification(state, profile.name)
    }

    override fun isOnline(): Boolean = networkMonitor.isOnline

    override fun awaitOnline(timeoutMillis: Long) = networkMonitor.awaitOnline(timeoutMillis)

    override fun onReconnecting(attempt: Int, maxAttempts: Int?) {
        val profile = profile ?: return
        val state = ConnectionState.Reconnecting(
            profileId = profile.id,
            attempt = attempt,
            maxAttempts = maxAttempts
        )
        tunnelState.update(state)
        startForegroundNotification(state, profile.name)
    }

    override fun onStopped(info: DisconnectInfo) {
        if (!tearingDown.compareAndSet(false, true)) return
        Log.i(TAG, "tunnel stopped: ${info.code} — ${info.detail}")
        shutDown(info)
    }

    private fun stopTunnel(code: DisconnectInfo.Code, detail: String) {
        if (!tearingDown.compareAndSet(false, true)) return
        Log.i(TAG, "stopping: $code — $detail")
        shutDown(DisconnectInfo.of(code, detail, profile?.id))
    }

    /** Records the stopped state last, because the user can reconnect as soon as it is visible. */
    private fun shutDown(info: DisconnectInfo) {
        closeResources()
        stopForegroundCompat()
        // Passing the id keeps the service alive if a newer start is already on its way.
        stopSelf(lastStartId)
        tunnelState.recordStopped(info)
    }

    /** Must run before the stopped state is recorded, or a late callback could overwrite it. */
    private fun closeResources() {
        val current = synchronized(lock) {
            connectJob?.cancel()
            connection.also { connection = null }
        }
        // Outside the lock: stop() waits for callbacks, which may need the lock themselves.
        current?.stop()
    }

    override fun onRevoke() {
        Log.i(TAG, "consent revoked")
        stopTunnel(DisconnectInfo.Code.REVOKED, "VPN permission revoked")
        super.onRevoke()
    }

    override fun onDestroy() {
        val wasRunning = tearingDown.compareAndSet(false, true)
        closeResources()
        if (wasRunning) {
            tunnelState.recordStopped(
                DisconnectInfo.of(DisconnectInfo.Code.STOPPED_BY_USER, "Service destroyed", profile?.id)
            )
        }
        networkMonitor.stop()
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
            is ConnectionState.Connecting -> getString(R.string.vpn_status_connecting)
            is ConnectionState.Connected -> getString(R.string.vpn_status_connected)
            is ConnectionState.Reconnecting ->
                if (state.maxAttempts != null) {
                    getString(R.string.vpn_status_reconnecting, state.attempt, state.maxAttempts)
                } else {
                    getString(R.string.vpn_status_reconnecting_unlimited, state.attempt)
                }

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
            .setSmallIcon(R.drawable.ic_dsvpn_notification)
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
