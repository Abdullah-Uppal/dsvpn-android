package com.dsvpn.app.vpn

object DsvpnConstants {

    const val TAG_LEN = 6

    const val HEADER_LEN = 2 + TAG_LEN

    const val MAX_PACKET_LEN = 65536

    const val TIMEOUT_MS = 60_000

    const val RECONNECT_ATTEMPTS = 100

    const val TS_TOLERANCE_SECONDS = 7200L

    const val DEFAULT_PORT = 443

    const val DEFAULT_LOCAL_TUN_IP = "192.168.192.1"

    const val DEFAULT_REMOTE_TUN_IP = "192.168.192.254"

    const val DEFAULT_MTU = 1400

    val KEY_EXCHANGE_IV: ByteArray = "VPN Key Exchange".toByteArray(Charsets.US_ASCII)

    const val KEY_LEN = 32

    const val PKT1_LEN = 32 + 8 + 32
    const val PKT2_LEN = 32 + 32
}
