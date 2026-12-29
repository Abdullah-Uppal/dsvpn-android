package com.dsvpn.app.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnApps
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.vpn.crypto.Charm
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.DataInputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.ServerSocket
import javax.inject.Inject
import kotlin.concurrent.thread
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Runs the real service against a fake server on loopback. */
@HiltAndroidTest
class VpnServiceTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var repository: VpnRepository

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val connectivity = instrumentation.targetContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    @Volatile
    private var answerHandshakes = true

    private val ownPackage = instrumentation.targetContext.packageName
    private val psk = ByteArray(32) { it.toByte() }
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

    @Before
    fun setUp() {
        hiltRule.inject()
        val command = "appops set ${instrumentation.targetContext.packageName} ACTIVATE_VPN allow"
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).use { it.readBytes() }
        serve()
    }

    @After
    fun tearDown() = runBlocking {
        repository.disconnect()
        awaitDisconnected()
        repository.deleteProfile(PROFILE_ID)
        server.close()
    }

    @Test
    fun emptyDnsFallsBackToTheDefaults() = runBlocking {
        prepareProfile("127.0.0.1", dnsServers = emptyList())
        repository.connect()
        awaitConnected()

        assertEquals(VpnProfile.DEFAULT_DNS, awaitVpnProperties().dnsServers.map { it.hostAddress })
    }

    @Test
    fun usesTheIpv6AddressTheServerExpects() = runBlocking {
        prepareProfile("127.0.0.1")
        repository.connect()
        awaitConnected()

        val properties = awaitVpnProperties()
        val ipv6 = properties.linkAddresses.map { it.address }.filterIsInstance<Inet6Address>()
            .filterNot { it.isLinkLocalAddress }
        assertEquals(listOf(InetAddress.getByName("fd44:5356:504e::192.168.192.1")), ipv6)
        assertTrue(properties.routes.any { it.isDefaultRoute && it.destination.address is Inet6Address })
    }

    @Test
    fun disconnectRemovesTheVpnAndAllowsReconnecting() = runBlocking {
        prepareProfile("127.0.0.1")
        repeat(3) {
            repository.connect()
            awaitConnected()
            repository.disconnect()
            awaitDisconnected()
            awaitNoVpn()
        }
    }

    @Test
    fun cancellingAtAnyMomentLeavesNoVpnBehind() = runBlocking {
        prepareProfile("localhost")
        for (delayMillis in 0L..100L step 10L) {
            repository.connect()
            withTimeout(5_000) { repository.connectionState.first { it !is ConnectionState.Disconnected } }
            delay(delayMillis)
            repository.disconnect()
            awaitDisconnected()
            delay(300)
            assertEquals(ConnectionState.Disconnected, repository.connectionState.value)
            awaitNoVpn()
        }
    }

    @Test
    fun deletingAProfileWhileConnectingStopsTheVpn() = runBlocking {
        answerHandshakes = false
        prepareProfile("127.0.0.1")
        repository.connect()
        withTimeout(5_000) {
            repository.connectionState.first { it == ConnectionState.Connecting(PROFILE_ID) }
        }
        repository.deleteProfile(PROFILE_ID)
        awaitDisconnected()
        awaitNoVpn()
    }

    @Test
    fun reconnectAppliesProfileChanges() = runBlocking {
        prepareProfile("127.0.0.1")
        repository.connect()
        awaitConnected()
        val profile = checkNotNull(repository.getProfile(PROFILE_ID))
        repository.upsertProfile(profile.copy(vpnApps = VpnApps(onlySelected = true, setOf(OTHER_APP))))
        repository.reconnect()
        assertEquals(ConnectionState.Connected(PROFILE_ID, onlySelectedApps = true), awaitConnected())
    }

    @Test
    fun onlySelectedAppsUseTheVpn() = runBlocking {
        assertEquals("setting off", false to true, connectWith(onlySelected = false, OTHER_APP))
        assertEquals("other app selected", true to false, connectWith(onlySelected = true, OTHER_APP))
        assertEquals("this app selected", true to true, connectWith(onlySelected = true, ownPackage))
    }

    @Test
    fun withNoUsableSelectionEveryAppUsesTheVpn() = runBlocking {
        assertEquals("none selected", false to true, connectWith(onlySelected = true))
        assertEquals("uninstalled app", false to true, connectWith(onlySelected = true, MISSING_APP))
    }

    /** Connects, and returns whether the VPN is reported as limited and whether this app uses it. */
    private suspend fun connectWith(onlySelected: Boolean, vararg apps: String): Pair<Boolean, Boolean> {
        prepareProfile("127.0.0.1", vpnApps = VpnApps(onlySelected, apps.toSet()))
        repository.connect()
        val state = awaitConnected() as ConnectionState.Connected
        // Android moves this app to the VPN shortly after it connects, if at all.
        val usesVpn = withTimeoutOrNull(5_000) {
            while (!isOnVpn()) delay(50)
            true
        } ?: false
        repository.disconnect()
        awaitDisconnected()
        awaitNoVpn()
        return state.onlySelectedApps to usesVpn
    }

    private fun isOnVpn(): Boolean = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

    private suspend fun prepareProfile(
        address: String,
        dnsServers: List<String> = VpnProfile.DEFAULT_DNS,
        vpnApps: VpnApps = VpnApps()
    ) {
        repository.upsertProfile(
            VpnProfile(
                PROFILE_ID, "test", address, server.localPort, dnsServers = dnsServers, vpnApps = vpnApps
            )
        )
        repository.selectActiveProfile(PROFILE_ID)
        repository.saveKey(PROFILE_ID, psk.copyOf())
        assertNull("VPN consent missing", repository.consentIntent())
    }

    private suspend fun awaitConnected() = withTimeout(10_000) {
        repository.connectionState.first { it is ConnectionState.Connected }
    }

    private suspend fun awaitDisconnected() = withTimeout(10_000) {
        repository.connectionState.first { it is ConnectionState.Disconnected }
    }

    private suspend fun awaitVpnProperties(): LinkProperties = withTimeout(5_000) {
        var properties = vpnProperties()
        while (properties == null) {
            delay(50)
            properties = vpnProperties()
        }
        properties
    }

    private suspend fun awaitNoVpn() = withTimeout(5_000) {
        while (vpnProperties() != null) delay(50)
    }

    @Suppress("DEPRECATION")
    private fun vpnProperties(): LinkProperties? = connectivity.allNetworks.firstOrNull {
        connectivity.getNetworkCapabilities(it)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }?.let(connectivity::getLinkProperties)

    /** Completes each handshake, then holds the session open until the client leaves. */
    private fun serve() = thread(isDaemon = true) {
        runCatching {
            while (true) {
                val socket = server.accept()
                thread(isDaemon = true) {
                    runCatching {
                        socket.use {
                            val input = DataInputStream(it.getInputStream())
                            val pkt1 = ByteArray(DsvpnConstants.PKT1_LEN)
                            input.readFully(pkt1)
                            if (!answerHandshakes) input.read()
                            val state = Handshake.deriveKeyExchangeState(psk)
                            Charm.hash(state, pkt1, 0, 40)
                            val pkt2 = ByteArray(DsvpnConstants.PKT2_LEN)
                            Charm.randomBytes(32).copyInto(pkt2, 0)
                            Charm.hash(state, pkt2, 0, 32).copyInto(pkt2, 32)
                            it.getOutputStream().write(pkt2)
                            while (input.read() >= 0) Unit
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val PROFILE_ID = "vpn-service-test"
        const val OTHER_APP = "com.android.settings"
        const val MISSING_APP = "com.example.not.installed"
    }
}
