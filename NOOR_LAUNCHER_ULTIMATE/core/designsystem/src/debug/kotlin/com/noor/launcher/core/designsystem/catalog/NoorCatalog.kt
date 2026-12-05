package com.noor.launcher.core.designsystem.catalog

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.ButtonRow
import com.noor.launcher.core.designsystem.component.ChipsRow
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.HoldToConfirmButton
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorChip
import com.noor.launcher.core.designsystem.component.NoorDock
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorOrb
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.NoorSegmentedControl
import com.noor.launcher.core.designsystem.component.NoorSwitch
import com.noor.launcher.core.designsystem.component.NoorTimeWheel
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.NoorTopBarState
import com.noor.launcher.core.designsystem.component.NoorVoiceWave
import com.noor.launcher.core.designsystem.component.OrbState
import com.noor.launcher.core.designsystem.component.PageIndicator
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.StepperRow
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.WeekdayPicker
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.LocalNoorColors
import com.noor.launcher.core.designsystem.theme.LocalNoorMotion
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorMotion
import com.noor.launcher.core.designsystem.theme.NoorPalette
import com.noor.launcher.core.designsystem.theme.NoorRadius
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.theme.NoorTypography
import com.noor.launcher.core.designsystem.theme.noorColorsFor
import com.noor.launcher.core.designsystem.wallpaper.NoorDynamicWallpaper
import com.noor.launcher.core.designsystem.wallpaper.SkyPhase
import com.noor.launcher.core.model.IslamicAccent
import kotlin.math.roundToInt

/** The catalog's sections, in page order. Screenshots capture one section at a time. */
enum class CatalogSection { Colours, Type, Controls, Surfaces, Layout, Icons }

/**
 * Every NOOR design token and component on one page, in the surrounding [NoorTheme][com.noor.launcher.core.designsystem.theme.NoorTheme]:
 * everything a screen is built from. Debug builds only (the app's CatalogActivity); screenshots of
 * each section are in core/designsystem/src/test/screenshots.
 *
 * The controls are live: toggles toggle, choices select and every button reports its tap.
 * Token names are the names in code. `CatalogCompletenessTest` fails when a token or an icon is
 * added to the design system but not to this page.
 *
 * The catalog's own labels are English and always left-to-right (names and numbers would be
 * reordered in a right-to-left paragraph). The components themselves are shown in [demoDirection]:
 * right-to-left by default, as NOOR ships.
 *
 * @param islamicAccent the accent of the surrounding theme. The home is always dark, so the
 *   "on the sky" glass sample uses the dark colours with this accent.
 */
@Composable
fun NoorCatalog(
    modifier: Modifier = Modifier,
    sections: List<CatalogSection> = CatalogSection.entries,
    demoDirection: LayoutDirection = LayoutDirection.Rtl,
    islamicAccent: IslamicAccent = IslamicAccent.SACRED_GOLD,
    scrollable: Boolean = true,
    header: @Composable ColumnScope.() -> Unit = {},
) {
    var lastTap by remember { mutableStateOf("") }
    val onTap: (String) -> Unit = { lastTap = it }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalDemoDirection provides demoDirection) {
        Column(
            modifier
                .fillMaxSize()
                .background(Noor.colors.background)
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(bottom = NoorSpacing.xxxl),
        ) {
            header()
            sections.forEach { section ->
                when (section) {
                    CatalogSection.Colours -> ColoursSection()
                    CatalogSection.Type -> TypeSection()
                    CatalogSection.Controls -> ControlsSection(lastTap, onTap)
                    CatalogSection.Surfaces -> SurfacesSection(islamicAccent, onTap)
                    CatalogSection.Layout -> LayoutSection()
                    CatalogSection.Icons -> IconsSection()
                }
            }
        }
    }
}

private val LocalDemoDirection = staticCompositionLocalOf { LayoutDirection.Rtl }

/** Components in the direction the catalog demonstrates. */
@Composable
private fun Demo(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LocalDemoDirection.current, content = content)
}

// Tokens, by their names in code ---------------------------------------------------------------

