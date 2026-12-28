package com.dsvpn.app.vpn

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.dsvpn.app.data.VpnRepository
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Needs a live server (`-e dsvpnHost`, `-e dsvpnPort`) and `appops set com.dsvpn.app ACTIVATE_VPN allow`. */
@HiltAndroidTest
class TunnelEndToEndTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var repository: VpnRepository

    @Before
    fun inject() = hiltRule.inject()

    @Test
    fun connect() = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        val profile = VpnProfile(
            id = PROFILE_ID,
            name = "e2e",
            serverAddress = arguments.getString("dsvpnHost") ?: "10.0.2.2",
            serverPort = arguments.getString("dsvpnPort")?.toIntOrNull() ?: 1959
        )
        repository.upsertProfile(profile)
        repository.selectActiveProfile(PROFILE_ID)
        assertTrue("key must be 32 bytes", repository.saveKey(PROFILE_ID, TEST_KEY))

        assertNull(
            "VPN consent missing — run: adb shell appops set com.dsvpn.app ACTIVATE_VPN allow",
            repository.consentIntent()
        )

        repository.connect()

        val (state, failure) = withTimeout(30_000) {
            combine(repository.connectionState, repository.lastDisconnect) { s, d -> s to d }
                .first { (s, d) -> s is ConnectionState.Connected || d != null }
        }
        assertTrue(
            "expected Connected, got $state (${failure?.code}: ${failure?.detail})",
            state is ConnectionState.Connected
        )

        val observedIp = withContext(Dispatchers.IO) {
            (URL("https://api.ipify.org").openConnection() as HttpURLConnection).run {
                connectTimeout = 15_000
                readTimeout = 15_000
                try {
                    inputStream.bufferedReader().readText().trim()
                } finally {
                    disconnect()
                }
            }
        }
        Log.i("TunnelE2E", "egress IP through the tunnel: $observedIp")
        assertEquals("traffic did not egress at the dsvpn server", profile.serverAddress, observedIp)
    }

    @After
    fun disconnect() = runBlocking<Unit> {
        repository.disconnect()
        withTimeout(10_000) {
            repository.connectionState.first { it is ConnectionState.Disconnected }
        }
    }

    private companion object {
        const val PROFILE_ID = "e2e-test-profile"

        /** The example key from the dsvpn README. Test use only. */
        val TEST_KEY = byteArrayOf(
            0x1c, 0xaf.toByte(), 0x78, 0xd0.toByte(), 0xe9.toByte(), 0x16, 0x70, 0x5a,
            0x92.toByte(), 0x99.toByte(), 0x95.toByte(), 0xe7.toByte(), 0x09, 0x0d, 0x70, 0xea.toByte(),
            0x38, 0x50, 0x31, 0x99.toByte(), 0xb4.toByte(), 0x7d, 0x9a.toByte(), 0x04,
            0x85.toByte(), 0x03, 0x8e.toByte(), 0xa7.toByte(), 0x32, 0x7f, 0x97.toByte(), 0x7c
        )
    }
}
