package com.dsvpn.app.vpn

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turns airplane mode on and off, so the device needs a working network. */
class NetworkMonitorTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val monitor = NetworkMonitor(instrumentation.targetContext)

    @After
    fun tearDown() {
        setAirplaneMode(false)
        monitor.awaitOnline(30_000)
        monitor.stop()
    }

    @Test
    fun followsConnectivityAndWakesWhenItReturns() {
        monitor.start()
        monitor.awaitOnline(10_000)
        assertTrue("needs a network to start", monitor.isOnline)

        setAirplaneMode(true)
        val deadline = System.nanoTime() + 10_000_000_000
        while (monitor.isOnline && System.nanoTime() < deadline) Thread.sleep(50)
        assertFalse("still online in airplane mode", monitor.isOnline)

        monitor.awaitOnline(200)
        assertFalse("wait should have timed out", monitor.isOnline)

        setAirplaneMode(false)
        monitor.awaitOnline(30_000)
        assertTrue("did not notice the network returning", monitor.isOnline)
    }

    private fun setAirplaneMode(enabled: Boolean) {
        val command = "cmd connectivity airplane-mode ${if (enabled) "enable" else "disable"}"
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).use { it.readBytes() }
    }
}
