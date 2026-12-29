package com.dsvpn.app.data.model

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val profileId: String?) : ConnectionState
    data class Connected(
        val profileId: String,
        /** True when only the apps the user selected use the VPN. */
        val onlySelectedApps: Boolean = false
    ) : ConnectionState

    data class Reconnecting(
        val profileId: String,
        val attempt: Int,
        /** Null when retries are unlimited. */
        val maxAttempts: Int?
    ) : ConnectionState

    val activeProfileId: String?
        get() = when (this) {
            is Connecting -> profileId
            is Connected -> profileId
            is Reconnecting -> profileId
            Disconnected -> null
        }

    val isEngaged: Boolean get() = this !is Disconnected
}
