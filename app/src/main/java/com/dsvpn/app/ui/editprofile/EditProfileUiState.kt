package com.dsvpn.app.ui.editprofile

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
    val keyError: String? = null
) {
    val hasKey: Boolean get() = keyFingerprint != null

    val isSaveEnabled: Boolean get() = name.isNotBlank() && serverAddress.isNotBlank()
}
