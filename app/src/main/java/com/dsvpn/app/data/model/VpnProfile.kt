package com.dsvpn.app.data.model

import com.dsvpn.app.vpn.DsvpnConstants
import kotlinx.serialization.Serializable

@Serializable
data class VpnProfile(
    val id: String,
    val name: String,
    val serverAddress: String,
    val serverPort: Int = DsvpnConstants.DEFAULT_PORT,
    val localTunIp: String = DsvpnConstants.DEFAULT_LOCAL_TUN_IP,
    val remoteTunIp: String = DsvpnConstants.DEFAULT_REMOTE_TUN_IP,
    val dnsServers: List<String> = DEFAULT_DNS,
    val mtu: Int = DsvpnConstants.DEFAULT_MTU,
    val vpnApps: VpnApps = VpnApps()
) {
    val endpoint: String get() = "$serverAddress:$serverPort"

    companion object {
        val DEFAULT_DNS = listOf("9.9.9.9", "149.112.112.112")
    }
}
