package com.dsvpn.app.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.dsvpn.app.navigation.DsvpnDestination
import com.dsvpn.app.navigation.TOP_LEVEL_DESTINATIONS

@Composable
fun DsvpnBottomBar(
    currentDestination: DsvpnDestination?,
    onNavigate: (DsvpnDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(modifier = modifier) {
        TOP_LEVEL_DESTINATIONS.forEach { topLevel ->
            val selected = currentDestination == topLevel.destination
            NavigationBarItem(
                selected = selected,
                onClick = { onNavigate(topLevel.destination) },
                icon = {
                    Icon(
                        painter = painterResource(if (selected) topLevel.selectedIcon else topLevel.unselectedIcon),
                        contentDescription = topLevel.label
                    )
                },
                label = { Text(topLevel.label) },
                colors = NavigationBarItemDefaults.colors()
            )
        }
    }
}
