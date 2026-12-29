package com.dsvpn.app.ui.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsvpn.app.R
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.ui.components.DeleteProfilesDialog
import com.dsvpn.app.ui.components.DsvpnDefaults
import com.dsvpn.app.ui.components.DsvpnPageTopBar
import com.dsvpn.app.ui.components.ProfileBadge
import com.dsvpn.app.ui.components.ShapedIcon
import com.dsvpn.app.ui.components.topBarBlur
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ProfilesRoute(
    needsReconnect: Boolean,
    onReconnectOffered: () -> Unit,
    onBack: () -> Unit,
    onAddProfile: () -> Unit,
    onEditProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfilesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(needsReconnect) {
        if (!needsReconnect) return@LaunchedEffect
        onReconnectOffered()
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Reconnect to use your changes",
                actionLabel = "Reconnect",
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.reconnect()
        }
    }
    ProfilesScreen(
        uiState = uiState,
        onToggleSelected = { profile -> viewModel.toggleProfileSelected(profile.id) },
        onEditProfile = { profile -> onEditProfile(profile.id) },
        onActivateProfile = { profile ->
            viewModel.selectProfile(profile.id)
            snackbarHostState.currentSnackbarData?.dismiss()
            val isInUse = profile.id == uiState.activeProfileId || profile.id == uiState.tunnelProfileId
            if (uiState.isEngaged && !isInUse) {
                scope.launch {
                    snackbarHostState.showSnackbar("Disconnect and reconnect to use ${profile.name}")
                }
            }
        },
        onProfileLongClick = { profile ->
            if (!uiState.isSelectionMode) {
                viewModel.toggleSelectionMode(true)
                viewModel.toggleProfileSelected(profile.id)
            }
        },
        onDeleteSelected = {
            viewModel.deleteSelectedProfiles()
        },
        onAddProfile = onAddProfile,
        onBack = {
            if (uiState.isSelectionMode) {
                viewModel.clearSelection()
            } else {
                onBack()
            }
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfilesScreen(
    uiState: ProfilesUiState,
    onToggleSelected: (VpnProfile) -> Unit,
    onEditProfile: (VpnProfile) -> Unit,
    onActivateProfile: (VpnProfile) -> Unit,
    onProfileLongClick: (VpnProfile) -> Unit,
    onDeleteSelected: () -> Unit,
    onAddProfile: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    // Without the explicit scroll, the list follows the old hero and hides the new one.
    var shownActiveId by rememberSaveable { mutableStateOf(uiState.activeProfileId) }
    SideEffect {
        if (shownActiveId != uiState.activeProfileId) {
            shownActiveId = uiState.activeProfileId
            expandedId = null
            listState.requestScrollToItem(0)
        }
    }

    BackHandler(enabled = uiState.isSelectionMode, onBack = onBack)

    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (confirmDelete) {
        DeleteProfilesDialog(
            names = uiState.profiles.filter { it.id in uiState.selectedProfileIds }.map { it.name },
            willDisconnect = uiState.isEngaged && uiState.tunnelProfileId in uiState.selectedProfileIds,
            onConfirm = {
                confirmDelete = false
                onDeleteSelected()
            },
            onDismiss = { confirmDelete = false }
        )
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = DsvpnDefaults.pageColor,
        topBar = {
            DsvpnPageTopBar(
                title = "Profiles",
                subtitle = "${uiState.profiles.size} saved",
                onBack = onBack,
                scrollBehavior = scrollBehavior
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            MediumExtendedFloatingActionButton(
                text = { Text("Add profile") },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_add_outlined),
                        // The FAB hides its text from semantics, so the icon must carry the label.
                        contentDescription = "Add profile"
                    )
                },
                onClick = onAddProfile,
                expanded = fabExpanded,
                modifier = Modifier.animateFloatingActionButton(
                    visible = !uiState.isSelectionMode && uiState.profiles.none { it.id == expandedId },
                    alignment = Alignment.BottomEnd
                )
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (uiState.profiles.isEmpty()) {
                EmptyProfiles(Modifier.align(Alignment.Center).padding(padding))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .topBarBlur(padding.calculateTopPadding(), listState),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = padding.calculateBottomPadding() + 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val ordered = uiState.profiles.sortedByDescending { it.id == uiState.activeProfileId }
                    items(ordered, key = { it.id }) { profile ->
                        ProfileCard(
                            profile = profile,
                            isActive = profile.id == uiState.activeProfileId,
                            isConnected = uiState.isConnected && profile.id == uiState.tunnelProfileId,
                            isExpanded = profile.id == expandedId,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = profile.id in uiState.selectedProfileIds,
                            onClick = {
                                when {
                                    uiState.isSelectionMode -> onToggleSelected(profile)
                                    profile.id == uiState.activeProfileId -> onEditProfile(profile)
                                    else -> expandedId = profile.id.takeIf { it != expandedId }
                                }
                            },
                            onLongClick = {
                                expandedId = null
                                onProfileLongClick(profile)
                            },
                            onUse = { onActivateProfile(profile) },
                            onEdit = { onEditProfile(profile) },
                            modifier = Modifier
                                .zIndex(if (profile.id == uiState.activeProfileId) 1f else 0f)
                                .animateItem(placementSpec = heroSpring())
                        )
                    }
                }
            }

            SelectionToolbar(
                visible = uiState.isSelectionMode,
                selectedCount = uiState.selectedProfileIds.size,
                onClear = onBack,
                onDelete = { confirmDelete = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = padding.calculateBottomPadding() + FloatingToolbarDefaults.ScreenOffset)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SelectionToolbar(
    visible: Boolean,
    selectedCount: Int,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(),
        exit = slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeOut(),
        modifier = modifier
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
        ) {
            IconButton(onClick = onClear, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(R.drawable.ic_close_outlined), contentDescription = "Clear selection")
            }
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.labelLargeEmphasized,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(horizontal = 12.dp)
            )
            IconButton(onClick = onDelete, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete selected")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyProfiles(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShapedIcon(
            icon = R.drawable.ic_dns_outlined,
            shape = MaterialShapes.Cookie7Sided.toShape(),
            size = 112.dp
        )
        Text("No profiles yet", style = MaterialTheme.typography.headlineSmallEmphasized)
        Text(
            text = "Add your dsvpn server to start connecting.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ProfileCard(
    profile: VpnProfile,
    isActive: Boolean,
    isConnected: Boolean,
    isExpanded: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onUse: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isHero = isActive && !isSelectionMode
    val showActions = isExpanded && !isActive && !isSelectionMode
    val containerColor by animateColorAsState(
        targetValue = when {
            isSelected -> colors.secondaryContainer
            isHero -> colors.primaryContainer
            else -> DsvpnDefaults.itemColor
        },
        animationSpec = heroSpring(),
        label = "cardColor"
    )
    val corner by animateDpAsState(
        targetValue = if (isHero) 40.dp else if (showActions || isSelected) 32.dp else 24.dp,
        animationSpec = heroSpring(),
        label = "cardCorner"
    )
    val padding by animateDpAsState(
        targetValue = if (isHero) 24.dp else 16.dp,
        animationSpec = heroSpring(),
        label = "cardPadding"
    )
    val badgeSize by animateDpAsState(
        targetValue = if (isHero) 96.dp else 52.dp,
        animationSpec = heroSpring(),
        label = "badgeSize"
    )
    val shape = RoundedCornerShape(corner)
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(showActions) {
        if (showActions) {
            delay(250)
            bringIntoView.bringIntoView()
        }
    }

    Surface(
        color = containerColor,
        contentColor = contentColorFor(if (isHero) colors.primaryContainer else colors.surface),
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onClickLabel = when {
                    isSelectionMode -> "Toggle selection"
                    isActive -> "Edit"
                    else -> "Show options"
                },
                onLongClick = onLongClick,
                onLongClickLabel = "Select"
            )
            .semantics { selected = if (isSelectionMode) isSelected else isActive }
    ) {
        Column(modifier = Modifier.padding(padding)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                ProfileBadge(
                    profileId = profile.id,
                    name = profile.name,
                    size = badgeSize,
                    checked = isSelected
                )
                Box(modifier = Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
                    CardPart(visible = !isHero) {
                        Column {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = profile.endpoint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
                if (isConnected) StatusPill("Connected") else CardPart(visible = isHero) { StatusPill("In use") }
            }
            CardPart(visible = isHero) {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(text = profile.endpoint, style = MaterialTheme.typography.bodyLarge)
                    Button(
                        onClick = onEdit,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.padding(top = 16.dp)
                    ) {
                        Text("Edit profile")
                    }
                }
            }
            CardPart(visible = showActions) {
                Row(
                    modifier = Modifier.padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onUse,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Use this server")
                    }
                    FilledTonalButton(onClick = onEdit, shapes = ButtonDefaults.shapes()) {
                        Text("Edit")
                    }
                }
            }
        }
    }
}

@Composable
private fun CardPart(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(heroSpring(), expandFrom = Alignment.Top) +
            fadeIn(tween(durationMillis = 200, delayMillis = 100)),
        exit = shrinkVertically(heroSpring(), shrinkTowards = Alignment.Top) +
            fadeOut(tween(durationMillis = 80))
    ) {
        content()
    }
}

private fun <T> heroSpring() = spring<T>(dampingRatio = 0.9f, stiffness = 200f)

@Composable
private fun StatusPill(text: String) {
    Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLargeEmphasized,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}
