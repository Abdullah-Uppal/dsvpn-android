package com.dsvpn.app.ui.editprofile

import android.content.pm.PackageManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.dsvpn.app.data.InstalledApp
import com.dsvpn.app.ui.components.DsvpnDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VpnAppsSheet(
    selected: Set<String>,
    apps: List<InstalledApp>?,
    onAppSelectedChange: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    // The keyboard takes half the screen, so searching uses all the room below the status bar.
    val height by animateFloatAsState(
        targetValue = if (searching) 0.93f else 0.85f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "sheetHeight"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DsvpnDefaults.pageColor,
        dragHandle = { DragHandle() },
        contentWindowInsets = { WindowInsets() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight(height.coerceAtMost(1f))
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Choose apps",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                Button(
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) onDismiss()
                        }
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text("Done")
                }
            }
            if (apps != null) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search apps") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { searching = it.isFocused }
                )
                AppGroups(
                    apps = apps,
                    selected = selected,
                    query = query.trim(),
                    onAppSelectedChange = onAppSelectedChange
                )
            }
        }
    }
}

/** Material's own handle has 22.dp of space on both sides, which looks loose above a title. */
@Composable
private fun DragHandle() {
    Box(
        Modifier
            .padding(top = 12.dp, bottom = 8.dp)
            .size(width = 32.dp, height = 4.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
            .semantics { contentDescription = "Drag handle" }
    )
}

private sealed interface AppRow {
    val key: String

    data class Header(val title: String) : AppRow {
        override val key get() = "header:${title.substringBefore(" (")}"
    }

    data class Message(val text: String) : AppRow {
        override val key get() = "message:$text"
    }

    data class App(val app: InstalledApp, val selected: Boolean, val index: Int, val count: Int) : AppRow {
        override val key get() = app.packageName
    }
}

private fun appRows(
    apps: List<InstalledApp>,
    selected: Set<String>,
    query: String
): List<AppRow> = buildList {
    val (picked, others) = apps.partition { it.packageName in selected }
    fun addGroup(group: List<InstalledApp>, isSelected: Boolean) =
        group.forEachIndexed { index, app -> add(AppRow.App(app, isSelected, index, group.size)) }

    fun matching(group: List<InstalledApp>) = group.filter { it.label.contains(query, ignoreCase = true) }
    val shownPicked = matching(picked)
    val shownOthers = matching(others)

    if (shownPicked.isNotEmpty()) {
        add(AppRow.Header("Using the VPN (${picked.size})"))
        addGroup(shownPicked, isSelected = true)
    }
    if (shownOthers.isNotEmpty()) {
        add(AppRow.Header("Not using the VPN"))
        if (picked.isNotEmpty() && query.isEmpty()) {
            add(
                AppRow.Message(
                    "If Block connections without VPN is on in Android's settings, these have no internet."
                )
            )
        }
        addGroup(shownOthers, isSelected = false)
    }
    if (shownPicked.isEmpty() && shownOthers.isEmpty()) add(AppRow.Message("No apps found"))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppGroups(
    apps: List<InstalledApp>,
    selected: Set<String>,
    query: String,
    onAppSelectedChange: (String, Boolean) -> Unit
) {
    val listState = rememberLazyListState()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val rows = remember(apps, selected, query) { appRows(apps, selected, query) }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .clip(MaterialTheme.shapes.large),
        contentPadding = PaddingValues(bottom = navigationBar + 16.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        // One block for every row, so an app keeps its loaded icon when it changes group.
        items(rows, key = { it.key }, contentType = { it::class }) { row ->
            when (row) {
                is AppRow.Header -> Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .animateItem()
                        .padding(start = 16.dp, top = 12.dp, bottom = 6.dp)
                        .semantics { heading() }
                )

                is AppRow.Message -> Note(
                    text = row.text,
                    modifier = Modifier
                        .animateItem()
                        .padding(bottom = 8.dp)
                )

                is AppRow.App -> SegmentedListItem(
                    checked = row.selected,
                    onCheckedChange = {
                        // Otherwise the list would follow the tapped app to its new group.
                        if (listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key == row.key) {
                            listState.requestScrollToItem(
                                listState.firstVisibleItemIndex,
                                listState.firstVisibleItemScrollOffset
                            )
                        }
                        onAppSelectedChange(row.app.packageName, it)
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = row.index, count = row.count),
                    colors = DsvpnDefaults.itemColors(),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = { AppIcon(row.app.packageName, size = 44.dp) },
                    trailingContent = { Checkbox(checked = row.selected, onCheckedChange = null) },
                    modifier = Modifier.animateItem()
                ) {
                    Text(row.app.label)
                }
            }
        }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp)
    )
}

/** Overlapping icons of the first few [apps], read out as [description]. */
@Composable
fun AppIconStack(apps: List<InstalledApp>, description: String, modifier: Modifier = Modifier) {
    val ring = DsvpnDefaults.itemColor
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy((-8).dp)
    ) {
        for (app in apps.take(MAX_STACKED_ICONS)) {
            Box(Modifier.background(ring, CircleShape).padding(3.dp)) {
                AppIcon(app.packageName, size = 40.dp, modifier = Modifier.clip(CircleShape))
            }
        }
        if (apps.size > MAX_STACKED_ICONS) {
            Box(
                modifier = Modifier
                    .background(ring, CircleShape)
                    .padding(3.dp)
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+${apps.size - MAX_STACKED_ICONS}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1
                )
            }
        }
    }
}

private const val MAX_STACKED_ICONS = 5

@Composable
private fun AppIcon(packageName: String, size: Dp, modifier: Modifier = Modifier) {
    val packageManager = LocalContext.current.packageManager
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, packageName, sizePx) {
        value = withContext(Dispatchers.IO) {
            try {
                packageManager.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null // Uninstalled while the list was open.
            }
        }
    }
    Box(modifier.size(size)) {
        icon?.let { Image(bitmap = it, contentDescription = null) }
    }
}
