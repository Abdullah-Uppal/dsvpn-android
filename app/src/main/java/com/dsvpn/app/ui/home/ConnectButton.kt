package com.dsvpn.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.dsvpn.app.R
import com.dsvpn.app.data.model.ConnectionState
import com.dsvpn.app.ui.components.toPath
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectButton(
    connectionState: ConnectionState,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val isConnected = connectionState is ConnectionState.Connected
    val isBusy = connectionState.isEngaged && !isConnected

    val targetPolygon = when {
        isBusy -> MaterialShapes.Sunny
        isConnected -> MaterialShapes.Cookie12Sided
        else -> MaterialShapes.Cookie9Sided
    }
    val shape = rememberMorphingShape(targetPolygon)

    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceContainerHighest
            isConnected -> colors.primary
            isBusy -> colors.tertiaryContainer
            else -> colors.primaryContainer
        },
        animationSpec = motion.slowEffectsSpec(),
        label = "connectContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.onSurfaceVariant
            isConnected -> colors.onPrimary
            isBusy -> colors.onTertiaryContainer
            else -> colors.onPrimaryContainer
        },
        animationSpec = motion.slowEffectsSpec(),
        label = "connectContent"
    )

    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isBusy) {
        if (isBusy) {
            while (true) {
                rotation.animateTo(rotation.value + 360f, tween(12_000, easing = LinearEasing))
            }
        } else {
            rotation.animateTo((rotation.value / 360f).roundToInt() * 360f, motion.slowSpatialSpec())
            rotation.snapTo(0f)
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "connectScale"
    )

    val (icon, label) = when {
        isBusy -> R.drawable.ic_close_outlined to "Cancel"
        isConnected -> R.drawable.ic_power_settings_new_filled to "Disconnect"
        else -> R.drawable.ic_power_settings_new_filled to "Connect"
    }

    val breath = remember { Animatable(0f) }
    LaunchedEffect(isConnected) {
        while (isConnected) {
            breath.animateTo(1f, tween(2_400))
            breath.animateTo(0f, tween(2_400))
        }
        breath.animateTo(0f, motion.slowSpatialSpec())
    }

    Box(modifier = modifier.size(288.dp), contentAlignment = Alignment.Center) {
        HaloLayers.forEach { halo ->
            Box(
                modifier = Modifier
                    .size(halo.size)
                    .graphicsLayer {
                        rotationZ = halo.tilt + rotation.value * halo.turn
                        val swell = 1f + breath.value * halo.swell
                        scaleX = swell
                        scaleY = swell
                        this.shape = shape.value
                        clip = true
                    }
                    .background(containerColor.copy(alpha = halo.alpha))
            )
        }
        Box(
            modifier = Modifier
                .size(200.dp)
                .graphicsLayer {
                    rotationZ = rotation.value
                    scaleX = scale
                    scaleY = scale
                    this.shape = shape.value
                    clip = true
                }
                .background(containerColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer { rotationZ = -rotation.value }
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = contentColor
                )
            }
        }
    }
}

private class Halo(val size: Dp, val alpha: Float, val tilt: Float, val turn: Float, val swell: Float)

private val HaloLayers = listOf(
    Halo(size = 288.dp, alpha = 0.22f, tilt = 20f, turn = 1f, swell = 0.07f),
    Halo(size = 244.dp, alpha = 0.40f, tilt = 0f, turn = -1f, swell = 0.05f)
)

private class MorphHolder(val morph: Morph, val target: RoundedPolygon) {
    val progress = Animatable(0f)
}

@Composable
private fun rememberMorphingShape(target: RoundedPolygon): ShapeState {
    var holder by remember { mutableStateOf(MorphHolder(Morph(target, target), target)) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(target) {
        if (holder.target != target) holder = MorphHolder(Morph(holder.target, target), target)
        holder.progress.animateTo(1f, spec)
    }
    return remember { ShapeState { MorphShape(holder.morph, holder.progress.value) } }
}

private class ShapeState(private val read: () -> Shape) {
    val value: Shape get() = read()
}

private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(morph.asCubics(progress).toPath(size))
}
