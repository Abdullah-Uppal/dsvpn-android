package com.dsvpn.app.vpn

import com.dsvpn.app.vpn.crypto.Charm

/** Tx and rx are continuous cipher streams: process packets in order, and reconnect after any failure. */
class PacketCodec(private val txState: IntArray, private val rxState: IntArray) {

    fun interface PacketSink {
        fun onPacket(buffer: ByteArray, offset: Int, length: Int)
    }

    val headerLength = DsvpnConstants.HEADER_LEN

    private val tagScratch = ByteArray(Charm.FULL_TAG_LEN)

    private val rxBuffer = ByteArray(DsvpnConstants.HEADER_LEN + DsvpnConstants.MAX_PACKET_LEN)
    private var rxPos = 0

    private var decryptedLength = NONE

    fun encode(frame: ByteArray, payloadLength: Int): Int {
        require(payloadLength in 1..MAX_WIRE_LEN) { "payload out of range: $payloadLength" }
        require(frame.size >= headerLength + payloadLength) { "frame too small" }

        Charm.encrypt(txState, frame, headerLength, payloadLength, tagScratch)

        frame[0] = (payloadLength and 0xff).toByte()
        frame[1] = ((payloadLength ushr 8) and 0xff).toByte()
        System.arraycopy(tagScratch, 0, frame, 2, DsvpnConstants.TAG_LEN)

        return headerLength + payloadLength
    }

    val receiveBuffer: ByteArray get() = rxBuffer

    val receiveOffset: Int get() = rxPos

    val receiveCapacity: Int get() = rxBuffer.size - rxPos

    fun drain(bytesRead: Int, sink: PacketSink): Boolean {
        require(bytesRead in 0..receiveCapacity) { "read past buffer: $bytesRead" }
        rxPos += bytesRead

        while (true) {
            if (decryptedLength == NONE) {
                if (rxPos < DsvpnConstants.HEADER_LEN) return true

                val length = (rxBuffer[0].toInt() and 0xff) or ((rxBuffer[1].toInt() and 0xff) shl 8)
                if (length == 0) return false
                if (rxPos < DsvpnConstants.HEADER_LEN + length) return true

                val verified = Charm.decrypt(
                    rxState,
                    rxBuffer,
                    DsvpnConstants.HEADER_LEN,
                    length,
                    rxBuffer,
                    2,
                    DsvpnConstants.TAG_LEN
                )
                if (!verified) return false
                decryptedLength = length
            }

            val length = decryptedLength
            sink.onPacket(rxBuffer, DsvpnConstants.HEADER_LEN, length)

            val consumed = DsvpnConstants.HEADER_LEN + length
            val remaining = rxPos - consumed
            if (remaining > 0) {
                System.arraycopy(rxBuffer, consumed, rxBuffer, 0, remaining)
            }
            rxPos = remaining
            decryptedLength = NONE
        }
    }

    companion object {
        const val MAX_WIRE_LEN = 65535

        private const val NONE = -1
    }
}
