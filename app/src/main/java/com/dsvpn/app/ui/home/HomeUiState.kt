package com.dsvpn.app.ui.home

import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile

data class HomeUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val activeProfile: VpnProfile? = null
)
