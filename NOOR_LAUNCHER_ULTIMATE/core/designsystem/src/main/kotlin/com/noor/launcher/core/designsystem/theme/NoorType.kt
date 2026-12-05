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

/**
 * Amiri Quran (SIL OFL 1.1), made for the Quran's script: the Uthmani marks, the end-of-ayah sign
 * with its number inside, and pause marks. Used for the Quran and the adhkar only.
 */
val NoorQuranFontFamily = FontFamily(Font(R.font.noor_amiri_quran, FontWeight.Normal))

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
    /** A page's title, before it folds into the top bar as the page scrolls; section heroes. */
    val headline: TextStyle = style(26, 36, FontWeight.SemiBold),
    val title: TextStyle = style(20, 28, FontWeight.Medium),
    val titleSmall: TextStyle = style(17, 24, FontWeight.Medium),
    val body: TextStyle = style(15, 23, FontWeight.Normal),
    val bodySmall: TextStyle = style(13, 19, FontWeight.Normal),
    val label: TextStyle = style(12, 16, FontWeight.Medium),
    val caption: TextStyle = style(11, 15, FontWeight.Normal),
    val number: TextStyle = style(22, 28, FontWeight.Medium).copy(fontFeatureSettings = "tnum"),
    /** Times in a row, such as the five prayers on the home screen: tabular, so the columns align. */
    val numberSmall: TextStyle = style(13, 18, FontWeight.Medium).copy(fontFeatureSettings = "tnum"),
    /** The Quran: stacked marks need about twice the type size between lines. */
    val quran: TextStyle = quranStyle(25, 54),
    /** Surah names and the Bismillah heading. */
    val quranHeading: TextStyle = quranStyle(30, 56),
    /** Adhkar, and Quran search results. */
    val dhikr: TextStyle = quranStyle(21, 44),
    /** The night screen's clock: large and thin, so it lights few pixels. */
    val nightClock: TextStyle = style(96, 104, FontWeight.Light, -0.03).copy(fontFeatureSettings = "tnum"),
)

private fun quranStyle(size: Int, line: Int) = TextStyle(
    fontFamily = NoorQuranFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
    lineHeightStyle = Trim,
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
