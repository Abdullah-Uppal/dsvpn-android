package com.dsvpn.app.ui.home

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsvpn.app.R
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.data.model.VpnProfile
import com.dsvpn.app.ui.components.DsvpnBrandTopBar
import com.dsvpn.app.ui.components.DsvpnDefaults
import com.dsvpn.app.ui.components.ProfileBadge
import com.dsvpn.app.ui.components.ShapedIcon
import com.dsvpn.app.ui.components.toPath
import com.dsvpn.app.vpn.LocalNetwork

@Composable
fun HomeRoute(
    onOpenProfiles: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var consentDenied by rememberSaveable { mutableStateOf(false) }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            consentDenied = false
            viewModel.onConsentGranted()
        } else {
            consentDenied = true
        }
    }

    val connect = {
        val consent = viewModel.consentIntent()
        if (consent != null) consentLauncher.launch(consent) else viewModel.toggleConnection()
    }

    // Connects even if denied: the service then reports what is blocking it.
    val localNetworkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { connect() }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    HomeScreen(
        uiState = uiState,
        consentDenied = consentDenied,
        onConnectClick = {
            val askFirst = !uiState.connectionState.isEngaged &&
                uiState.usesLocalNetwork && LocalNetwork.isBlocked(context)
            if (askFirst) {
                localNetworkLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                connect()
            }
        },
        onOpenProfiles = onOpenProfiles,
        onOpenSettings = onOpenSettings,
        modifier = modifier
    )
}

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    consentDenied: Boolean,
    onConnectClick: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = uiState.connectionState is ConnectionState.Connected
    val contentColor by animateColorAsState(
        targetValue = if (isConnected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "homeContent"
    )
    var screen by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var waveCenter by remember { mutableStateOf(Offset.Unspecified) }

    Scaffold(
        modifier = modifier
            .onPlaced { screen = it }
            .background(DsvpnDefaults.pageColor)
            .protectionWave(visible = isConnected, center = { waveCenter }),
        containerColor = Color.Transparent,
        contentColor = contentColor,
        topBar = {
            DsvpnBrandTopBar(
                actions = {
                    FilledTonalIconButton(onClick = onOpenProfiles, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_dns_outlined), contentDescription = "Profiles")
                    }
                    FilledTonalIconButton(onClick = onOpenSettings, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_settings_outlined), contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ConnectButton(
                    connectionState = uiState.connectionState,
                    enabled = uiState.canConnect || uiState.connectionState.isEngaged,
                    onClick = onConnectClick,
                    modifier = Modifier.onGloballyPositioned { button ->
                        screen?.takeIf { it.isAttached }?.let {
                            waveCenter = it.localBoundingBoxOf(button, clipBounds = false).center
                        }
                    }
                )
                ConnectionStatus(uiState.connectionState)
            }

            val loaded by animateFloatAsState(
                targetValue = if (uiState.isLoading) 0f else 1f,
                animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
                label = "homeLoaded"
            )
            Column {
                HomeNotice(uiState = uiState, consentDenied = consentDenied)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.graphicsLayer {
                        alpha = loaded
                        translationY = (1f - loaded) * 24.dp.toPx()
                    }
                ) {
                    ServerCard(profile = uiState.activeProfile, onClick = onOpenProfiles)
                    Row(
                        modifier = Modifier.height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val colors = MaterialTheme.colorScheme
                        InfoTile(
                            icon = R.drawable.ic_key_outlined,
                            label = "Key",
                            value = if (uiState.hasKey) "Ready" else "Missing",
                            containerColor = if (uiState.hasKey) colors.tertiaryContainer else colors.errorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        InfoTile(
                            icon = R.drawable.ic_shield_lock_filled,
                            label = "Charm",
                            value = "256-bit",
                            containerColor = colors.secondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Modifier.protectionWave(visible: Boolean, center: () -> Offset): Modifier {
    val color = MaterialTheme.colorScheme.primaryContainer
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "protectionWave"
    )
    return drawWithCache {
        val cubics = MaterialShapes.Cookie12Sided.cubics
        onDrawBehind {
            val origin = center()
            when {
                progress == 0f || origin.isUnspecified -> Unit
                progress == 1f -> drawRect(color)
                else -> {
                    val side = size.maxDimension * 2.6f * progress
                    val topLeft = origin - Offset(side / 2, side / 2)
                    drawPath(cubics.toPath(Size(side, side), topLeft), color)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectionStatus(connectionState: ConnectionState) {
    val (title, subtitle) = when (connectionState) {
        is ConnectionState.Disconnected -> "Disconnected" to "Your traffic is not going through the VPN"
        is ConnectionState.Connecting -> "Connecting…" to "Establishing the encrypted tunnel"
        is ConnectionState.Connected -> "Protected" to if (connectionState.onlySelectedApps) {
            "Only the apps you selected use the VPN"
        } else {
            "Your traffic is encrypted to your server"
        }
        is ConnectionState.Reconnecting ->
            "Reconnecting…" to "Attempt ${connectionState.attempt}" +
                connectionState.maxAttempts?.let { " of $it" }.orEmpty()
    }
    val fadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        AnimatedContent(
            targetState = title,
            transitionSpec = {
                (slideInVertically(slideSpec) { it / 2 } + fadeIn(fadeSpec)) togetherWith
                    (slideOutVertically(slideSpec) { -it / 2 } + fadeOut(fadeSpec))
            },
            label = "statusTitle"
        ) {
            Text(
                text = it,
                style = MaterialTheme.typography.displayLargeEmphasized,
                autoSize = TextAutoSize.StepBased(minFontSize = 28.sp, maxFontSize = 57.sp),
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = LocalContentColor.current.copy(alpha = 0.8f),
            textAlign = TextAlign.Center
        )
        Box(modifier = Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            if (connectionState.isEngaged && connectionState !is ConnectionState.Connected) {
                LinearWavyProgressIndicator()
            }
        }
    }
}

private data class Notice(val text: String, val isError: Boolean)

@Composable
private fun HomeNotice(uiState: HomeUiState, consentDenied: Boolean) {
    val setupMessage = when {
        uiState.isLoading -> null
        uiState.activeProfile == null -> "Add a profile to get started."
        !uiState.hasKey -> "This profile has no key yet. Import vpn.key to connect."
        else -> null
    }
    val message = when {
        consentDenied -> "VPN permission is required to connect."
        else -> setupMessage ?: uiState.failureMessage
    }
    val current = message?.let { Notice(it, isError = consentDenied || setupMessage == null) }
    // Keeps the text and colour while the notice animates out.
    var shown by remember { mutableStateOf(current) }
    if (current != null) shown = current
    val (text, isError) = shown ?: return

    val sizeSpec = MaterialTheme.motionScheme.slowSpatialSpec<IntSize>()
    val fadeSpec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    AnimatedVisibility(
        visible = current != null,
        enter = expandVertically(sizeSpec) + fadeIn(fadeSpec),
        exit = shrinkVertically(sizeSpec) + fadeOut(fadeSpec)
    ) {
        Surface(
            color = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.tertiaryContainer
            },
            shape = MaterialTheme.shapes.largeIncreased,
            // Inside the animation, so that the gap opens and closes with the notice.
            modifier = Modifier
                .padding(bottom = 8.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    painter = painterResource(
                        if (isError) R.drawable.ic_block_outlined else R.drawable.ic_info_outlined
                    ),
                    contentDescription = null
                )
                Text(text = text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ServerCard(profile: VpnProfile?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = DsvpnDefaults.itemColor,
        shape = MaterialTheme.shapes.extraLargeIncreased,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (profile != null) {
                ProfileBadge(profileId = profile.id, name = profile.name, size = 64.dp)
            } else {
                ShapedIcon(icon = R.drawable.ic_add_outlined, size = 64.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile?.name ?: "Add your server",
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = profile?.endpoint ?: "It takes an address and a key",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(painterResource(R.drawable.ic_chevron_right_outlined), contentDescription = null)
        }
    }
}

@Composable
private fun InfoTile(
    icon: Int,
    label: String,
    value: String,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxHeight()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(painterResource(icon), contentDescription = null)
            Column {
                Text(text = label, style = MaterialTheme.typography.labelMedium)
                Text(text = value, style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
    }
}
