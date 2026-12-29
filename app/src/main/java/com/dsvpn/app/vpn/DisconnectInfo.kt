package com.dsvpn.app.vpn

import kotlinx.serialization.Serializable

@Serializable
data class DisconnectInfo(
    val code: Code,
    val detail: String,
    val timestampMillis: Long,
    val profileId: String?
) {
    @Serializable
    enum class Code {
        TCP_CONNECT_FAILED,
        HANDSHAKE_FAILED,
        TUNNEL_SETUP_FAILED,
        LOCAL_NETWORK_BLOCKED,
        DECRYPT_FAILED,
        RECONNECT_EXHAUSTED,
        CONNECTION_LOST,
        STOPPED_BY_USER,
        REVOKED,
        MISSING_CONFIGURATION,
        MISSING_KEY
    }

    val userMessage: String
        get() = when (code) {
            Code.TCP_CONNECT_FAILED -> "Couldn't reach the server."
            Code.HANDSHAKE_FAILED -> "Couldn't complete the secure handshake. Check the key."
            Code.TUNNEL_SETUP_FAILED -> "Couldn't set up the VPN. Check the tunnel IP and DNS servers."
            Code.LOCAL_NETWORK_BLOCKED ->
                "Android is blocking your local network. Allow Nearby devices for dsvpn in Android settings."
            Code.DECRYPT_FAILED -> "Connection became corrupted and was closed."
            Code.RECONNECT_EXHAUSTED -> "All reconnection attempts failed."
            Code.CONNECTION_LOST -> "The connection dropped. Auto-reconnect is off."
            Code.STOPPED_BY_USER -> "Disconnected."
            Code.REVOKED -> "Another VPN took over the connection."
            Code.MISSING_CONFIGURATION -> "No server configuration found."
            Code.MISSING_KEY -> "No VPN key found for this profile."
        }

    val isFailure: Boolean get() = code != Code.STOPPED_BY_USER

    companion object {
        fun of(code: Code, detail: String, profileId: String?) = DisconnectInfo(
            code = code,
            detail = detail,
            timestampMillis = System.currentTimeMillis(),
            profileId = profileId
        )
    }
}
