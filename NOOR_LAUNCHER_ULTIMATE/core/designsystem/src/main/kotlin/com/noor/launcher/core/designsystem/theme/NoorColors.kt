package com.noor.launcher.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Raw NOOR palette. The five brand colours come from the Master Brief; Sacred Gold is taken from
 * the Design Book mockups (icon, prayer card) and is used for Islamic glyphs only.
 * Nothing outside this file may declare a colour literal (enforced by review, see DESIGN_SYSTEM.md).
 */
object NoorPalette {
    val MidnightNavy = Color(0xFF071426)
    val ElectricBlue = Color(0xFF1677FF)
    val NeonCyan = Color(0xFF36D9FF)
    val PearlWhite = Color(0xFFF4F8FF)
    val SecondaryText = Color(0xFFA7B8CF)

    val SacredGold = Color(0xFFE3B45F)
    val SacredGoldDeep = Color(0xFFB9852E)

    // Derived tones (same hues, different lightness) for depth and the light theme.
    val NavyDeep = Color(0xFF040B16)
    val NavyRaised = Color(0xFF0D2140)
    val NavySheet = Color(0xFF0B1B33)
    val SlateText = Color(0xFF4E5F78)
    val PearlDeep = Color(0xFFE4ECF8)

    /** Destructive actions only (uninstall, delete). */
    val Danger = Color(0xFFFF5A6E)
}

/** Semantic colours. Components read these, never [NoorPalette] directly. */
@Immutable
data class NoorColors(
    val isDark: Boolean,
    val background: Color,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val sheet: Color,
    /** Frosted base under every glass surface: keeps text readable over the sky and stars. */
    val glassBody: Color,
    val glass: Color,
    val glassStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentGlow: Color,
    val islamic: Color,
    val islamicDeep: Color,
    val danger: Color,
    val scrim: Color,
    val divider: Color,
)

fun noorDarkColors(islamic: Color = NoorPalette.SacredGold, islamicDeep: Color = NoorPalette.SacredGoldDeep) = NoorColors(
    isDark = true,
    background = NoorPalette.MidnightNavy,
    backgroundTop = Color(0xFF0B1E3A),
    backgroundBottom = NoorPalette.NavyDeep,
    sheet = NoorPalette.NavySheet,
    glassBody = NoorPalette.NavyRaised.copy(alpha = 0.58f),
    glass = NoorPalette.PearlWhite.copy(alpha = 0.08f),
    glassStrong = NoorPalette.PearlWhite.copy(alpha = 0.13f),
    glassBorderTop = NoorPalette.PearlWhite.copy(alpha = 0.22f),
    glassBorderBottom = NoorPalette.PearlWhite.copy(alpha = 0.05f),
    textPrimary = NoorPalette.PearlWhite,
    textSecondary = NoorPalette.SecondaryText,
    textTertiary = NoorPalette.SecondaryText.copy(alpha = 0.72f),
    accent = NoorPalette.ElectricBlue,
    onAccent = NoorPalette.PearlWhite,
    accentGlow = NoorPalette.NeonCyan,
    islamic = islamic,
    islamicDeep = islamicDeep,
    danger = NoorPalette.Danger,
    scrim = NoorPalette.NavyDeep.copy(alpha = 0.72f),
    divider = NoorPalette.PearlWhite.copy(alpha = 0.08f),
)

fun noorLightColors(islamic: Color = NoorPalette.SacredGoldDeep, islamicDeep: Color = NoorPalette.SacredGoldDeep) = NoorColors(
    isDark = false,
    background = NoorPalette.PearlWhite,
    backgroundTop = NoorPalette.PearlWhite,
    backgroundBottom = NoorPalette.PearlDeep,
    sheet = NoorPalette.PearlWhite,
    glassBody = Color.White.copy(alpha = 0.40f),
    glass = Color.White.copy(alpha = 0.72f),
    glassStrong = Color.White.copy(alpha = 0.88f),
    glassBorderTop = Color.White,
    glassBorderBottom = NoorPalette.MidnightNavy.copy(alpha = 0.08f),
    textPrimary = NoorPalette.MidnightNavy,
    textSecondary = NoorPalette.SlateText,
    textTertiary = NoorPalette.SlateText.copy(alpha = 0.8f),
    accent = NoorPalette.ElectricBlue,
    onAccent = NoorPalette.PearlWhite,
    accentGlow = NoorPalette.ElectricBlue,
    islamic = islamic,
    islamicDeep = islamicDeep,
    danger = Color(0xFFD7263D),
    scrim = NoorPalette.MidnightNavy.copy(alpha = 0.45f),
    divider = NoorPalette.MidnightNavy.copy(alpha = 0.08f),
)

val LocalNoorColors = staticCompositionLocalOf { noorDarkColors() }
