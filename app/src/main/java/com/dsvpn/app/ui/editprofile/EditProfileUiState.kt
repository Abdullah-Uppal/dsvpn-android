package com.dsvpn.app.ui.editprofile

import android.system.Os
import android.system.OsConstants
import java.net.InetAddress

data class EditProfileUiState(
    val profileId: String? = null,
    val name: String = "",
    val serverAddress: String = "",
    val port: String = "443",
    val localTunIp: String = "192.168.192.1",
    val remoteTunIp: String = "192.168.192.254",
    val dnsServers: String = "9.9.9.9, 149.112.112.112",
    val isNewProfile: Boolean = true,

    val keyFingerprint: String? = null,
    val keyError: String? = null,

    val isSaving: Boolean = false,
    val isSaved: Boolean = false
) {
    val hasKey: Boolean get() = keyFingerprint != null

    // Blank fields are fine: saving fills in the defaults.
    val portError: String? =
        "Enter a port from 1 to 65535".takeUnless { port.isBlank() || port.toIntOrNull() in 1..65535 }

    val localTunIpError: String? = tunnelIpError(localTunIp)

    val remoteTunIpError: String? = tunnelIpError(remoteTunIp)

    val dnsServersError: String? = "Enter IP addresses separated by commas".takeUnless {
        parseDnsServers(dnsServers).all { server ->
            val address = parseIp(server, OsConstants.AF_INET) ?: parseIp(server, OsConstants.AF_INET6)
            address != null && !address.isLoopbackAddress && !address.isAnyLocalAddress
        }
    }

    val isSaveEnabled: Boolean
        get() = name.isNotBlank() && serverAddress.isNotBlank() && !isSaving &&
            portError == null && localTunIpError == null && remoteTunIpError == null && dnsServersError == null

    companion object {
        fun parseDnsServers(text: String): List<String> =
            text.split(",").map(String::trim).filter(String::isNotEmpty)

        private fun tunnelIpError(text: String): String? = "Enter an IPv4 address".takeUnless {
            text.isBlank() || parseIp(text.trim(), OsConstants.AF_INET)?.let {
                !it.isLoopbackAddress && !it.isAnyLocalAddress && !it.isMulticastAddress
            } == true
        }

        /** Unlike InetAddress.getByName(), never falls back to a DNS lookup. */
        private fun parseIp(text: String, family: Int): InetAddress? =
            runCatching { Os.inet_pton(family, text) }.getOrNull()
    }
}
