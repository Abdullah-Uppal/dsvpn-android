package com.dsvpn.app.ui.home

import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.vpn.DisconnectInfo
import com.dsvpn.app.vpn.LocalNetwork

data class HomeUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val activeProfile: VpnProfile? = null,
    val lastDisconnect: DisconnectInfo? = null,
    val hasKey: Boolean = false,
    /** True until the stored profiles are known: too early to say that one is missing. */
    val isLoading: Boolean = false
) {
    val canConnect: Boolean get() = activeProfile != null && hasKey

    /** A hostname only turns out to be local once a connection has been blocked. */
    val usesLocalNetwork: Boolean
        get() = activeProfile != null && (
            LocalNetwork.isLocalHost(activeProfile.serverAddress) ||
                lastDisconnect?.code == DisconnectInfo.Code.LOCAL_NETWORK_BLOCKED &&
                lastDisconnect.profileId == activeProfile.id
            )

    val failureMessage: String?
        get() = lastDisconnect
            ?.takeIf { connectionState is ConnectionState.Disconnected && it.isFailure }
            ?.userMessage
}
