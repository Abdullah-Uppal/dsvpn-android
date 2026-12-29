package com.dsvpn.app.vpn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkTest {

    @Test
    fun recognisesLocalAddresses() {
        for (host in listOf(
            "192.168.1.10", "10.0.2.2", "172.16.0.1", "172.31.255.1", "169.254.1.1", "100.64.0.1",
            "fe80::1", "fd00::1", "server.local", "Server.LOCAL."
        )) {
            assertTrue(host, LocalNetwork.isLocalHost(host))
        }
    }

    @Test
    fun ignoresPublicAddressesAndLoopback() {
        for (host in listOf(
            "8.8.8.8", "172.32.0.1", "192.169.1.1", "100.128.0.1", "127.0.0.1",
            "2606:4700:4700::1111", "::1", "example.com", "localhost", ""
        )) {
            assertFalse(host, LocalNetwork.isLocalHost(host))
        }
    }
}
