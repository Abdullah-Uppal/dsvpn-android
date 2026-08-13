package com.dsvpn.app.ui.editprofile

import com.dsvpn.app.data.model.VpnProtocol

data class EditProfileUiState(
    val profileId: String? = null,
    val name: String = "",
    val address: String = "",
    val port: String = "443",
    val tunnelIp: String = "10.8.0.2",
    val protocol: VpnProtocol = VpnProtocol.WIREGUARD,
    val isNewProfile: Boolean = true
) {
    val isSaveEnabled: Boolean get() = name.isNotBlank() && address.isNotBlank()
}
