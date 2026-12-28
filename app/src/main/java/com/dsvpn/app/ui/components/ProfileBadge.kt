package com.dsvpn.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dsvpn.app.R

@OptIn(ExperimentalSharedTransitionApi::class)
class BadgeTransition(
    val sharedScope: SharedTransitionScope,
    val visibilityScope: AnimatedVisibilityScope
)

val LocalBadgeTransition = compositionLocalOf<BadgeTransition?> { null }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val BadgeShapes = listOf(
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Sunny,
    MaterialShapes.Gem,
    MaterialShapes.Cookie6Sided,
    MaterialShapes.Pentagon,
    MaterialShapes.SoftBurst,
    MaterialShapes.Cookie7Sided,
    MaterialShapes.Slanted
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ProfileBadge(
    profileId: String,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    checked: Boolean = false
) {
    val hash = profileId.hashCode()
    val shape = BadgeShapes[Math.floorMod(hash, BadgeShapes.size)].toShape()
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (Math.floorMod(hash / BadgeShapes.size, 3)) {
        0 -> colors.primary to colors.onPrimary
        1 -> colors.tertiary to colors.onTertiary
        else -> colors.secondary to colors.onSecondary
    }
    val transition = LocalBadgeTransition.current
    val shared = if (transition == null) Modifier else with(transition.sharedScope) {
        Modifier.sharedBounds(
            rememberSharedContentState("badge-$profileId"),
            transition.visibilityScope
        )
    }
    Box(
        modifier = modifier
            .then(shared)
            .size(size)
            .background(container, shape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(targetState = checked, label = "badge") { isChecked ->
            if (isChecked) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(size / 2)
                )
            } else {
                Text(
                    text = name.trim().take(1).uppercase().ifEmpty { "?" },
                    style = MaterialTheme.typography.displaySmallEmphasized,
                    fontSize = with(LocalDensity.current) { (size * 0.42f).toSp() },
                    color = content
                )
            }
        }
    }
}
