package com.dsvpn.app.ui.components

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

private val MaxBlur = 28.dp
private val FadeBelowBar = 40.dp
private val FullStrengthAfter = 32.dp

@Composable
fun Modifier.topBarBlur(barHeight: Dp, state: ScrollState): Modifier =
    topBarBlur(barHeight) { state.value }

@Composable
fun Modifier.topBarBlur(barHeight: Dp, state: LazyListState): Modifier =
    topBarBlur(barHeight) {
        if (state.firstVisibleItemIndex > 0) Int.MAX_VALUE else state.firstVisibleItemScrollOffset
    }

/** Blurs content as it scrolls under a transparent top bar. Android 12 and older only get the tint. */
@Composable
private fun Modifier.topBarBlur(barHeight: Dp, scrolledBy: () -> Int): Modifier {
    val pageColor = DsvpnDefaults.pageColor
    val tint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 0.9f else 1f
    val fadeEnd = barHeight + FadeBelowBar
    fun Density.strength() = (scrolledBy() / FullStrengthAfter.toPx()).coerceIn(0f, 1f)
    return this
        .drawWithContent {
            drawContent()
            val alpha = tint * strength()
            if (alpha > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to pageColor.copy(alpha = alpha),
                        1f to pageColor.copy(alpha = 0f),
                        endY = fadeEnd.toPx()
                    ),
                    size = Size(size.width, fadeEnd.toPx())
                )
            }
        }
        .blur {
            val strength = strength()
            if (strength > 0f) {
                blurRadiusSpec = BlurRadiusSpec.linearGradient(
                    start = DpOffset.Zero,
                    end = DpOffset(0.dp, fadeEnd),
                    stops = listOf(
                        BlurStop(fraction = 0f, radius = MaxBlur * strength),
                        BlurStop(fraction = 1f, radius = 0.dp)
                    )
                )
            }
        }
        .background(pageColor)
}
