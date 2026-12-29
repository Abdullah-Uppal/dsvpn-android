package com.dsvpn.app.vpn

import android.os.ParcelFileDescriptor
import com.dsvpn.app.vpn.crypto.Charm
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun on_failedLookupIsRetried() {
        serve(completeHandshake = true)
        val lookups = AtomicInteger()
        start(autoReconnect = true) {
            if (lookups.incrementAndGet() == 1) throw UnknownHostException("not yet")
            server.inetAddress
        }

        assertTrue("never connected", callbacks.connectedTwice.await(10, TimeUnit.SECONDS))
    }

    @Test
    fun on_unreachableServerGivesUpAtTheLimit() {
        start(autoReconnect = true, maxInitialAttempts = 1) { throw UnknownHostException() }

        assertEquals(DisconnectInfo.Code.RECONNECT_EXHAUSTED, callbacks.awaitStop().code)
    }

    @Test
    fun on_blockedLocalNetworkStopsWithoutRetrying() {
        start(autoReconnect = true) { throw LocalNetworkBlockedException() }

        assertEquals(DisconnectInfo.Code.LOCAL_NETWORK_BLOCKED, callbacks.awaitStop().code)
        assertEquals(0, callbacks.reconnecting.get())
    }

    @Test
    fun on_offlineFailuresAreNotCounted() {
        callbacks.online = false
        val lookups = CountDownLatch(5)
        start(autoReconnect = true, maxInitialAttempts = 1) {
            lookups.countDown()
            throw UnknownHostException()
        }

        assertTrue("gave up while offline", lookups.await(10, TimeUnit.SECONDS))
        assertFalse(callbacks.hasStopped)
    }

    @Test
    fun on_establishedTunnelOutlivesTheAttemptLimit() {
        serve(completeHandshake = true, sessions = 1)
        start(autoReconnect = true, maxInitialAttempts = 1)

        assertTrue("stopped retrying", callbacks.reconnectedThrice.await(10, TimeUnit.SECONDS))
        assertFalse(callbacks.hasStopped)
        assertTrue("tun was closed", callbacks.pipe[0].fileDescriptor.valid())
    }

    @Test
    fun on_wrongKeyIsReportedAsAKeyProblem() {
        serve(completeHandshake = false)
        start(autoReconnect = true)

        assertEquals(DisconnectInfo.Code.HANDSHAKE_FAILED, callbacks.awaitStop(20).code)
        assertEquals(0, callbacks.connected.get())
    }

    @Test
    fun on_serverThatDropsEverySessionIsNotHammered() {
        serve(completeHandshake = true)
        start(autoReconnect = true)

        Thread.sleep(5_000)
        assertTrue("connected ${accepted.get()} times in 5 s", accepted.get() in 2..4)
    }

    @Test
    fun stopDuringLookupNeverConnects() {
        serve(completeHandshake = true)
        val lookingUp = CountDownLatch(1)
        val finishLookup = CountDownLatch(1)
        start(autoReconnect = true) {
            lookingUp.countDown()
            // Like getByName(), ignores interruption.
            while (finishLookup.count > 0) runCatching { finishLookup.await() }
            server.inetAddress
        }

        assertTrue(lookingUp.await(10, TimeUnit.SECONDS))
        connection?.stop()
        finishLookup.countDown()
        Thread.sleep(500)

        assertEquals(0, accepted.get())
        assertEquals(0, callbacks.connected.get())
    }

    @Test
    fun stopDuringHandshakeClosesTheSocket() {
        val received = CountDownLatch(1)
        val closed = CountDownLatch(1)
        thread(isDaemon = true) {
            runCatching {
                server.accept().use { socket ->
                    val input = DataInputStream(socket.getInputStream())
                    input.readFully(ByteArray(DsvpnConstants.PKT1_LEN))
                    received.countDown()
                    runCatching { input.read() }
                    closed.countDown()
                }
            }
        }
        start(autoReconnect = true)

        assertTrue(received.await(10, TimeUnit.SECONDS))
        connection?.stop()
        assertTrue("socket left open", closed.await(5, TimeUnit.SECONDS))
    }

    /** An uncaught exception on the tunnel thread would crash the whole test process. */
    @Test
    fun stopRightAfterConnectingDoesNotCrash() {
        serve(completeHandshake = true)
        val stopped = CountDownLatch(1)
        callbacks.afterConnected = {
            connection?.stop()
            stopped.countDown()
        }
        start(autoReconnect = true)

        assertTrue(stopped.await(10, TimeUnit.SECONDS))
        Thread.sleep(500)
        assertEquals(1, callbacks.connected.get())
    }

    @Test
    fun stopDuringEstablishClosesTheTun() {
        serve(completeHandshake = true)
        val establishing = CountDownLatch(1)
        callbacks.beforeEstablish = {
            establishing.countDown()
            Thread.sleep(500)
        }
        start(autoReconnect = true)

        assertTrue(establishing.await(10, TimeUnit.SECONDS))
        connection?.stop()
        val connectedAtStop = callbacks.connected.get()

        assertFalse("tun left open", callbacks.pipe[0].fileDescriptor.valid())
        Thread.sleep(500)
        assertEquals("callback after stop()", connectedAtStop, callbacks.connected.get())
    }

    private fun start(
        autoReconnect: Boolean,
        maxInitialAttempts: Int = DsvpnConstants.RECONNECT_ATTEMPTS,
        resolveServer: () -> InetAddress = { server.inetAddress }
    ) {
        connection = TunnelConnection(
            resolveServer = resolveServer,
            serverPort = server.localPort,
            psk = psk,
            profileId = "test",
            autoReconnect = { autoReconnect },
            callbacks = callbacks,
            maxInitialAttempts = maxInitialAttempts
        ).also { it.start() }
    }

    private fun serve(completeHandshake: Boolean, sessions: Int = Int.MAX_VALUE) {
        thread(isDaemon = true) {
            runCatching {
                repeat(sessions) { server.accept().use { socket ->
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
                } }
                server.close()
            }
        }
    }

    private class RecordingCallbacks : TunnelConnection.Callbacks {
        val pipe: Array<ParcelFileDescriptor> = ParcelFileDescriptor.createPipe()
        val connected = AtomicInteger()
        val reconnecting = AtomicInteger()
        val connectedTwice = CountDownLatch(2)
        val reconnectedThrice = CountDownLatch(3)
        private val stopped = CompletableFuture<DisconnectInfo>()

        @Volatile
        var online = true

        @Volatile
        var beforeEstablish: () -> Unit = {}

        @Volatile
        var afterConnected: () -> Unit = {}

        val hasStopped: Boolean get() = stopped.isDone

        fun awaitStop(seconds: Long = 10): DisconnectInfo = stopped.get(seconds, TimeUnit.SECONDS)

        override fun protectSocket(socket: Socket) = true
        override fun onHandshakeSucceeded(): ParcelFileDescriptor {
            beforeEstablish()
            return pipe[0]
        }
        override fun isOnline() = online
        override fun awaitOnline(timeoutMillis: Long) = Unit
        override fun onConnected() {
            connected.incrementAndGet()
            connectedTwice.countDown()
            afterConnected()
        }
        override fun onReconnecting(attempt: Int, maxAttempts: Int?) {
            reconnecting.incrementAndGet()
            reconnectedThrice.countDown()
        }
        override fun onStopped(info: DisconnectInfo) {
            stopped.complete(info)
        }
    }
}
