package com.noor.launcher.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Raw NOOR palette. The five brand colours come from the Master Brief; Sacred Gold is taken from
 * the Design Book mockups (icon, prayer card) and is used for Islamic glyphs only.
 * Outside core:designsystem no code may declare a colour literal or read this palette
 * (DesignTokenGuardTest). Inside it, only the sky (`SkyPalette`) has colours of its own.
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
    val NavyTop = Color(0xFF0B1E3A)
    val NavyRaised = Color(0xFF0D2140)
    val NavySheet = Color(0xFF0B1B33)
    val SlateText = Color(0xFF4E5F78)
    val PearlDeep = Color(0xFFE4ECF8)

    // Derived tones that exist for contrast (WCAG 2.2, checked by ContrastTest). Each keeps its
    // source hue; only the lightness moves, just enough to reach 4.5:1.
    /** Electric Blue, deeper: Pearl text on it and it as text on Pearl both reach 4.5:1. */
    val ElectricBlueDeep = Color(0xFF0060E6)
    /** Sacred Gold for text and icons on light surfaces. */
    val SacredGoldInk = Color(0xFF876122)
    /** Third text level on dark surfaces, including glass over the brightest sky. */
    val SecondaryTextDim = Color(0xFF9AABC2)
    /** Third text level on light surfaces. */
    val SlateTextSoft = Color(0xFF5B6B82)

    /** The night screen: true black (an AMOLED pixel showing it is off) and a dim amber. */
    val Night = Color(0xFF000000)
    val NightAmber = Color(0xFFC9A46A)
    val NightAmberDim = Color(0xFF9C8156)

    /** Destructive actions only (uninstall, delete). */
    val Danger = Color(0xFFFF5A6E)
    val DangerDeep = Color(0xFFC81E35)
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
    /** Text and icons on a [danger] fill. */
    val onDanger: Color,
    val scrim: Color,
    val divider: Color,
    /** A switch's track while it is off: a quiet fill, as on iOS. */
    val switchTrackOff: Color,
    /**
     * The rim of a switch's thumb while it is off. Where the track is pale (the light theme), the rim
     * is what sets the thumb apart from it (ContrastTest).
     */
    val switchThumbRim: Color,
    /** The soft highlight over a row or button under the finger, in place of a ripple. */
    val pressHighlight: Color,
    /** The empty part of a track, such as the prayer timeline on the home screen. */
    val track: Color,
    /** The night screen, the same in both themes (ContrastTest measures it). */
    val night: Color = NoorPalette.Night,
    val nightText: Color = NoorPalette.NightAmber,
    val nightTextDim: Color = NoorPalette.NightAmberDim,
)

fun noorDarkColors(islamic: Color = NoorPalette.SacredGold, islamicDeep: Color = NoorPalette.SacredGoldDeep) = NoorColors(
    isDark = true,
    background = NoorPalette.MidnightNavy,
    backgroundTop = NoorPalette.NavyTop,
    backgroundBottom = NoorPalette.NavyDeep,
    sheet = NoorPalette.NavySheet,
    glassBody = NoorPalette.NavyRaised.copy(alpha = 0.72f),
    glass = NoorPalette.PearlWhite.copy(alpha = 0.08f),
    glassStrong = NoorPalette.PearlWhite.copy(alpha = 0.13f),
    glassBorderTop = NoorPalette.PearlWhite.copy(alpha = 0.22f),
    glassBorderBottom = NoorPalette.PearlWhite.copy(alpha = 0.05f),
    textPrimary = NoorPalette.PearlWhite,
    textSecondary = NoorPalette.SecondaryText,
    textTertiary = NoorPalette.SecondaryTextDim,
    accent = NoorPalette.ElectricBlueDeep,
    onAccent = NoorPalette.PearlWhite,
    accentGlow = NoorPalette.NeonCyan,
    islamic = islamic,
    islamicDeep = islamicDeep,
    danger = NoorPalette.Danger,
    onDanger = NoorPalette.MidnightNavy,
    scrim = NoorPalette.NavyDeep.copy(alpha = 0.72f),
    divider = NoorPalette.PearlWhite.copy(alpha = 0.08f),
    switchTrackOff = NoorPalette.PearlWhite.copy(alpha = 0.16f),
    switchThumbRim = NoorPalette.NavyDeep.copy(alpha = 0.28f),
    pressHighlight = NoorPalette.PearlWhite.copy(alpha = 0.10f),
    track = NoorPalette.PearlWhite.copy(alpha = 0.16f),
)

fun noorLightColors(islamic: Color = NoorPalette.SacredGoldInk, islamicDeep: Color = NoorPalette.SacredGoldDeep) = NoorColors(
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
    textTertiary = NoorPalette.SlateTextSoft,
    accent = NoorPalette.ElectricBlueDeep,
    onAccent = NoorPalette.PearlWhite,
    accentGlow = NoorPalette.ElectricBlueDeep,
    islamic = islamic,
    islamicDeep = islamicDeep,
    danger = NoorPalette.DangerDeep,
    onDanger = NoorPalette.PearlWhite,
    scrim = NoorPalette.MidnightNavy.copy(alpha = 0.45f),
    divider = NoorPalette.MidnightNavy.copy(alpha = 0.08f),
    switchTrackOff = NoorPalette.MidnightNavy.copy(alpha = 0.10f),
    switchThumbRim = NoorPalette.SlateTextSoft,
    pressHighlight = NoorPalette.MidnightNavy.copy(alpha = 0.07f),
    track = NoorPalette.MidnightNavy.copy(alpha = 0.12f),
)

val LocalNoorColors = staticCompositionLocalOf { noorDarkColors() }
