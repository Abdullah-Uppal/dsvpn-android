package com.dsvpn.app.vpn

import com.dsvpn.app.vpn.crypto.Charm

class HandshakeException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Ported from `client_key_exchange` in upstream `src/vpn.c`; integers are little-endian. */
object Handshake {

    fun deriveKeyExchangeState(psk: ByteArray): IntArray {
        require(psk.size == DsvpnConstants.KEY_LEN) {
            "PSK must be ${DsvpnConstants.KEY_LEN} bytes, was ${psk.size}"
        }
        val state = Charm.newState()
        Charm.stateInit(state, psk, DsvpnConstants.KEY_EXCHANGE_IV)
        return state
    }

    fun buildPkt1(state: IntArray, nowSeconds: Long = System.currentTimeMillis() / 1000): ByteArray {
        val pkt1 = ByteArray(DsvpnConstants.PKT1_LEN)
        Charm.randomBytes(32).copyInto(pkt1, 0)

        var ts = nowSeconds
        for (i in 0 until 8) {
            pkt1[32 + i] = (ts and 0xff).toByte()
            ts = ts ushr 8
        }

        Charm.hash(state, pkt1, 0, 40).copyInto(pkt1, 40)
        return pkt1
    }

    fun verifyPkt2(state: IntArray, pkt2: ByteArray): Boolean {
        if (pkt2.size != DsvpnConstants.PKT2_LEN) return false
        val expected = Charm.hash(state, pkt2, 0, 32)
        return Charm.constantTimeEquals(expected, pkt2.copyOfRange(32, 64))
    }

    fun deriveSessionStates(state: IntArray): SessionStates {
        val k = Charm.hash(state, null)

        val tx = Charm.newState()
        Charm.stateInit(tx, k, ByteArray(Charm.IV_LEN))

        val rx = Charm.newState()
        Charm.stateInit(rx, k, ByteArray(Charm.IV_LEN).also { it[0] = 1 })

        Charm.memzero(k)
        return SessionStates(tx, rx)
    }

    data class SessionStates(val tx: IntArray, val rx: IntArray) {
        override fun equals(other: Any?): Boolean =
            other is SessionStates && tx.contentEquals(other.tx) && rx.contentEquals(other.rx)

        override fun hashCode(): Int = 31 * tx.contentHashCode() + rx.contentHashCode()
    }
}
