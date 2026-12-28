package com.dsvpn.app.vpn

import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.DataInputStream
import java.io.EOFException
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

class TunnelConnection(
    private val resolveServer: () -> InetAddress,
    private val serverPort: Int,
    psk: ByteArray,
    private val profileId: String?,
    private val autoReconnect: () -> Boolean,
    private val callbacks: Callbacks,
    private val maxInitialAttempts: Int = DsvpnConstants.RECONNECT_ATTEMPTS
) {

    interface Callbacks {
        fun protectSocket(socket: Socket): Boolean

        fun onHandshakeSucceeded(): ParcelFileDescriptor?

        fun onConnected()

        /** [maxAttempts] is null when retries are unlimited. */
        fun onReconnecting(attempt: Int, maxAttempts: Int?)

        fun isOnline(): Boolean

        /** Blocks until a network is available or the timeout passes. */
        fun awaitOnline(timeoutMillis: Long)

        fun onStopped(info: DisconnectInfo)
    }

    private class Session(val socket: Socket, val out: OutputStream, val codec: PacketCodec) {
        val closed = AtomicBoolean(false)

        fun close() {
            if (closed.compareAndSet(false, true)) {
                runCatching { socket.close() }
            }
        }
    }

    private val keyExchangeState = Handshake.deriveKeyExchangeState(psk)

    /** Guards the resources below and every state callback against a concurrent stop(). */
    private val lock = Any()

    private val running = AtomicBoolean(false)

    private var serverAddress: InetAddress? = null

    private var pendingSocket: Socket? = null

    @Volatile
    private var session: Session? = null

    @Volatile
    private var tunFd: ParcelFileDescriptor? = null

    private var supervisorThread: Thread? = null
    private var txThread: Thread? = null

    fun start() {
        check(running.compareAndSet(false, true)) { "already started" }
        supervisorThread = Thread(::supervise, "dsvpn-supervisor").apply { start() }
    }

    /** Once this returns, no further callbacks run and the tun interface is closed. */
    fun stop() {
        synchronized(lock) {
            if (!running.compareAndSet(true, false)) return
            closeResources()
            supervisorThread?.interrupt()
        }
    }

    private fun supervise() {
        var attempt = 0
        var established = false

        while (running.get()) {
            val outcome = runCatching { connectAndHandshake(established) }
            if (!running.get()) {
                outcome.getOrNull()?.close()
                return
            }

            outcome.onSuccess { newSession ->
                if (!activate(newSession)) return
                established = true
                attempt = 0

                runRxLoop(newSession)
                newSession.close()
                if (session === newSession) session = null
            }.onFailure { error ->
                Log.w(TAG, "connect failed (attempt ${attempt + 1})", error)
            }

            if (!running.get()) return

            if (!autoReconnect()) {
                finishWithoutRetry(established, outcome.exceptionOrNull())
                return
            }

            // Failing while offline says nothing about the server, so it is not counted.
            if (callbacks.isOnline()) attempt++

            // Giving up closes the tun interface and lets traffic out unprotected, so an
            // established tunnel keeps retrying until the user disconnects.
            val limit = if (established) null else maxInitialAttempts
            if (limit != null && attempt > limit) {
                finish(DisconnectInfo.Code.RECONNECT_EXHAUSTED, "Gave up after $limit attempts")
                return
            }

            synchronized(lock) {
                if (!running.get()) return
                callbacks.onReconnecting(attempt.coerceAtLeast(1), limit)
            }

            try {
                Thread.sleep((attempt - 1).coerceIn(0, 3) * 1000L)
                callbacks.awaitOnline(OFFLINE_RETRY_MS)
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    /** Holds the lock throughout, so stop() runs either before the tunnel exists or after it can be closed. */
    private fun activate(newSession: Session): Boolean = synchronized(lock) {
        if (!running.get()) {
            newSession.close()
            return false
        }
        session = newSession

        if (tunFd == null) {
            val fd = callbacks.onHandshakeSucceeded()
            if (fd == null) {
                finish(DisconnectInfo.Code.TCP_CONNECT_FAILED, "Couldn't establish the tun interface")
                return false
            }
            tunFd = fd
            startTxThread(fd)
        }

        callbacks.onConnected()
        return true
    }

    private fun closeResources() {
        runCatching { pendingSocket?.close() }
        session?.close()
        runCatching { tunFd?.close() }
    }

    private fun finishWithoutRetry(established: Boolean, error: Throwable?) {
        val code = when {
            established -> DisconnectInfo.Code.CONNECTION_LOST
            error is HandshakeException || error is EOFException -> DisconnectInfo.Code.HANDSHAKE_FAILED
            else -> DisconnectInfo.Code.TCP_CONNECT_FAILED
        }
        finish(code, "Auto-reconnect is off: ${error?.message ?: "session ended"}")
    }

    private fun finish(code: DisconnectInfo.Code, detail: String) {
        synchronized(lock) {
            if (!running.compareAndSet(true, false)) return
            closeResources()
            callbacks.onStopped(DisconnectInfo.of(code, detail, profileId))
        }
    }

    private fun connectAndHandshake(established: Boolean): Session {
        // Once the tun interface is up a lookup would be routed into it, so reuse the last address.
        val address = serverAddress?.takeIf { established } ?: resolveServer().also { serverAddress = it }

        val socket = Socket()
        try {
            synchronized(lock) {
                if (!running.get()) throw IOException("Stopped")
                pendingSocket = socket
            }

            // Binding creates the file descriptor that protect() needs.
            socket.bind(InetSocketAddress(0))

            // Must precede connect(), or the socket is routed into its own tunnel.
            if (!callbacks.protectSocket(socket)) {
                throw IOException("VpnService.protect() failed")
            }
            socket.tcpNoDelay = true
            socket.keepAlive = true
            socket.connect(InetSocketAddress(address, serverPort), DsvpnConstants.TIMEOUT_MS)
            socket.soTimeout = DsvpnConstants.TIMEOUT_MS

            val state = keyExchangeState.copyOf()
            val out = socket.getOutputStream()

            out.write(Handshake.buildPkt1(state))
            out.flush()

            val pkt2 = ByteArray(DsvpnConstants.PKT2_LEN)
            DataInputStream(socket.getInputStream()).readFully(pkt2)

            if (!Handshake.verifyPkt2(state, pkt2)) {
                throw HandshakeException("Server response failed verification (wrong key?)")
            }

            val sessionStates = Handshake.deriveSessionStates(state)
            socket.soTimeout = 0

            Log.i(TAG, "Handshake succeeded with $address:$serverPort")
            return Session(socket, out, PacketCodec(sessionStates.tx, sessionStates.rx))
        } catch (error: Throwable) {
            runCatching { socket.close() }
            throw error
        } finally {
            synchronized(lock) { pendingSocket = null }
        }
    }

    private fun startTxThread(fd: ParcelFileDescriptor) {
        txThread = Thread({ runTxLoop(fd) }, "dsvpn-tx").apply { start() }
    }

    private fun runTxLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val frame = ByteArray(DsvpnConstants.HEADER_LEN + DsvpnConstants.MAX_PACKET_LEN)

        try {
            while (running.get()) {
                val read = input.read(frame, DsvpnConstants.HEADER_LEN, PacketCodec.MAX_WIRE_LEN)
                if (read <= 0) {
                    if (read < 0) break else continue
                }

                val current = session ?: continue
                try {
                    val length = current.codec.encode(frame, read)
                    current.out.write(frame, 0, length)
                } catch (error: IOException) {
                    Log.w(TAG, "tx failed, dropping session", error)
                    current.close()
                }
            }
        } catch (error: IOException) {
            if (running.get()) Log.w(TAG, "tun read failed", error)
        } finally {
            runCatching { input.close() }
        }
    }

    private fun runRxLoop(current: Session) {
        val fd = tunFd ?: return
        val tunOut = FileOutputStream(fd.fileDescriptor)
        val input = current.socket.getInputStream()

        val sink = PacketCodec.PacketSink { buffer, offset, length ->
            val version = (buffer[offset].toInt() shr 4) and 0x0f
            if (version == 4 || version == 6) {
                tunOut.write(buffer, offset, length)
            }
        }

        try {
            while (running.get() && !current.closed.get()) {
                val codec = current.codec
                if (codec.receiveCapacity <= 0) {
                    Log.e(TAG, "receive buffer full with no complete packet")
                    break
                }

                val read = input.read(codec.receiveBuffer, codec.receiveOffset, codec.receiveCapacity)
                if (read < 0) {
                    Log.i(TAG, "server closed the connection")
                    break
                }

                if (!codec.drain(read, sink)) {
                    // The cipher state is out of sync after a failure, so reconnect.
                    Log.w(TAG, "corrupted stream, dropping session")
                    break
                }
            }
        } catch (_: InterruptedIOException) {
            // Interrupted by stop().
        } catch (error: IOException) {
            if (running.get() && !current.closed.get()) Log.w(TAG, "rx failed", error)
        }
    }

    private companion object {
        const val TAG = "DsvpnTunnel"

        const val OFFLINE_RETRY_MS = 30_000L
    }
}
