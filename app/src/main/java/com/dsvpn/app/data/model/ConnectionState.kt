package com.dsvpn.app.data.model

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val profileId: String) : ConnectionState

    data class Reconnecting(
        val profileId: String,
        val attempt: Int,
        /** Null when retries are unlimited. */
        val maxAttempts: Int?
    ) : ConnectionState

    val activeProfileId: String?
        get() = when (this) {
            is Connected -> profileId
            is Reconnecting -> profileId
            else -> null
        }

    val isEngaged: Boolean get() = this !is Disconnected
}
