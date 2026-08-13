package com.dsvpn.app.navigation

import androidx.annotation.DrawableRes
import com.dsvpn.app.R

data class TopLevelDestination(
    val destination: DsvpnDestination,
    val label: String,
    @param:DrawableRes val selectedIcon: Int,
    @param:DrawableRes val unselectedIcon: Int
)

val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(
        destination = DsvpnDestination.Home,
        label = "Home",
        selectedIcon = R.drawable.ic_home_filled,
        unselectedIcon = R.drawable.ic_home_outlined
    ),
    TopLevelDestination(
        destination = DsvpnDestination.Profiles,
        label = "Profiles",
        selectedIcon = R.drawable.ic_list_alt_filled,
        unselectedIcon = R.drawable.ic_list_alt_outlined
    ),
    TopLevelDestination(
        destination = DsvpnDestination.Settings,
        label = "Settings",
        selectedIcon = R.drawable.ic_settings_filled,
        unselectedIcon = R.drawable.ic_settings_outlined
    )
)
