package com.dsvpn.app.vpn

import android.system.Os
import android.system.OsConstants
import java.net.InetAddress

object TunnelIpv6 {

    private val PREFIX = byteArrayOf(0xfd.toByte(), 0x44, 0x53, 0x56, 0x50, 0x4e, 0, 0, 0, 0, 0, 0)

    /** The server only forwards IPv6 from this address. Ported from `make_tun6_address` in upstream `src/vpn.c`. */
    fun addressFor(tunnelIpv4: String): InetAddress =
        InetAddress.getByAddress(PREFIX + Os.inet_pton(OsConstants.AF_INET, tunnelIpv4).address)
}
