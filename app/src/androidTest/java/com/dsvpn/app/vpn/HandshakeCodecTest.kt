package com.dsvpn.app.vpn

import com.dsvpn.app.vpn.crypto.Charm
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandshakeCodecTest {

    private val psk = ByteArray(32) { (0x5a + it).toByte() }

    @Test
    fun handshake_serverAcceptsClientHelloAndKeysAgree() {
        val kx = Handshake.deriveKeyExchangeState(psk)

        val clientState = kx.copyOf()
        val pkt1 = Handshake.buildPkt1(clientState, nowSeconds = 1_700_000_000L)
        assertEquals(72, pkt1.size)

        val serverState = kx.copyOf()
        val serverHash = Charm.hash(serverState, pkt1, 0, 40)
        assertTrue(
            "server rejected the client hello",
            Charm.constantTimeEquals(serverHash, pkt1.copyOfRange(40, 72))
        )

        var ts = 0L
        for (i in 7 downTo 0) ts = (ts shl 8) or (pkt1[32 + i].toLong() and 0xff)
        assertEquals("timestamp must be little-endian on the wire", 1_700_000_000L, ts)

        val pkt2 = ByteArray(64)
        Charm.randomBytes(32).copyInto(pkt2, 0)
        Charm.hash(serverState, pkt2, 0, 32).copyInto(pkt2, 32)

        val serverK = Charm.hash(serverState, null)
        val serverTx = Charm.newState()
        Charm.stateInit(serverTx, serverK, ByteArray(16).also { it[0] = 1 })
        val serverRx = Charm.newState()
        Charm.stateInit(serverRx, serverK, ByteArray(16))

        assertTrue("client rejected the server response", Handshake.verifyPkt2(clientState, pkt2))
        val client = Handshake.deriveSessionStates(clientState)

        assertArrayEquals("client tx must equal server rx", client.tx, serverRx)
        assertArrayEquals("client rx must equal server tx", client.rx, serverTx)
    }

    @Test
    fun handshake_rejectsWrongKey() {
        val kx = Handshake.deriveKeyExchangeState(psk)
        val clientState = kx.copyOf()
        Handshake.buildPkt1(clientState, nowSeconds = 1_700_000_000L)

        val otherKx = Handshake.deriveKeyExchangeState(ByteArray(32) { it.toByte() })
        val pkt2 = ByteArray(64)
        Charm.randomBytes(32).copyInto(pkt2, 0)
        Charm.hash(otherKx, pkt2, 0, 32).copyInto(pkt2, 32)

        assertFalse(Handshake.verifyPkt2(clientState, pkt2))
    }

    @Test
    fun codec_roundTripsThroughAPeer() {
        val (client, server) = pair()

        val packet = ipv4Packet(size = 120)
        val frame = ByteArray(client.headerLength + packet.size)
        packet.copyInto(frame, client.headerLength)
        val frameLength = client.encode(frame, packet.size)
        assertEquals(8 + 120, frameLength)
        assertEquals(120, (frame[0].toInt() and 0xff) or ((frame[1].toInt() and 0xff) shl 8))

        val received = mutableListOf<ByteArray>()
        assertTrue(server.feed(frame, 0, frameLength, received))
        assertEquals(1, received.size)
        assertArrayEquals(packet, received[0])
    }

    @Test
    fun codec_reassemblesFragmentedAndCoalescedFrames() {
        val (client, server) = pair()

        val packets = listOf(ipv4Packet(64), ipv4Packet(1400), ipv4Packet(1))
        val stream = ByteArray(packets.sumOf { it.size + 8 })
        var offset = 0
        for (packet in packets) {
            val frame = ByteArray(client.headerLength + packet.size)
            packet.copyInto(frame, client.headerLength)
            val length = client.encode(frame, packet.size)
            frame.copyInto(stream, offset, 0, length)
            offset += length
        }

        val received = mutableListOf<ByteArray>()
        for (i in 0 until offset) {
            assertTrue(server.feed(stream, i, 1, received))
        }
        assertEquals(3, received.size)
        packets.forEachIndexed { i, expected -> assertArrayEquals(expected, received[i]) }

        val (client2, server2) = pair()
        var offset2 = 0
        val stream2 = ByteArray(offset)
        for (packet in packets) {
            val frame = ByteArray(client2.headerLength + packet.size)
            packet.copyInto(frame, client2.headerLength)
            val length = client2.encode(frame, packet.size)
            frame.copyInto(stream2, offset2, 0, length)
            offset2 += length
        }
        val received2 = mutableListOf<ByteArray>()
        assertTrue(server2.feed(stream2, 0, offset2, received2))
        assertEquals(3, received2.size)
        packets.forEachIndexed { i, expected -> assertArrayEquals(expected, received2[i]) }
    }

    @Test
    fun codec_reportsCorruptionOnTamperedPayload() {
        val (client, server) = pair()

        val packet = ipv4Packet(200)
        val frame = ByteArray(client.headerLength + packet.size)
        packet.copyInto(frame, client.headerLength)
        val length = client.encode(frame, packet.size)
        frame[client.headerLength + 10] = (frame[client.headerLength + 10].toInt() xor 0xff).toByte()

        assertFalse(server.feed(frame, 0, length, mutableListOf()))
    }

    @Test
    fun codec_reportsCorruptionOnZeroLength() {
        val (_, server) = pair()
        val bogus = ByteArray(16)
        assertFalse(server.feed(bogus, 0, bogus.size, mutableListOf()))
    }

    private fun pair(): Pair<PacketCodec, PacketCodec> {
        val kx = Handshake.deriveKeyExchangeState(psk)
        val clientState = kx.copyOf()
        val pkt1 = Handshake.buildPkt1(clientState, nowSeconds = 1_700_000_000L)

        val serverState = kx.copyOf()
        Charm.hash(serverState, pkt1, 0, 40)
        val pkt2 = ByteArray(64)
        Charm.randomBytes(32).copyInto(pkt2, 0)
        Charm.hash(serverState, pkt2, 0, 32).copyInto(pkt2, 32)
        check(Handshake.verifyPkt2(clientState, pkt2))

        val client = Handshake.deriveSessionStates(clientState)
        return PacketCodec(client.tx.copyOf(), client.rx.copyOf()) to
            PacketCodec(client.rx.copyOf(), client.tx.copyOf())
    }

    private fun PacketCodec.feed(
        source: ByteArray,
        offset: Int,
        length: Int,
        into: MutableList<ByteArray>
    ): Boolean {
        System.arraycopy(source, offset, receiveBuffer, receiveOffset, length)
        return drain(length) { buffer, packetOffset, packetLength ->
            into += buffer.copyOfRange(packetOffset, packetOffset + packetLength)
        }
    }

    private fun ipv4Packet(size: Int) = ByteArray(size) { (0x45 + it).toByte() }
        .also { if (it.isNotEmpty()) it[0] = 0x45 }
}
