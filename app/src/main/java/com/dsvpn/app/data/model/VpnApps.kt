package com.dsvpn.app.data.model

import kotlinx.serialization.Serializable

/** Which apps use the VPN. */
@Serializable
data class VpnApps(
    val onlySelected: Boolean = false,
    val selected: Set<String> = emptySet()
) {
    /** Package names to limit the VPN to. Empty means every app uses it. */
    val allowed: Set<String> get() = if (onlySelected) selected else emptySet()
}
