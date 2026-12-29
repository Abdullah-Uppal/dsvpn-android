package com.dsvpn.app.ui.editprofile

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsvpn.app.data.InstalledApp
import com.dsvpn.app.data.model.VpnApps
import com.dsvpn.app.ui.components.DsvpnDefaults
import com.dsvpn.app.ui.components.DsvpnPageTopBar
import com.dsvpn.app.ui.components.topBarBlur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun VpnAppsRoute(
    profileId: String?,
    onBack: () -> Unit,
    editor: EditProfileViewModel,
    modifier: Modifier = Modifier
) {
    // After process death this screen can be restored before the edit screen.
    LaunchedEffect(profileId) { editor.initialize(profileId) }
    val uiState by editor.uiState.collectAsStateWithLifecycle()
    VpnAppsScreen(
        vpnApps = uiState.vpnApps,
        apps = uiState.installedApps,
        error = uiState.vpnAppsError,
        onOnlySelectedChange = editor::onOnlySelectedAppsChange,
        onAppSelectedChange = editor::onAppSelectedChange,
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VpnAppsScreen(
    vpnApps: VpnApps,
    apps: List<InstalledApp>?,
    error: String?,
    onOnlySelectedChange: (Boolean) -> Unit,
    onAppSelectedChange: (String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    // Selected apps come first, but only as of opening: rows must not jump when tapped.
    val ordered = remember(apps) { apps.orEmpty().sortedByDescending { it.packageName in vpnApps.selected } }
    val shownApps = ordered.filter { it.label.contains(query.trim(), ignoreCase = true) }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = DsvpnDefaults.pageColor,
        topBar = {
            DsvpnPageTopBar(title = "Apps using the VPN", onBack = onBack, scrollBehavior = scrollBehavior)
        }
    ) { padding ->
        if (apps == null) return@Scaffold
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .topBarBlur(padding.calculateTopPadding(), listState)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 12.dp,
                bottom = padding.calculateBottomPadding() + 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            item(key = "choice") {
                AppsChoice(onlySelected = vpnApps.onlySelected, onChange = onOnlySelectedChange)
            }
            if (vpnApps.onlySelected) {
                item(key = "note") {
                    Text(
                        text = error ?: ("If Block connections without VPN is on in Android's settings, " +
                            "the other apps have no internet."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (error != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                item(key = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search apps") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )
                }
                itemsIndexed(shownApps, key = { _, app -> app.packageName }) { index, app ->
                    val selected = app.packageName in vpnApps.selected
                    SegmentedListItem(
                        checked = selected,
                        onCheckedChange = { onAppSelectedChange(app.packageName, it) },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = shownApps.size),
                        colors = DsvpnDefaults.itemColors(),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = { AppIcon(app.packageName) },
                        trailingContent = { Checkbox(checked = selected, onCheckedChange = null) }
                    ) {
                        Text(app.label)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppsChoice(onlySelected: Boolean, onChange: (Boolean) -> Unit) {
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        for (option in listOf(false, true)) {
            SegmentedListItem(
                selected = option == onlySelected,
                onClick = { onChange(option) },
                shapes = ListItemDefaults.segmentedShapes(index = if (option) 1 else 0, count = 2),
                colors = DsvpnDefaults.itemColors(),
                verticalAlignment = Alignment.CenterVertically,
                leadingContent = { RadioButton(selected = option == onlySelected, onClick = null) },
                supportingContent = {
                    Text(
                        if (option) {
                            "Other apps connect directly, without the VPN"
                        } else {
                            "Everything on this phone uses the VPN"
                        }
                    )
                }
            ) {
                Text(if (option) "Only selected apps" else "All apps")
            }
        }
    }
}

@Composable
private fun AppIcon(packageName: String) {
    val packageManager = LocalContext.current.packageManager
    val sizePx = with(LocalDensity.current) { 44.dp.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            try {
                packageManager.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null // Uninstalled while the list was open.
            }
        }
    }
    Box(Modifier.size(44.dp)) {
        icon?.let { Image(bitmap = it, contentDescription = null) }
    }
}
