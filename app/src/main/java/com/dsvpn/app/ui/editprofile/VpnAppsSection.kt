package com.dsvpn.app.ui.editprofile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dsvpn.app.ui.components.DsvpnDefaults
import com.dsvpn.app.ui.components.DsvpnSection

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VpnAppsSection(
    uiState: EditProfileUiState,
    onOnlySelectedChange: (Boolean) -> Unit,
    onChooseApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onlySelected = uiState.vpnApps.onlySelected
    DsvpnSection(title = "Apps using the VPN", modifier = modifier) {
        Surface(
            shape = ListItemDefaults.segmentedShapes(index = 0, count = if (onlySelected) 2 else 1).shape,
            color = DsvpnDefaults.itemColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppsChoice(onlySelected = onlySelected, onChange = onOnlySelectedChange)
                Text(
                    text = if (onlySelected) {
                        "Other apps connect directly, without the VPN."
                    } else {
                        "Every app uses the VPN, including ones you install later."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AnimatedVisibility(visible = onlySelected) {
            val apps = uiState.selectedApps.orEmpty()
            SegmentedListItem(
                onClick = onChooseApps,
                shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
                colors = DsvpnDefaults.itemColors(),
                verticalAlignment = Alignment.CenterVertically,
                trailingContent = {
                    Text(
                        text = if (apps.isEmpty()) "Choose" else "Change",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            ) {
                when {
                    apps.isNotEmpty() -> AppIconStack(apps = apps, description = uiState.vpnAppsSummary)
                    uiState.vpnAppsError != null ->
                        Text(uiState.vpnAppsError, color = MaterialTheme.colorScheme.error)
                    else -> Text(uiState.vpnAppsSummary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppsChoice(onlySelected: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        for (option in listOf(false, true)) {
            ToggleButton(
                checked = option == onlySelected,
                onCheckedChange = { onChange(option) },
                shapes = if (option) {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton }
            ) {
                Text(if (option) "Only selected" else "All apps")
            }
        }
    }
}