/** Every semantic colour of [c], the ones components read. */
internal fun colorTokens(c: NoorColors): List<Pair<String, Color>> = listOf(
    "background" to c.background,
    "backgroundTop" to c.backgroundTop,
    "backgroundBottom" to c.backgroundBottom,
    "sheet" to c.sheet,
    "glassBody" to c.glassBody,
    "glass" to c.glass,
    "glassStrong" to c.glassStrong,
    "glassBorderTop" to c.glassBorderTop,
    "glassBorderBottom" to c.glassBorderBottom,
    "textPrimary" to c.textPrimary,
    "textSecondary" to c.textSecondary,
    "textTertiary" to c.textTertiary,
    "accent" to c.accent,
    "onAccent" to c.onAccent,
    "accentGlow" to c.accentGlow,
    "islamic" to c.islamic,
    "islamicDeep" to c.islamicDeep,
    "danger" to c.danger,
    "onDanger" to c.onDanger,
    "scrim" to c.scrim,
    "divider" to c.divider,
    "switchTrackOff" to c.switchTrackOff,
    "switchThumbRim" to c.switchThumbRim,
    "pressHighlight" to c.pressHighlight,
    "track" to c.track,
    "night" to c.night,
    "nightText" to c.nightText,
    "nightTextDim" to c.nightTextDim,
)

/** The raw palette the semantic colours are made from. Components never read it. */
internal fun paletteTokens(): List<Pair<String, Color>> = with(NoorPalette) {
    listOf(
        "MidnightNavy" to MidnightNavy,
        "ElectricBlue" to ElectricBlue,
        "NeonCyan" to NeonCyan,
        "PearlWhite" to PearlWhite,
        "SecondaryText" to SecondaryText,
        "SacredGold" to SacredGold,
        "SacredGoldDeep" to SacredGoldDeep,
        "NavyDeep" to NavyDeep,
        "NavyTop" to NavyTop,
        "NavyRaised" to NavyRaised,
        "NavySheet" to NavySheet,
        "SlateText" to SlateText,
        "PearlDeep" to PearlDeep,
        "ElectricBlueDeep" to ElectricBlueDeep,
        "SacredGoldInk" to SacredGoldInk,
        "SecondaryTextDim" to SecondaryTextDim,
        "SlateTextSoft" to SlateTextSoft,
        "Night" to Night,
        "NightAmber" to NightAmber,
        "NightAmberDim" to NightAmberDim,
        "Danger" to Danger,
        "DangerDeep" to DangerDeep,
    )
}

internal fun typeTokens(t: NoorTypography): List<Pair<String, TextStyle>> = listOf(
    "clock" to t.clock,
    "display" to t.display,
    "headline" to t.headline,
    "title" to t.title,
    "titleSmall" to t.titleSmall,
    "body" to t.body,
    "bodySmall" to t.bodySmall,
    "label" to t.label,
    "caption" to t.caption,
    "number" to t.number,
    "numberSmall" to t.numberSmall,
    "quran" to t.quran,
    "quranHeading" to t.quranHeading,
    "dhikr" to t.dhikr,
    "nightClock" to t.nightClock,
)

internal fun spacingTokens(): List<Pair<String, Dp>> = with(NoorSpacing) {
    listOf("xxs" to xxs, "xs" to xs, "sm" to sm, "md" to md, "lg" to lg, "xl" to xl, "xxl" to xxl, "xxxl" to xxxl, "screen" to screen)
}

internal fun radiusTokens(): List<Pair<String, Dp>> = with(NoorRadius) { listOf("sm" to sm, "md" to md, "lg" to lg, "xl" to xl) }

internal fun sizeTokens(): List<Pair<String, Dp>> = with(NoorSizes) {
    listOf(
        "iconSmall" to iconSmall,
        "icon" to icon,
        "touchTarget" to touchTarget,
        "appIcon" to appIcon,
        "dockIcon" to dockIcon,
        "dockHeight" to dockHeight,
        "searchBarHeight" to searchBarHeight,
    )
}

internal fun shapeTokens(): List<Pair<String, Shape>> = with(NoorShapes) {
    listOf("small" to small, "medium" to medium, "large" to large, "extraLarge" to extraLarge, "pill" to pill, "sheet" to sheet)
}

