package com.dsvpn.app.vpn.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Expected values were generated from upstream dsvpn's `charm.c`. */
class CharmVectorsTest {

    private val key = ByteArray(32) { it.toByte() }
    private val kxIv = "VPN Key Exchange".toByteArray(Charsets.US_ASCII)

    @Test
    fun stateInit_matchesUpstream() {
        val st = Charm.newState()
        Charm.stateInit(st, key, kxIv)
        assertEquals(
            "180501f7972cea9966660cf3a4d7aa7b17971229ec43d077f4cee2140f6e0ecd" +
                "c523b9e50bbbed7c81bead2b693d2d61",
            st.toHex()
        )
    }

    @Test
    fun handshake_hashChain_matchesUpstream() {
        val st = Charm.newState()
        Charm.stateInit(st, key, kxIv)

        val pkt1 = ByteArray(72)
        for (i in 0 until 32) pkt1[i] = (0xa0 + i).toByte()
        var ts = 1_700_000_000L
        for (i in 0 until 8) {
            pkt1[32 + i] = (ts and 0xff).toByte()
            ts = ts ushr 8
        }
        val h1 = Charm.hash(st, pkt1, 0, 40)
        System.arraycopy(h1, 0, pkt1, 40, 32)

        assertEquals(
            "a0a1a2a3a4a5a6a7a8a9aaabacadaeafb0b1b2b3b4b5b6b7b8b9babbbcbdbebf" +
                "00f15365000000003780a84ac6304005" +
                "1176e8f35a6302c456afb8a8fd9d1cae52d1d32d6ff78b82",
            pkt1.toHex()
        )
        assertEquals(
            "921a1fbea181f621189f1a994347727483cac2f80b00873ed0648b04e7e7dba2" +
                "5dd09eb78e72d8dca7230796866ea095",
            st.toHex()
        )

        val pkt2 = ByteArray(64)
        for (i in 0 until 32) pkt2[i] = (0x50 + i).toByte()
        val h2 = Charm.hash(st, pkt2, 0, 32)
        assertEquals("678109a9f0586975254e5a9d44a42fcb5002aff7f4cd62cb540623f29d89262b", h2.toHex())
        assertEquals(
            "0a96dbf6b38345ffdad76f5db89d2b2119fb9116403739db4435e565c31b717c" +
                "f7345e3fbdbc64183fe6f658cc187f81",
            st.toHex()
        )

        val k = Charm.hash(st, null)
        assertEquals("484d76e310b647093b52f3e7a48613b3d1ed0edcf9521495c43b0933412029f6", k.toHex())

        val txSt = Charm.newState()
        Charm.stateInit(txSt, k, ByteArray(16))
        assertEquals(
            "81a1d8117d63cc7439198306444f413463ea371e3146dec32277270635fcd0b5" +
                "bc21b6f5c0c2afa02b9260e9a8e7f861",
            txSt.toHex()
        )

        val rxSt = Charm.newState()
        Charm.stateInit(rxSt, k, ByteArray(16).also { it[0] = 1 })
        assertEquals(
            "42349510c30c4a661c75f57beeeb84a55df49d38a7018ebf5ca3fad68cc8f4cd" +
                "54ead0f4a7dd04bc6ee580a0a5df9d81",
            rxSt.toHex()
        )
    }

    @Test
    fun encrypt_chainsStateAcrossPackets() {
        val txSt = sessionState(ivFirstByte = 0)

        val msg = ByteArray(40) { (0x10 + it).toByte() }
        val tag = ByteArray(16)
        Charm.encrypt(txSt, msg, 0, 40, tag)
        assertEquals(
            "01c9b39260d9756a1e9a0322285c515b92b5361dd198cd49bc39daf19321c9bbb4b68bb54ecbefe0",
            msg.toHex()
        )
        assertEquals("008a378097f60c81cbc98a84f9117763", tag.toHex())

        val msg2 = ByteArray(40) { (0x10 + it).toByte() }
        Charm.encrypt(txSt, msg2, 0, 40, tag)
        assertEquals(
            "67d2f684656a1ff10a469e141489c3bd07aa59d4ba36069c2d182229409359f223345d97836cc607",
            msg2.toHex()
        )
        assertEquals("8009284c2d5867e3bfd1459e871fbef3", tag.toHex())
    }

    @Test
    fun decrypt_roundTripsWithSixByteTag() {
        val encSt = sessionState(ivFirstByte = 0)
        val buf = ByteArray(40) { (0x10 + it).toByte() }
        val tag = ByteArray(16)
        Charm.encrypt(encSt, buf, 0, 40, tag)

        val decSt = sessionState(ivFirstByte = 0)
        assertTrue(Charm.decrypt(decSt, buf, 0, 40, tag, 0, TAG_LEN))
        assertArrayEquals(ByteArray(40) { (0x10 + it).toByte() }, buf)
    }

    @Test
    fun decrypt_rejectsTamperedTag() {
        val encSt = sessionState(ivFirstByte = 0)
        val buf = ByteArray(40) { (0x10 + it).toByte() }
        val tag = ByteArray(16)
        Charm.encrypt(encSt, buf, 0, 40, tag)
        tag[0] = (tag[0].toInt() xor 0x01).toByte()

        val decSt = sessionState(ivFirstByte = 0)
        assertFalse(Charm.decrypt(decSt, buf, 0, 40, tag, 0, TAG_LEN))
    }

    @Test
    fun encryptDecrypt_honoursOffsets() {
        val encSt = sessionState(ivFirstByte = 0)
        val frame = ByteArray(8 + 40)
        for (i in 0 until 40) frame[8 + i] = (0x10 + i).toByte()
        val tag = ByteArray(16)
        Charm.encrypt(encSt, frame, 8, 40, tag)

        assertEquals(
            "01c9b39260d9756a1e9a0322285c515b92b5361dd198cd49bc39daf19321c9bbb4b68bb54ecbefe0",
            frame.copyOfRange(8, 48).toHex()
        )
        assertArrayEquals(ByteArray(8), frame.copyOfRange(0, 8))

        val decSt = sessionState(ivFirstByte = 0)
        assertTrue(Charm.decrypt(decSt, frame, 8, 40, tag, 0, TAG_LEN))
        assertEquals("101112131415161718191a1b1c1d1e1f202122232425262728292a2b2c2d2e2f3031323334353637",
            frame.copyOfRange(8, 48).toHex())
    }

    @Test
    fun constantTimeEquals_behavesLikeEquals() {
        val a = ByteArray(32) { it.toByte() }
        assertTrue(Charm.constantTimeEquals(a, a.copyOf()))
        assertFalse(Charm.constantTimeEquals(a, a.copyOf().also { it[31] = 0x7f }))
        assertFalse(Charm.constantTimeEquals(a, ByteArray(31)))
    }

    private fun sessionState(ivFirstByte: Int): IntArray {
        val k = "484d76e310b647093b52f3e7a48613b3d1ed0edcf9521495c43b0933412029f6".fromHex()
        val st = Charm.newState()
        Charm.stateInit(st, k, ByteArray(16).also { it[0] = ivFirstByte.toByte() })
        return st
    }

    private companion object {
        const val TAG_LEN = 6

        fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

        fun IntArray.toHex() = joinToString("") { "%08x".format(it) }

        fun String.fromHex() = ByteArray(length / 2) {
            substring(it * 2, it * 2 + 2).toInt(16).toByte()
        }
    }
}
