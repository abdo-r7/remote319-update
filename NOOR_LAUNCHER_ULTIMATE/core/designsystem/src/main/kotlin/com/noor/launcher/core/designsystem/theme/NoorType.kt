package com.noor.launcher.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.noor.launcher.core.designsystem.R

/** IBM Plex Sans Arabic (SIL OFL 1.1): one family for Arabic and Latin, bundled offline. */
val NoorFontFamily = FontFamily(
    Font(R.font.noor_plex_arabic_light, FontWeight.Light),
    Font(R.font.noor_plex_arabic_regular, FontWeight.Normal),
    Font(R.font.noor_plex_arabic_medium, FontWeight.Medium),
    Font(R.font.noor_plex_arabic_semibold, FontWeight.SemiBold),
)

private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = NoorFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
    lineHeightStyle = Trim,
)

/** NOOR type scale. Arabic needs ~1.45x line height; numbers use tabular figures. */
@Immutable
data class NoorTypography(
    val clock: TextStyle = style(84, 92, FontWeight.Light, -0.02).copy(fontFeatureSettings = "tnum"),
    val display: TextStyle = style(34, 44, FontWeight.Light),
    val headline: TextStyle = style(26, 36, FontWeight.SemiBold),
    val title: TextStyle = style(20, 28, FontWeight.Medium),
    val titleSmall: TextStyle = style(17, 24, FontWeight.Medium),
    val body: TextStyle = style(15, 23, FontWeight.Normal),
    val bodySmall: TextStyle = style(13, 19, FontWeight.Normal),
    val label: TextStyle = style(12, 16, FontWeight.Medium),
    val caption: TextStyle = style(11, 15, FontWeight.Normal),
    val number: TextStyle = style(22, 28, FontWeight.Medium).copy(fontFeatureSettings = "tnum"),
)

val LocalNoorTypography = staticCompositionLocalOf { NoorTypography() }

internal fun NoorTypography.toMaterial() = Typography(
    displayLarge = clock,
    displayMedium = display,
    displaySmall = display,
    headlineLarge = headline,
    headlineMedium = headline,
    headlineSmall = title,
    titleLarge = title,
    titleMedium = titleSmall,
    titleSmall = titleSmall,
    bodyLarge = body,
    bodyMedium = bodySmall,
    bodySmall = caption,
    labelLarge = titleSmall.copy(fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = label,
    labelSmall = caption,
)
