package com.dsvpn.app.data.model

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val profileId: String) : ConnectionState
}
