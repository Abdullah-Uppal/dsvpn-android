package com.dsvpn.app.data.model

enum class VpnProtocol(val label: String) {
    WIREGUARD("WireGuard"),
    OPENVPN("OpenVPN"),
    IPSEC("IPSec")
}

data class VpnProfile(
    val id: String,
    val name: String,
    val address: String,
    val protocol: VpnProtocol,
    val port: Int = 443,
    val tunnelIp: String = "10.8.0.2"
)
