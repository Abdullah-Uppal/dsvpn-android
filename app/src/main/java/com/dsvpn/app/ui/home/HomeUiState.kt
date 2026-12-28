package com.dsvpn.app.ui.home

import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.vpn.DisconnectInfo

data class HomeUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val activeProfile: VpnProfile? = null,
    val lastDisconnect: DisconnectInfo? = null,
    val hasKey: Boolean = false
) {
    val canConnect: Boolean get() = activeProfile != null && hasKey

    val failureMessage: String?
        get() = lastDisconnect
            ?.takeIf { connectionState is ConnectionState.Disconnected && it.isFailure }
            ?.userMessage
}
