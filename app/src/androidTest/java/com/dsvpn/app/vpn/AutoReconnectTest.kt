package com.dsvpn.app.vpn

import android.os.ParcelFileDescriptor
import com.dsvpn.app.vpn.crypto.Charm
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReconnectTest {

    private val psk = ByteArray(32) { (0x5a + it).toByte() }
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val accepted = AtomicInteger()
    private val callbacks = RecordingCallbacks()
    private var connection: TunnelConnection? = null

    @After
    fun tearDown() {
        connection?.stop()
        server.close()
        callbacks.pipe.forEach { runCatching { it.close() } }
    }

    @Test
    fun off_droppedSessionEndsTheTunnel() {
        serve(completeHandshake = true)
        start(autoReconnect = false)

        assertEquals(DisconnectInfo.Code.CONNECTION_LOST, callbacks.awaitStop().code)
        assertEquals(1, accepted.get())
        assertEquals(1, callbacks.connected.get())
        assertEquals(0, callbacks.reconnecting.get())
    }

    @Test
    fun off_rejectedHandshakeIsReportedWithoutRetrying() {
        serve(completeHandshake = false)
        start(autoReconnect = false)

        assertEquals(DisconnectInfo.Code.HANDSHAKE_FAILED, callbacks.awaitStop().code)
        assertEquals(1, accepted.get())
    }

    @Test
    fun on_droppedSessionReconnects() {
        serve(completeHandshake = true)
        start(autoReconnect = true)

        assertTrue("never reconnected", callbacks.connectedTwice.await(10, TimeUnit.SECONDS))
        assertTrue(callbacks.reconnecting.get() >= 1)
    }

    private fun start(autoReconnect: Boolean) {
        connection = TunnelConnection(
            serverAddress = server.inetAddress,
            serverPort = server.localPort,
            psk = psk,
            profileId = "test",
            autoReconnect = { autoReconnect },
            callbacks = callbacks
        ).also { it.start() }
    }

    private fun serve(completeHandshake: Boolean) {
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { socket ->
                    accepted.incrementAndGet()
                    val pkt1 = ByteArray(DsvpnConstants.PKT1_LEN)
                    DataInputStream(socket.getInputStream()).readFully(pkt1)
                    if (completeHandshake) {
                        val state = Handshake.deriveKeyExchangeState(psk)
                        Charm.hash(state, pkt1, 0, 40)
                        val pkt2 = ByteArray(DsvpnConstants.PKT2_LEN)
                        Charm.randomBytes(32).copyInto(pkt2, 0)
                        Charm.hash(state, pkt2, 0, 32).copyInto(pkt2, 32)
                        socket.getOutputStream().write(pkt2)
                    }
                }
            }
        }
    }

    private class RecordingCallbacks : TunnelConnection.Callbacks {
        val pipe: Array<ParcelFileDescriptor> = ParcelFileDescriptor.createPipe()
        val connected = AtomicInteger()
        val reconnecting = AtomicInteger()
        val connectedTwice = CountDownLatch(2)
        private val stopped = CompletableFuture<DisconnectInfo>()

        fun awaitStop(): DisconnectInfo = stopped.get(10, TimeUnit.SECONDS)

        override fun protectSocket(socket: Socket) = true
        override fun onHandshakeSucceeded(): ParcelFileDescriptor = pipe[0]
        override fun onConnected() {
            connected.incrementAndGet()
            connectedTwice.countDown()
        }
        override fun onReconnecting(attempt: Int) {
            reconnecting.incrementAndGet()
        }
        override fun onStopped(info: DisconnectInfo) {
            stopped.complete(info)
        }
    }
}
