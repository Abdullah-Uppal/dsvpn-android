package com.dsvpn.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsvpn.app.R
import com.dsvpn.app.ui.components.DsvpnDefaults
import com.dsvpn.app.ui.components.DsvpnPageTopBar
import com.dsvpn.app.ui.components.DsvpnSection
import com.dsvpn.app.ui.components.ShapedIcon
import com.dsvpn.app.ui.theme.md_theme_dark_primary
import com.dsvpn.app.ui.theme.md_theme_dark_surfaceBright
import com.dsvpn.app.ui.theme.md_theme_dark_surfaceContainer
import com.dsvpn.app.ui.theme.md_theme_light_primaryContainer
import com.dsvpn.app.ui.theme.md_theme_light_surfaceContainer
import com.dsvpn.app.ui.theme.md_theme_light_surfaceContainerLowest

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScreen(
        uiState = uiState,
        onAutoReconnectChange = viewModel::onAutoReconnectChange,
        onOpenVpnSettings = { openVpnSettings(context) },
        onThemeChange = viewModel::onThemeChange,
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onAutoReconnectChange: (Boolean) -> Unit,
    onOpenVpnSettings: () -> Unit,
    onThemeChange: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = DsvpnDefaults.pageColor,
        topBar = {
            DsvpnPageTopBar(title = "Settings", onBack = onBack, scrollBehavior = scrollBehavior)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            DsvpnSection(title = "Connection") {
                SettingsSwitchItem(
                    index = 0,
                    count = 3,
                    icon = { ShapedIcon(R.drawable.ic_autorenew_outlined) },
                    title = "Auto-reconnect",
                    subtitle = "Automatically reconnect if connection drops",
                    checked = uiState.autoReconnectEnabled,
                    onCheckedChange = onAutoReconnectChange
                )
                SegmentedListItem(
                    onClick = {},
                    shapes = ListItemDefaults.segmentedShapes(index = 1, count = 3),
                    colors = DsvpnDefaults.itemColors(),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = {
                        ShapedIcon(
                            icon = R.drawable.ic_dns_outlined,
                            shape = MaterialShapes.Clover4Leaf.toShape(),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    },
                    supportingContent = { Text(uiState.dnsServer) },
                    trailingContent = {
                        Icon(painterResource(R.drawable.ic_chevron_right_outlined), contentDescription = null)
                    }
                ) {
                    Text("DNS Settings")
                }
                SegmentedListItem(
                    onClick = onOpenVpnSettings,
                    shapes = ListItemDefaults.segmentedShapes(index = 2, count = 3),
                    colors = DsvpnDefaults.itemColors(),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = {
                        ShapedIcon(
                            icon = R.drawable.ic_block_outlined,
                            shape = MaterialShapes.Cookie6Sided.toShape(),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    },
                    supportingContent = {
                        Text(
                            "In Android's VPN settings, turn on Always-on VPN and " +
                                "Block connections without VPN for dsvpn"
                        )
                    },
                    trailingContent = {
                        Icon(
                            painter = painterResource(R.drawable.ic_open_in_new_outlined),
                            contentDescription = "Opens Android settings"
                        )
                    }
                ) {
                    Text("Kill switch")
                }
            }

            DsvpnSection(title = "Appearance") {
                ThemePicker(theme = uiState.theme, onThemeChange = onThemeChange)
            }

            DsvpnSection(title = "About") {
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                    colors = DsvpnDefaults.itemColors(),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = {
                        ShapedIcon(
                            icon = R.drawable.ic_info_outlined,
                            shape = MaterialShapes.Pentagon.toShape(),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    },
                    supportingContent = { Text(uiState.appVersion) }
                ) {
                    Text("App Version")
                }
            }
        }
    }
}

@Composable
private fun ThemePicker(theme: String, onThemeChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ThemeOptions.all.forEach { option ->
            ThemeTile(
                option = option,
                selected = theme == option,
                onClick = { onThemeChange(option) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ThemeTile(option: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val corner by animateDpAsState(
        targetValue = if (selected) 40.dp else 20.dp,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "themeCorner"
    )
    val shape = RoundedCornerShape(corner)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.primary else DsvpnDefaults.itemColor)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(corner - 8.dp))
        ) {
            if (option != ThemeOptions.DARK) ThemePreview(dark = false, modifier = Modifier.weight(1f))
            if (option != ThemeOptions.LIGHT) ThemePreview(dark = true, modifier = Modifier.weight(1f))
        }
        Text(
            text = if (option == ThemeOptions.SYSTEM_DEFAULT) "System" else option,
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = if (selected) colors.onPrimary else colors.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThemePreview(dark: Boolean, modifier: Modifier = Modifier) {
    val page = if (dark) md_theme_dark_surfaceContainer else md_theme_light_surfaceContainer
    val accent = if (dark) md_theme_dark_primary else md_theme_light_primaryContainer
    val card = if (dark) md_theme_dark_surfaceBright else md_theme_light_surfaceContainerLowest
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(page)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Box(
            Modifier
                .size(32.dp)
                .background(accent, MaterialShapes.Cookie9Sided.toShape())
        )
        repeat(2) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(card, CircleShape)
            )
        }
    }
}

private fun openVpnSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Open Android Settings and search for VPN", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun SettingsSwitchItem(
    index: Int,
    count: Int,
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SegmentedListItem(
        onClick = { onCheckedChange(!checked) },
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = DsvpnDefaults.itemColors(),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = icon,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                thumbContent = if (checked) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                } else {
                    null
                }
            )
        },
        supportingContent = { Text(subtitle) }
    ) {
        Text(title)
    }
}
