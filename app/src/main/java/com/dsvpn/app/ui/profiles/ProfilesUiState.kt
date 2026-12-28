package com.dsvpn.app.ui.profiles

import com.dsvpn.app.data.model.VpnProfile

data class ProfilesUiState(
    val profiles: List<VpnProfile> = emptyList(),
    val activeProfileId: String? = null,
    val tunnelProfileId: String? = null,
    val isConnected: Boolean = false,
    val isEngaged: Boolean = false,
    val isSelectionMode: Boolean = false,
    val selectedProfileIds: Set<String> = emptySet()
)
