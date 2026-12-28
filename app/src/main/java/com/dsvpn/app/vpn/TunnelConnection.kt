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
    private val serverAddress: InetAddress,
    private val serverPort: Int,
    psk: ByteArray,
    private val profileId: String?,
    private val autoReconnect: () -> Boolean,
    private val callbacks: Callbacks
) {

    interface Callbacks {
        fun protectSocket(socket: Socket): Boolean

        fun onHandshakeSucceeded(): ParcelFileDescriptor?

        fun onConnected()

        fun onReconnecting(attempt: Int)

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

    private val running = AtomicBoolean(false)

    @Volatile
    private var session: Session? = null

    @Volatile
    private var tunFd: ParcelFileDescriptor? = null

    private var supervisorThread: Thread? = null
    private var txThread: Thread? = null

    @Volatile
    private var rxThread: Thread? = null

    @Volatile
    private var stopRequested = false

    fun start() {
        check(running.compareAndSet(false, true)) { "already started" }
        supervisorThread = Thread(::supervise, "dsvpn-supervisor").apply { start() }
    }

    fun stop() {
        stopRequested = true
        if (!running.compareAndSet(true, false)) return

        session?.close()
        runCatching { tunFd?.close() }
        supervisorThread?.interrupt()
        rxThread?.interrupt()
    }

    private fun supervise() {
        var attempt = 0
        var established = false

        while (running.get()) {
            val outcome = runCatching { connectAndHandshake() }

            outcome.onFailure { error ->
                if (!running.get()) return@onFailure
                Log.w(TAG, "connect failed (attempt ${attempt + 1})", error)
            }

            if (!running.get()) break

            if (outcome.isSuccess) {
                val newSession = outcome.getOrThrow()

                if (!established) {
                    val fd = callbacks.onHandshakeSucceeded()
                    if (fd == null) {
                        newSession.close()
                        finish(DisconnectInfo.Code.TCP_CONNECT_FAILED, "Couldn't establish the tun interface")
                        return
                    }
                    tunFd = fd
                    established = true
                    startTxThread(fd)
                }

                attempt = 0
                session = newSession
                callbacks.onConnected()

                runRxLoop(newSession)
                newSession.close()
                if (session === newSession) session = null

                if (!running.get()) break
            }

            if (!autoReconnect()) {
                finishWithoutRetry(established, outcome.exceptionOrNull())
                return
            }

            attempt++
            if (attempt > DsvpnConstants.RECONNECT_ATTEMPTS) {
                finish(
                    DisconnectInfo.Code.RECONNECT_EXHAUSTED,
                    "Gave up after ${DsvpnConstants.RECONNECT_ATTEMPTS} attempts"
                )
                return
            }

            val delaySeconds = minOf(attempt - 1, 3)
            callbacks.onReconnecting(attempt)
            if (delaySeconds > 0) {
                try {
                    Thread.sleep(delaySeconds * 1000L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }

        if (stopRequested) {
            finish(DisconnectInfo.Code.STOPPED_BY_USER, "Stopped")
        }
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
        running.set(false)
        session?.close()
        callbacks.onStopped(DisconnectInfo.of(code, detail, profileId))
    }

    private fun connectAndHandshake(): Session {
        val socket = Socket()
        try {
            // Binding creates the file descriptor that protect() needs.
            socket.bind(InetSocketAddress(0))

            // Must precede connect(), or the socket is routed into its own tunnel.
            if (!callbacks.protectSocket(socket)) {
                throw IOException("VpnService.protect() failed")
            }
            socket.tcpNoDelay = true
            socket.keepAlive = true
            socket.connect(InetSocketAddress(serverAddress, serverPort), DsvpnConstants.TIMEOUT_MS)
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

            Log.i(TAG, "Handshake succeeded with $serverAddress:$serverPort")
            return Session(socket, out, PacketCodec(sessionStates.tx, sessionStates.rx))
        } catch (error: Throwable) {
            runCatching { socket.close() }
            throw error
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
        rxThread = Thread.currentThread()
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
        } finally {
            rxThread = null
        }
    }

    private companion object {
        const val TAG = "DsvpnTunnel"
    }
}
