package com.dsvpn.app.ui.editprofile

import android.system.Os
import android.system.OsConstants
import com.dsvpn.app.data.InstalledApp
import com.dsvpn.app.data.model.VpnApps
import java.net.InetAddress

data class EditProfileUiState(
    val profileId: String? = null,
    val name: String = "",
    val serverAddress: String = "",
    val port: String = "443",
    val localTunIp: String = "192.168.192.1",
    val remoteTunIp: String = "192.168.192.254",
    val dnsServers: String = "9.9.9.9, 149.112.112.112",
    val vpnApps: VpnApps = VpnApps(),
    /** Null while loading. */
    val installedApps: List<InstalledApp>? = null,
    val isNewProfile: Boolean = true,

    val keyFingerprint: String? = null,
    val hasNewKey: Boolean = false,
    val keyError: String? = null,

    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    /** True if the save changed the settings of the running tunnel. */
    val needsReconnect: Boolean = false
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

    /** Selected apps can be uninstalled, and those do not count. */
    val selectedAppNames: List<String>? =
        installedApps?.filter { it.packageName in vpnApps.selected }?.map { it.label }

    val vpnAppsError: String? = "Select at least one app".takeIf {
        vpnApps.onlySelected && (vpnApps.selected.isEmpty() || selectedAppNames?.isEmpty() == true)
    }

    val vpnAppsSummary: String
        get() {
            val names = selectedAppNames.orEmpty()
            return when {
                !vpnApps.onlySelected -> "All apps"
                names.isEmpty() -> "Only selected apps"
                names.size == 1 -> names[0]
                names.size == 2 -> "${names[0]} and ${names[1]}"
                else -> "${names[0]}, ${names[1]} and ${names.size - 2} more"
            }
        }

    /** Only what the user can edit, to tell whether anything changed. */
    val edits: List<Any>
        get() = listOf(name, serverAddress, port, localTunIp, remoteTunIp, dnsServers, vpnApps, hasNewKey)

    val isSaveEnabled: Boolean
        get() = name.isNotBlank() && serverAddress.isNotBlank() && !isSaving &&
            portError == null && localTunIpError == null && remoteTunIpError == null && dnsServersError == null &&
            vpnAppsError == null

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
