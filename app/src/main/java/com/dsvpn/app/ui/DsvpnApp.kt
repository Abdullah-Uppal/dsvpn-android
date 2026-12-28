package com.dsvpn.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.dsvpn.app.navigation.DsvpnDestination
import com.dsvpn.app.ui.components.DsvpnBottomBar
import com.dsvpn.app.ui.editprofile.EditProfileRoute
import com.dsvpn.app.ui.home.HomeRoute
import com.dsvpn.app.ui.profiles.ProfilesRoute
import com.dsvpn.app.ui.settings.SettingsRoute

private val NoTransitionMetadata =
    NavDisplay.transitionSpec { fadeIn() togetherWith fadeOut() } +
        NavDisplay.popTransitionSpec { fadeIn() togetherWith fadeOut() }

@Composable
fun DsvpnApp() {
    val backStack = rememberNavBackStack(DsvpnDestination.Home)
    val currentDestination = backStack.lastOrNull() as? DsvpnDestination
    val showBottomBar = currentDestination is DsvpnDestination.Home ||
        currentDestination is DsvpnDestination.Profiles ||
        currentDestination is DsvpnDestination.Settings

    Scaffold(
        contentWindowInsets = WindowInsets(),
        bottomBar = {
            if (showBottomBar) {
                DsvpnBottomBar(
                    currentDestination = currentDestination,
                    onNavigate = { destination ->
                        if (destination != currentDestination) {
                            backStack.clear()
                            backStack.add(destination)
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavDisplay(
            backStack = backStack,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            transitionSpec = {
                slideInHorizontally(initialOffsetX = { it / 2 }) + fadeIn() togetherWith
                    slideOutHorizontally() + fadeOut()
            },
            popTransitionSpec = {
                slideInHorizontally() + fadeIn() togetherWith
                    slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut()
            },
            predictivePopTransitionSpec = {
                slideInHorizontally() + fadeIn() togetherWith
                    slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut()
            },
            entryProvider = entryProvider {
                entry<DsvpnDestination.Home>(metadata = NoTransitionMetadata) {
                    HomeRoute(
                        onOpenActiveProfile = {
                            backStack.clear()
                            backStack.add(DsvpnDestination.Profiles)
                        }
                    )
                }
                entry<DsvpnDestination.Profiles>(metadata = NoTransitionMetadata) {
                    ProfilesRoute(
                        onAddProfile = { backStack.add(DsvpnDestination.EditProfile()) },
                        onEditProfile = { profileId ->
                            backStack.add(DsvpnDestination.EditProfile(profileId))
                        }
                    )
                }
                entry<DsvpnDestination.Settings>(metadata = NoTransitionMetadata) {
                    SettingsRoute()
                }
                entry<DsvpnDestination.EditProfile> { key ->
                    EditProfileRoute(
                        profileId = key.profileId,
                        onSaved = { backStack.removeLastOrNull() },
                        onClose = { backStack.removeLastOrNull() }
                    )
                }
            }
        )
    }
}
