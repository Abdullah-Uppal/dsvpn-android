package com.dsvpn.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.dsvpn.app.navigation.DsvpnDestination
import com.dsvpn.app.ui.components.BadgeTransition
import com.dsvpn.app.ui.components.DsvpnDefaults
import com.dsvpn.app.ui.components.LocalBadgeTransition
import com.dsvpn.app.ui.editprofile.EditProfileRoute
import com.dsvpn.app.ui.editprofile.VpnAppsRoute
import com.dsvpn.app.ui.home.HomeRoute
import com.dsvpn.app.ui.profiles.ProfilesRoute
import com.dsvpn.app.ui.settings.SettingsRoute

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DsvpnApp() {
    val backStack = rememberNavBackStack(DsvpnDestination.Home)
    var needsReconnect by rememberSaveable { mutableStateOf(false) }
    val viewModelStores = rememberViewModelStoreProvider()
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val push = slideInHorizontally(slideSpec) { it / 2 } + fadeIn(fadeSpec) togetherWith
        slideOutHorizontally(slideSpec) { -it / 4 } + fadeOut(fadeSpec)
    val pop = slideInHorizontally(slideSpec) { -it / 4 } + fadeIn(fadeSpec) togetherWith
        slideOutHorizontally(slideSpec) { it / 2 } + fadeOut(fadeSpec)
    // Going back before a push settles reuses the push's spec, so take the direction from the screens.
    val slide: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = {
        if (targetState.previousEntries.size < initialState.previousEntries.size) pop else push
    }

    Scaffold(
        containerColor = DsvpnDefaults.pageColor,
        contentWindowInsets = WindowInsets()
    ) { innerPadding ->
        SharedTransitionLayout {
            NavDisplay(
                backStack = backStack,
                sharedTransitionScope = this@SharedTransitionLayout,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(viewModelStores)
                ),
                transitionSpec = slide,
                popTransitionSpec = slide,
                predictivePopTransitionSpec = { slide() },
                entryProvider = entryProvider {
                    entry<DsvpnDestination.Home> {
                        WithBadgeTransition {
                            HomeRoute(
                                onOpenProfiles = { backStack.open(DsvpnDestination.Home, DsvpnDestination.Profiles) },
                                onOpenSettings = { backStack.open(DsvpnDestination.Home, DsvpnDestination.Settings) }
                            )
                        }
                    }
                    entry<DsvpnDestination.Profiles> {
                        WithBadgeTransition {
                            ProfilesRoute(
                                needsReconnect = needsReconnect,
                                onReconnectOffered = { needsReconnect = false },
                                onBack = { backStack.close(DsvpnDestination.Profiles) },
                                onAddProfile = { backStack.open(DsvpnDestination.Profiles, DsvpnDestination.EditProfile()) },
                                onEditProfile = { profileId ->
                                    backStack.open(DsvpnDestination.Profiles, DsvpnDestination.EditProfile(profileId))
                                }
                            )
                        }
                    }
                    entry<DsvpnDestination.Settings> {
                        WithBadgeTransition {
                            SettingsRoute(
                                onBack = { backStack.close(DsvpnDestination.Settings) }
                            )
                        }
                    }
                    entry<DsvpnDestination.EditProfile>(clazzContentKey = { it.toString() }) { key ->
                        WithBadgeTransition {
                            EditProfileRoute(
                                profileId = key.profileId,
                                onOpenVpnApps = { backStack.open(key, DsvpnDestination.VpnApps(key)) },
                                isCurrentScreen = backStack.lastOrNull() == key,
                                onSaved = {
                                    needsReconnect = it
                                    backStack.close(key)
                                },
                                onClose = { backStack.close(key) }
                            )
                        }
                    }
                    entry<DsvpnDestination.VpnApps> { key ->
                        // The editor's own store, found by its content key.
                        val editorStore = rememberViewModelStoreOwner(key.editor.toString(), viewModelStores)
                        WithBadgeTransition {
                            VpnAppsRoute(
                                profileId = key.editor.profileId,
                                onBack = { backStack.close(key) },
                                editor = hiltViewModel(editorStore)
                            )
                        }
                    }
                }
            )
        }
    }
}

// Screens stay tappable while they animate out, so only the top one may navigate.
private fun NavBackStack<NavKey>.open(from: NavKey, to: NavKey) {
    if (lastOrNull() == from) add(to)
}

private fun NavBackStack<NavKey>.close(screen: NavKey) {
    if (size > 1 && lastOrNull() == screen) removeAt(lastIndex)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.WithBadgeTransition(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalBadgeTransition provides BadgeTransition(this, LocalNavAnimatedContentScope.current),
        content = content
    )
}