/** The radius behind each shape, as the catalog labels it. */
private fun shapeNote(name: String): String = when (name) {
    "small" -> "${NoorRadius.sm.value.roundToInt()} dp"
    "medium" -> "${NoorRadius.md.value.roundToInt()} dp"
    "large" -> "${NoorRadius.lg.value.roundToInt()} dp"
    "extraLarge" -> "${NoorRadius.xl.value.roundToInt()} dp"
    "pill" -> "50%"
    "sheet" -> "${NoorRadius.xl.value.roundToInt()} dp top"
    else -> ""
}

/** Every finite motion spec, by its function name. */
internal fun motionCurves(m: NoorMotion): List<Pair<String, FiniteAnimationSpec<Float>>> = listOf(
    "quick" to m.quick(),
    "standard" to m.standard(),
    "emphasized" to m.emphasized(),
    "gentleSpring" to m.gentleSpring(),
    "bouncySpring" to m.bouncySpring(),
    "settle" to m.settle(),
    "responsive" to m.responsive(),
    "release" to m.release(),
    "press" to m.press(),
    "pageEnter" to m.pageEnter(),
    "pageExit" to m.pageExit(),
)

private fun motionNote(name: String): String = when (name) {
    "quick" -> "quick · ${NoorMotion.DURATION_QUICK} ms"
    "standard" -> "standard · ${NoorMotion.DURATION_STANDARD} ms"
    "emphasized" -> "emphasized · ${NoorMotion.DURATION_EMPHASIZED} ms"
    "release" -> "release · ${NoorMotion.DURATION_RELEASE} ms"
    "press" -> "press · ${NoorMotion.DURATION_PRESS} ms"
    "pageEnter" -> "pageEnter · ${NoorMotion.DURATION_PAGE_ENTER} ms"
    "pageExit" -> "pageExit · ${NoorMotion.DURATION_PAGE_EXIT} ms"
    else -> name
}

internal fun iconTokens(): List<Pair<String, ImageVector>> = with(NoorIcons) {
    listOf(
        "Search" to Search, "Mic" to Mic, "Settings" to Settings, "Tune" to Tune, "Apps" to Apps,
        "Quran" to Quran, "Qibla" to Qibla, "Tasbih" to Tasbih, "Mosque" to Mosque, "Crescent" to Crescent,
        "Sun" to Sun, "Close" to Close, "Back" to Back, "Forward" to Forward, "ChevronUp" to ChevronUp,
        "ChevronDown" to ChevronDown, "Check" to Check, "Plus" to Plus, "Minus" to Minus, "Trash" to Trash,
        "Info" to Info, "EyeOff" to EyeOff, "Eye" to Eye, "Lock" to Lock, "Home" to Home,
        "Folder" to Folder, "Location" to Location, "Bell" to Bell, "Palette" to Palette, "Gesture" to Gesture,
        "Shield" to Shield, "Sparkle" to Sparkle, "Compass" to Compass, "Clock" to Clock, "Calendar" to Calendar,
        "Edit" to Edit, "More" to More, "Refresh" to Refresh, "Flashlight" to Flashlight, "Pages" to Pages,
        "Star" to Star, "Globe" to Globe, "Gauge" to Gauge, "Wallpaper" to Wallpaper, "Bookmark" to Bookmark,
        "Hand" to Hand, "EightPointStar" to EightPointStar,
        "Person" to Person, "Phone" to Phone, "Message" to Message, "Document" to Document, "Calculator" to Calculator,
        "Image" to Image, "Play" to Play, "Bolt" to Bolt, "Copy" to Copy,
        "Share" to Share, "BookmarkFilled" to BookmarkFilled, "TextSize" to TextSize, "BellOff" to BellOff,
        "Widgets" to Widgets, "Battery" to Battery,
        "Send" to Send, "Stop" to Stop, "Attach" to Attach, "Key" to Key, "Compose" to Compose,
        "Alarm" to Alarm, "Sunrise" to Sunrise, "Briefcase" to Briefcase,
        "Wifi" to Wifi, "Bluetooth" to Bluetooth, "Airplane" to Airplane, "Cellular" to Cellular, "DarkTheme" to DarkTheme,
        "RotationLock" to RotationLock, "BatterySaver" to BatterySaver, "Speaker" to Speaker, "PlayFilled" to PlayFilled,
        "Pause" to Pause, "SkipNext" to SkipNext, "SkipPrevious" to SkipPrevious, "Music" to Music,
        "ArrowUpRight" to ArrowUpRight, "Toggles" to Toggles, "Fingerprint" to Fingerprint, "Backspace" to Backspace,
        "Car" to Car, "Navigation" to Navigation, "Checklist" to Checklist,
    )
}

