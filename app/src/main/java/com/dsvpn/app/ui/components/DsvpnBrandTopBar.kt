package com.dsvpn.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dsvpn.app.R
import kotlin.math.roundToInt

private const val HANKEN_GROTESK_CAP_HEIGHT = 0.697f

// The rounded logo looks shorter than the letters at equal height, so it extends past them.
private const val LOGO_OVERSHOOT = 0.06f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DsvpnWordmark(modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.headlineMediumEmphasized.copy(fontWeight = FontWeight.ExtraBold)
    val capHeight = with(LocalDensity.current) { style.fontSize.toDp() * HANKEN_GROTESK_CAP_HEIGHT }
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = "DSVPN" },
        horizontalArrangement = Arrangement.spacedBy(1.5.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_dsvpn_logo),
            contentDescription = null,
            modifier = Modifier
                .height(capHeight * (1 + 2 * LOGO_OVERSHOOT))
                .alignBy { (it.measuredHeight * (1 + LOGO_OVERSHOOT) / (1 + 2 * LOGO_OVERSHOOT)).roundToInt() }
        )
        Text(text = "SVPN", style = style, maxLines = 1, modifier = Modifier.alignByBaseline())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsvpnBrandTopBar(
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            DsvpnWordmark()
        },
        // Icon buttons already have 4 dp of touch area around them.
        actions = { TopBarActions(endPadding = 8.dp, content = actions) },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            titleContentColor = LocalContentColor.current
        ),
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsvpnPageTopBar(
    title: String,
    onBack: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    MediumFlexibleTopAppBar(
        title = { Text(title) },
        subtitle = subtitle?.let { { Text(it) } },
        navigationIcon = {
            FilledTonalIconButton(
                onClick = onBack,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
            }
        },
        actions = { TopBarActions(content = actions) },
        colors = pageTopBarColors(),
        scrollBehavior = scrollBehavior,
        modifier = modifier
    )
}

@Composable
private fun TopBarActions(endPadding: Dp = 12.dp, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.padding(end = endPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun pageTopBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
    subtitleContentColor = MaterialTheme.colorScheme.onSurface
)
