package com.dsvpn.app.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

sealed interface DsvpnDestination : NavKey {
    @Serializable
    data object Home : DsvpnDestination

    @Serializable
    data object Profiles : DsvpnDestination

    @Serializable
    data object Settings : DsvpnDestination

    @Serializable
    data class EditProfile(val profileId: String? = null) : DsvpnDestination

    /** Edits the unsaved draft held by the [editor] screen below it. */
    @Serializable
    data class VpnApps(val editor: EditProfile) : DsvpnDestination
}