/** "#0D2140", or "#0D2140 · 72%" for a translucent colour. */
internal fun Color.describe(): String {
    val hex = "#%06X".format(toArgb() and 0xFFFFFF)
    val percent = (alpha * 100).roundToInt()
    return if (percent >= 100) hex else "$hex · $percent%"
}

// Sections -------------------------------------------------------------------------------------

@Composable
private fun CatalogTitle(title: String, note: String) {
    Column(Modifier.padding(start = NoorSpacing.screen, end = NoorSpacing.screen, top = NoorSpacing.xxl, bottom = NoorSpacing.xs)) {
        Text(title, style = Noor.type.title, color = Noor.colors.textPrimary, modifier = Modifier.semantics { heading() })
        Text(note, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
    }
}

/** Two items per row, each taking half the width. */
@Composable
private fun <T> TwoColumns(items: List<T>, item: @Composable (T, Modifier) -> Unit) {
    Column(Modifier.padding(horizontal = NoorSpacing.screen)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
                row.forEach { item(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ColoursSection() {
    val colors = Noor.colors
    CatalogTitle(
        "Colours",
        "Semantic colours of the ${if (colors.isDark) "dark" else "light"} theme. Text tokens meet 4.5:1 " +
            "on every surface they can sit on (ContrastTest).",
    )
    TwoColumns(colorTokens(colors)) { (name, color), modifier -> Swatch(name, color, modifier) }
    SectionHeader("Palette · components never read these directly")
    TwoColumns(paletteTokens()) { (name, color), modifier -> Swatch(name, color, modifier) }
}

@Composable
private fun Swatch(name: String, color: Color, modifier: Modifier) {
    val colors = Noor.colors
    Row(modifier.padding(vertical = NoorSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Canvas(
            Modifier
                .size(36.dp)
                .clip(NoorShapes.small)
                .border(1.dp, colors.divider, NoorShapes.small),
        ) {
            // A checkerboard shows through translucent colours.
            val cell = size.width / 4
            for (i in 0 until 4) {
                for (j in 0 until 4) {
                    drawRect(if ((i + j) % 2 == 0) CheckerLight else CheckerDark, Offset(i * cell, j * cell), Size(cell, cell))
                }
            }
            drawRect(color)
        }
        Spacer(Modifier.width(NoorSpacing.sm))
        Column {
            Text(name, style = Noor.type.label, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(color.describe(), style = Noor.type.caption, color = colors.textSecondary, maxLines = 1)
        }
    }
}

/** Al-Fatiha 1:1, exactly as in the bundled Tanzil Uthmani text. */
private const val BASMALA = "\u0628\u0650\u0633\u0652\u0645\u0650 \u0671\u0644\u0644\u0651\u064e\u0647\u0650 " +
    "\u0671\u0644\u0631\u0651\u064e\u062d\u0652\u0645\u064e\u0670\u0646\u0650 \u0671\u0644\u0631\u0651\u064e\u062d\u0650\u064a\u0645\u0650"

private val CheckerLight = Color(0xFFFFFFFF)
private val CheckerDark = Color(0xFFC9D2DE)

@Composable
private fun TypeSection() {
    val colors = Noor.colors
    CatalogTitle("Type", "IBM Plex Sans Arabic for the interface, Amiri for the Quran and adhkar. Size / line height in sp, then weight.")
    typeTokens(Noor.type).forEach { (name, style) ->
        val sample = when (name) {
            "clock", "nightClock" -> "10:22"
            "number", "numberSmall" -> "11:46 · 24"
            // Al-Fatiha 1:1 as bundled (Tanzil Uthmani), the Islamic Center's heading and a dhikr.
            "quran" -> BASMALA
            "quranHeading" -> "سورة الفاتحة"
            "dhikr" -> "سُبْحَانَ اللَّهِ"
            else -> "نور يضيء يومك · NOOR"
        }
        Column(Modifier.padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.xs)) {
            Text(
                "$name · ${style.fontSize.value.roundToInt()}/${style.lineHeight.value.roundToInt()} · ${style.fontWeight?.weight}",
                style = Noor.type.caption,
                color = colors.textSecondary,
            )
            Text(sample, style = style, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ControlsSection(lastTap: String, onTap: (String) -> Unit) {
    CatalogTitle("Controls", "Every state the screens use. All of them work: tap them.")
    Demo { NoorTopBar("NoorTopBar", onBack = { onTap("NoorTopBar back") }, backLabel = "Back") }
    // The same bar once its page has scrolled: the large title has folded into the row.
    Demo {
        NoorTopBar(
            "NoorTopBar, folded",
            onBack = { onTap("NoorTopBar back") },
            backLabel = "Back",
            state = remember { NoorTopBarState(initialFolded = Float.MAX_VALUE) },
        )
    }
    // Inline, for a page that opens with a heading of its own: the title stays small in the bar.
    Demo { NoorTopBar("NoorTopBar, inline", onBack = { onTap("NoorTopBar back") }, backLabel = "Back", largeTitle = false) }
    SectionHeader("Buttons")
    Demo { ButtonsDemo(lastTap, onTap) }
    SectionHeader("Rows on a GlassGroup")
    Demo { RowsDemo(onTap) }
    SectionHeader("Pickers")
    Demo { PickersDemo(onTap) }
    SectionHeader("NoorSegmentedControl")
    Demo {
        var view by remember { mutableIntStateOf(0) }
        NoorSegmentedControl(
            listOf("Categories", "A–Z"),
            selected = view,
            onSelect = { view = it },
            modifier = Modifier.padding(horizontal = NoorSpacing.lg),
        )
    }
    SectionHeader("NoorChip · a choice in a group, or an action")
    Demo { ChipsDemo(onTap) }
}

/** Selectable chips as the App Library's row (the views, then categories), and action chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsDemo(onTap: (String) -> Unit) {
    var picked by remember { mutableIntStateOf(0) }
    val options = listOf("Categories", "A–Z", "Social", "Islamic")
    Column(verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
        Row(Modifier.padding(horizontal = NoorSpacing.md).selectableGroup()) {
            options.forEachIndexed { i, label -> NoorChip(label, onClick = { picked = i }, selected = i == picked) }
        }
        FlowRow(Modifier.padding(horizontal = NoorSpacing.md)) {
            NoorChip("Prayer times", onClick = { onTap("NoorChip Prayer times") })
            NoorChip("Qibla", onClick = { onTap("NoorChip Qibla") }, icon = NoorIcons.Compass)
        }
    }
}

@Composable
private fun PickersDemo(onTap: (String) -> Unit) {
    var chip by remember { mutableIntStateOf(1) }
    var step by remember { mutableIntStateOf(2) }
    var days by remember { mutableStateOf(List(7) { it < 5 }) }
    var time by remember { mutableIntStateOf(7 * 60 + 30) }
    val steps = listOf("10 min earlier", "5 min earlier", "At the time", "5 min later", "10 min later")
    Column(verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
        GlassGroup {
            ChipsRow("ChipsRow", listOf("3", "5", "10", "15"), chip, { chip = it }, subtitle = "Minutes: one of a few short options")
            GroupDivider()
            StepperRow(
                "StepperRow",
                steps[step],
                onDecrease = if (step > 0) ({ step-- }) else null,
                onIncrease = if (step < steps.lastIndex) ({ step++ }) else null,
                decreaseLabel = "Earlier",
                increaseLabel = "Later",
            )
            GroupDivider()
            WeekdayPicker(
                labels = listOf("S", "M", "T", "W", "T", "F", "S"),
                descriptions = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"),
                selected = days,
                onToggle = { i -> days = days.toMutableList().also { it[i] = !it[i] } },
            )
            GroupDivider()
            NoorTimeWheel(
                minuteOfDay = time,
                use24Hour = false,
                onChange = { time = it },
                number = { it.toString() },
                amLabel = "AM",
                pmLabel = "PM",
                hourLabel = "Hour",
                minuteLabel = "Minute",
            )
        }
        var switched by remember { mutableStateOf(true) }
        var other by remember { mutableStateOf(false) }
        Row(Modifier.padding(horizontal = NoorSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Text("NoorSwitch, on a card", style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
            NoorSwitch(checked = other, onCheckedChange = { other = it }, label = "Off")
            NoorSwitch(checked = switched, onCheckedChange = { switched = it }, label = "On")
        }
        HoldToConfirmButton(
            "HoldToConfirmButton",
            "Hold to confirm",
            onConfirm = { onTap("HoldToConfirmButton") },
            modifier = Modifier.padding(horizontal = NoorSpacing.lg),
        )
    }
}

@Composable
private fun ButtonsDemo(lastTap: String, onTap: (String) -> Unit) {
    Column(Modifier.padding(horizontal = NoorSpacing.lg), verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
            NoorPrimaryButton("Primary", onClick = { onTap("Primary") }, icon = NoorIcons.Check)
            NoorPrimaryButton("Disabled", onClick = {}, enabled = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            NoorSecondaryButton("Secondary", onClick = { onTap("Secondary") }, icon = NoorIcons.Edit)
            NoorIconButton(NoorIcons.Search, "Icon button") { onTap("Icon button") }
            NoorIconButton(NoorIcons.Mic, "Glass icon button", glass = true) { onTap("Glass icon button") }
        }
        Text(
            if (lastTap.isEmpty()) "Last tap: none" else "Last tap: $lastTap",
            style = Noor.type.caption,
            color = Noor.colors.textSecondary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xs),
        )
    }
}

@Composable
private fun RowsDemo(onTap: (String) -> Unit) {
    var notify by remember { mutableStateOf(true) }
    var stars by remember { mutableStateOf(false) }
    var choice by remember { mutableIntStateOf(0) }
    GlassGroup {
        NavigationRow("NavigationRow", subtitle = "Opens a page", icon = NoorIcons.Palette, value = "Value") { onTap("NavigationRow") }
        GroupDivider()
        ButtonRow("ButtonRow", icon = NoorIcons.Refresh, value = "Acts in place") { onTap("ButtonRow") }
        GroupDivider()
        ToggleRow(
            "ToggleRow",
            checked = notify,
            onCheckedChange = { notify = it },
            subtitle = "A long subtitle wraps under the title and keeps clear of the switch",
            icon = NoorIcons.Bell,
        )
        GroupDivider()
        ToggleRow("Islamic tint", checked = stars, onCheckedChange = { stars = it }, icon = NoorIcons.Crescent, iconTint = Noor.colors.islamic)
        GroupDivider()
        ToggleRow("Disabled", checked = false, onCheckedChange = {}, subtitle = "Not available on this phone", enabled = false)
        GroupDivider()
        ChoiceRow("ChoiceRow, selected", selected = choice == 0, onSelect = { choice = 0 })
        GroupDivider()
        ChoiceRow("ChoiceRow", selected = choice == 1, onSelect = { choice = 1 }, subtitle = "With a subtitle")
    }
}

@Composable
private fun SurfacesSection(islamicAccent: IslamicAccent, onTap: (String) -> Unit) {
    CatalogTitle(
        "Surfaces",
        "Glass: frosted body and top sheen, no blur, set apart by tone. Only a floating surface has a top-lit edge. Text goes on normal glass; strong glass carries icons.",
    )
    Demo { GlassSamples(Modifier.padding(horizontal = NoorSpacing.lg)) }
    SectionHeader("On the home sky (the home is always dark)")
    Demo { SkyDemo(islamicAccent) }
    SectionHeader("NoorDock, at rest and as a drop target")
    Demo { DockDemo(islamicAccent) }
    SectionHeader("NoorOrb and NoorVoiceWave (NOOR AI), held still")
    Demo { AssistantDemo() }
    SectionHeader("Shapes · continuous corners")
    ShapesRow()
    SectionHeader("PageIndicator")
    Demo { PageIndicator(pageCount = 4, currentPage = 1, modifier = Modifier.padding(horizontal = NoorSpacing.screen)) }
    SectionHeader("EmptyState")
    Demo { EmptyStateDemo(onTap) }
}

@Composable
private fun SkyDemo(islamicAccent: IslamicAccent) {
    CompositionLocalProvider(LocalNoorColors provides noorColorsFor(darkTheme = true, islamicAccent = islamicAccent)) {
        Box(
            Modifier
                .padding(horizontal = NoorSpacing.lg)
                .fillMaxWidth()
                .height(150.dp)
                .clip(NoorShapes.large),
            contentAlignment = Alignment.Center,
        ) {
            NoorDynamicWallpaper(SkyPhase.NIGHT, moonIllumination = 0.7f, moonWaxing = true, animated = false, modifier = Modifier.matchParentSize())
            GlassSamples(Modifier.padding(horizontal = NoorSpacing.md))
        }
    }
}

/**
 * NOOR AI's orb in each of its states, and its voice wave at three levels. Held still, as the rest
 * of the page is (Reduce Motion): standing still, the orb shows thinking and writing by a full ring,
 * and listening by growing with the voice. It breathes and turns only on NOOR AI's own screens.
 */
@Composable
private fun AssistantDemo() {
    CompositionLocalProvider(LocalNoorMotion provides NoorMotion(reduced = true)) {
        Column(Modifier.padding(horizontal = NoorSpacing.lg), verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
                OrbState.entries.forEach { state ->
                    DemoCell(state.name, Modifier.weight(1f)) {
                        NoorOrb(state, Modifier.size(OrbDemoSize), level = ORB_DEMO_LEVEL, animated = false)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
                WAVE_DEMO_LEVELS.forEach { level ->
                    DemoCell("level $level", Modifier.weight(1f)) {
                        NoorVoiceWave(level, Modifier.width(WaveDemoWidth).height(WaveDemoHeight))
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoCell(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
        content()
        Text(label, style = Noor.type.caption, color = Noor.colors.textSecondary)
    }
}

private val OrbDemoSize = 64.dp
private val WaveDemoWidth = 72.dp
private val WaveDemoHeight = 32.dp
private const val ORB_DEMO_LEVEL = 0.6f
private val WAVE_DEMO_LEVELS = listOf(0f, 0.5f, 1f)

/**
 * Tall enough (above 3.2 × the largest radius) that continuous corners keep their full smoothing,
 * so each shape draws as it does on a real card. On a small square, large, extraLarge and pill
 * would all clamp to the same circle.
 */
private val ShapeTileHeight = 104.dp

@Composable
private fun ShapesRow() {
    Column(Modifier.padding(horizontal = NoorSpacing.lg), verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
        shapeTokens().chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
                pair.forEach { (name, shape) ->
                    // Outlined in the accent so the shape shows on both themes (light glass is white on white).
                    Column(
                        Modifier
                            .weight(1f)
                            .height(ShapeTileHeight)
                            .clip(shape)
                            .background(Noor.colors.accentGlow.copy(alpha = 0.16f))
                            .border(1.dp, Noor.colors.accentGlow, shape),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(name, style = Noor.type.label, color = Noor.colors.textPrimary)
                        Text(shapeNote(name), style = Noor.type.caption, color = Noor.colors.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateDemo(onTap: (String) -> Unit) {
    GlassGroup {
        EmptyState(
            title = "Nothing here yet",
            message = "Says what is missing and offers the one action that fixes it",
            action = { NoorSecondaryButton("Add", onClick = { onTap("EmptyState action") }, icon = NoorIcons.Plus) },
        )
    }
}

@Composable
private fun GlassSamples(modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
        GlassSample("glass", "Text", Modifier.weight(1f))
        GlassSample("strong", "Icons", Modifier.weight(1f), strong = true)
        GlassSample("Islamic wash", "Prayer", Modifier.weight(1f), islamicTint = true)
        GlassSample("floating", "Edge", Modifier.weight(1f), floating = true)
    }
}

/** The dock on the home sky with four stand-in icons, at rest and lit as a drop target. */
@Composable
private fun DockDemo(islamicAccent: IslamicAccent) {
    CompositionLocalProvider(LocalNoorColors provides noorColorsFor(darkTheme = true, islamicAccent = islamicAccent)) {
        Box(Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().clip(NoorShapes.large)) {
            NoorDynamicWallpaper(SkyPhase.NIGHT, moonIllumination = 0.7f, moonWaxing = true, animated = false, modifier = Modifier.matchParentSize())
            Column(Modifier.padding(NoorSpacing.md), verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
                listOf(false, true).forEach { active ->
                    NoorDock(Modifier.fillMaxWidth().height(NoorSizes.dockHeight), active = active) {
                        Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            repeat(DOCK_DEMO_SLOTS) {
                                Box(Modifier.size(NoorSizes.dockIcon).glass(Noor.colors, NoorShapes.medium, strong = true))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val DOCK_DEMO_SLOTS = 4

@Composable
private fun GlassSample(
    name: String,
    use: String,
    modifier: Modifier,
    strong: Boolean = false,
    islamicTint: Boolean = false,
    floating: Boolean = false,
) {
    Column(
        modifier
            .height(88.dp)
            .glass(Noor.colors, NoorShapes.medium, strong = strong, islamicTint = islamicTint, floating = floating)
            .padding(NoorSpacing.md),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(name, style = Noor.type.label, color = Noor.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(use, style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 1)
    }
}

@Composable
private fun LayoutSection() {
    val colors = Noor.colors
    CatalogTitle("Layout and motion", "Spacing, sizes and the motion curves. Reduce Motion and Battery Saver turn every curve into a snap.")
    SectionHeader("Spacing · bars drawn at 4×")
    spacingTokens().forEach { (name, value) ->
        Row(Modifier.padding(horizontal = NoorSpacing.screen, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$name · ${value.value.roundToInt()} dp", style = Noor.type.caption, color = colors.textSecondary, modifier = Modifier.width(96.dp))
            Box(Modifier.size(width = value * 4, height = 8.dp).background(colors.accentGlow, NoorShapes.pill))
        }
    }
    SectionHeader("Sizes")
    TwoColumns(sizeTokens()) { (name, value), modifier ->
        Text("$name · ${value.value.roundToInt()} dp", style = Noor.type.bodySmall, color = colors.textPrimary, modifier = modifier.padding(vertical = 2.dp))
    }
    SectionHeader("Radii · continuous corners in NoorShapes")
    TwoColumns(radiusTokens()) { (name, value), modifier ->
        Text("$name · ${value.value.roundToInt()} dp", style = Noor.type.bodySmall, color = colors.textPrimary, modifier = modifier.padding(vertical = 2.dp))
    }
    SectionHeader("Motion · tap Play")
    MotionDemo()
}

@Composable
private fun MotionDemo() {
    var forward by remember { mutableStateOf(false) }
    val motion = Noor.motion
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val track = Noor.colors.divider
    val dot = Noor.colors.accentGlow
    motionCurves(motion).forEach { (name, spec) ->
        val progress by animateFloatAsState(if (forward) 1f else 0f, spec, label = name)
        Row(Modifier.padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(motionNote(name), style = Noor.type.caption, color = Noor.colors.textSecondary, modifier = Modifier.width(150.dp))
            Canvas(Modifier.weight(1f).height(16.dp)) {
                val radius = size.height / 2
                drawLine(track, Offset(radius, center.y), Offset(size.width - radius, center.y), strokeWidth = 2.dp.toPx())
                val t = if (rtl) 1f - progress else progress
                drawCircle(dot, radius, Offset(radius + t * (size.width - 2 * radius), center.y))
            }
        }
    }
    NoorSecondaryButton(
        if (forward) "Play back" else "Play",
        onClick = { forward = !forward },
        icon = NoorIcons.Refresh,
        modifier = Modifier.padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm),
    )
}

@Composable
private fun IconsSection() {
    val icons = iconTokens()
    val mirrored = if (LocalDemoDirection.current == LayoutDirection.Rtl) "Shown right-to-left, so Back and Forward are mirrored." else "Back and Forward mirror in right-to-left."
    CatalogTitle("Icons", "${icons.size} line icons drawn for NOOR on a 24 dp grid. $mirrored")
    Demo { IconGrid(icons) }
}

@Composable
private fun IconGrid(icons: List<Pair<String, ImageVector>>) {
    Column(Modifier.padding(horizontal = NoorSpacing.md)) {
        icons.chunked(4).forEach { row ->
            Row {
                row.forEach { (name, icon) ->
                    Column(
                        Modifier.weight(1f).padding(vertical = NoorSpacing.sm),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(icon, contentDescription = name, tint = Noor.colors.textPrimary, modifier = Modifier.size(NoorSizes.icon))
                        Spacer(Modifier.height(NoorSpacing.xs))
                        Text(name, style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
