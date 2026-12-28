package com.dsvpn.app.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsvpn.app.R
import com.dsvpn.app.ui.components.DsvpnBrandTopBar

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        uiState = uiState,
        onAutoReconnectChange = viewModel::onAutoReconnectChange,
        onKillSwitchChange = viewModel::onKillSwitchChange,
        onThemeChange = viewModel::onThemeChange,
        modifier = modifier
    )
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onAutoReconnectChange: (Boolean) -> Unit,
    onKillSwitchChange: (Boolean) -> Unit,
    onThemeChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = { DsvpnBrandTopBar() }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )

            SettingsGroup(title = "Connection") {
                SettingsSwitchItem(
                    index = 0,
                    count = 3,
                    icon = R.drawable.ic_autorenew_outlined,
                    iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = "Auto-reconnect",
                    subtitle = "Automatically reconnect if connection drops",
                    checked = uiState.autoReconnectEnabled,
                    onCheckedChange = onAutoReconnectChange
                )
                SettingsActionItem(
                    index = 1,
                    count = 3,
                    icon = R.drawable.ic_dns_outlined,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "DNS Settings",
                    subtitle = uiState.dnsServer
                )
                SettingsSwitchItem(
                    index = 2,
                    count = 3,
                    icon = R.drawable.ic_block_outlined,
                    iconContainerColor = MaterialTheme.colorScheme.errorContainer,
                    iconContentColor = MaterialTheme.colorScheme.onErrorContainer,
                    title = "Kill Switch",
                    subtitle = "Block internet if VPN reconnects",
                    checked = uiState.killSwitchEnabled,
                    onCheckedChange = onKillSwitchChange
                )
            }

            SettingsGroup(title = "Appearance") {
                SettingsThemeItem(
                    icon = R.drawable.ic_dark_mode_outlined,
                    iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    theme = uiState.theme,
                    onThemeChange = onThemeChange
                )
            }

            SettingsGroup(title = "About") {
                SettingsInfoItem(
                    index = 0,
                    count = 1,
                    icon = R.drawable.ic_info_outlined,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "App Version",
                    subtitle = uiState.appVersion
                )
            }
            SettingsGroup(title = "About") {
                SettingsInfoItem(
                    index = 0,
                    count = 1,
                    icon = R.drawable.ic_info_outlined,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "App Version",
                    subtitle = uiState.appVersion
                )
            }
            SettingsGroup(title = "About") {
                SettingsInfoItem(
                    index = 0,
                    count = 1,
                    icon = R.drawable.ic_info_outlined,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "App Version",
                    subtitle = uiState.appVersion
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsIcon(
    @DrawableRes icon: Int,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(containerColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsActionItem(
    index: Int,
    count: Int,
    @DrawableRes icon: Int,
    iconContainerColor: Color,
    iconContentColor: Color,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit = {}
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = { SettingsIcon(icon, iconContainerColor, iconContentColor) },
        trailingContent = {
            Icon(
                painterResource(R.drawable.ic_chevron_right_outlined),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        supportingContent = subtitle?.let { { Text(it) } }
    ) {
        Text(title)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsThemeItem(
    @DrawableRes icon: Int,
    iconContainerColor: Color,
    iconContentColor: Color,
    theme: String,
    onThemeChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "chevronRotation")

    Column(modifier = Modifier.animateContentSize()) {
        SegmentedListItem(
            onClick = { expanded = !expanded },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = if (expanded) 2 else 1),
            colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            leadingContent = { SettingsIcon(icon, iconContainerColor, iconContentColor) },
            trailingContent = {
                Icon(
                    painterResource(R.drawable.ic_expand_more_outlined),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                )
            },
            supportingContent = { Text(theme) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Theme")
        }

        if (expanded) {
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                ) {
                    ThemeOptions.all.forEachIndexed { index, option ->
                        val selected = theme == option
                        ToggleButton(
                            checked = selected,
                            onCheckedChange = { onThemeChange(option) },
                            shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                ThemeOptions.all.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            colors = ToggleButtonDefaults.toggleButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .semantics { role = Role.RadioButton }
                        ) {
                            Text(option, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchItem(
    index: Int,
    count: Int,
    @DrawableRes icon: Int,
    iconContainerColor: Color,
    iconContentColor: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SegmentedListItem(
        onClick = { onCheckedChange(!checked) },
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = { SettingsIcon(icon, iconContainerColor, iconContentColor) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
        supportingContent = { Text(subtitle) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title)
    }
}

@Composable
private fun SettingsInfoItem(
    index: Int,
    count: Int,
    @DrawableRes icon: Int,
    iconContainerColor: Color,
    iconContentColor: Color,
    title: String,
    subtitle: String
) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = { SettingsIcon(icon, iconContainerColor, iconContentColor) },
        supportingContent = { Text(subtitle) }
    ) {
        Text(title)
    }
}
