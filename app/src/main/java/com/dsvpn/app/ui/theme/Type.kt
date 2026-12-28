package com.dsvpn.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.dsvpn.app.R

val AppFontFamily = FontFamily(
    Font(R.font.hanken_grotesk_thin, FontWeight.Thin),
    Font(R.font.hanken_grotesk_thin_italic, FontWeight.Thin, FontStyle.Italic),
    Font(R.font.hanken_grotesk_extra_light, FontWeight.ExtraLight),
    Font(R.font.hanken_grotesk_extra_light_italic, FontWeight.ExtraLight, FontStyle.Italic),
    Font(R.font.hanken_grotesk_light, FontWeight.Light),
    Font(R.font.hanken_grotesk_light_italic, FontWeight.Light, FontStyle.Italic),
    Font(R.font.hanken_grotesk_regular, FontWeight.Normal),
    Font(R.font.hanken_grotesk_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.hanken_grotesk_medium, FontWeight.Medium),
    Font(R.font.hanken_grotesk_medium_italic, FontWeight.Medium, FontStyle.Italic),
    Font(R.font.hanken_grotesk_semi_bold, FontWeight.SemiBold),
    Font(R.font.hanken_grotesk_semi_bold_italic, FontWeight.SemiBold, FontStyle.Italic),
    Font(R.font.hanken_grotesk_bold, FontWeight.Bold),
    Font(R.font.hanken_grotesk_bold_italic, FontWeight.Bold, FontStyle.Italic),
    Font(R.font.hanken_grotesk_extra_bold, FontWeight.ExtraBold),
    Font(R.font.hanken_grotesk_extra_bold_italic, FontWeight.ExtraBold, FontStyle.Italic),
    Font(R.font.hanken_grotesk_black, FontWeight.Black),
    Font(R.font.hanken_grotesk_black_italic, FontWeight.Black, FontStyle.Italic)
)

private val Baseline = Typography()

private fun TextStyle.branded(weight: FontWeight? = fontWeight) =
    copy(fontFamily = AppFontFamily, fontWeight = weight)

val Typography = Typography(
    displayLarge = Baseline.displayLarge.branded(),
    displayMedium = Baseline.displayMedium.branded(),
    displaySmall = Baseline.displaySmall.branded(),
    headlineLarge = Baseline.headlineLarge.branded(),
    headlineMedium = Baseline.headlineMedium.branded(FontWeight.SemiBold),
    headlineSmall = Baseline.headlineSmall.branded(),
    titleLarge = Baseline.titleLarge.branded(FontWeight.SemiBold),
    titleMedium = Baseline.titleMedium.branded(),
    titleSmall = Baseline.titleSmall.branded(),
    bodyLarge = Baseline.bodyLarge.branded(),
    bodyMedium = Baseline.bodyMedium.branded(),
    bodySmall = Baseline.bodySmall.branded(),
    labelLarge = Baseline.labelLarge.branded(),
    labelMedium = Baseline.labelMedium.branded(),
    labelSmall = Baseline.labelSmall.branded(),
    displayLargeEmphasized = Baseline.displayLargeEmphasized.branded(FontWeight.Bold),
    displayMediumEmphasized = Baseline.displayMediumEmphasized.branded(FontWeight.Bold),
    displaySmallEmphasized = Baseline.displaySmallEmphasized.branded(FontWeight.Bold),
    headlineLargeEmphasized = Baseline.headlineLargeEmphasized.branded(FontWeight.Bold),
    headlineMediumEmphasized = Baseline.headlineMediumEmphasized.branded(FontWeight.Bold),
    headlineSmallEmphasized = Baseline.headlineSmallEmphasized.branded(FontWeight.Bold),
    titleLargeEmphasized = Baseline.titleLargeEmphasized.branded(FontWeight.SemiBold),
    titleMediumEmphasized = Baseline.titleMediumEmphasized.branded(FontWeight.SemiBold),
    titleSmallEmphasized = Baseline.titleSmallEmphasized.branded(FontWeight.SemiBold),
    bodyLargeEmphasized = Baseline.bodyLargeEmphasized.branded(),
    bodyMediumEmphasized = Baseline.bodyMediumEmphasized.branded(),
    bodySmallEmphasized = Baseline.bodySmallEmphasized.branded(),
    labelLargeEmphasized = Baseline.labelLargeEmphasized.branded(FontWeight.SemiBold),
    labelMediumEmphasized = Baseline.labelMediumEmphasized.branded(FontWeight.SemiBold),
    labelSmallEmphasized = Baseline.labelSmallEmphasized.branded(FontWeight.SemiBold),
)
