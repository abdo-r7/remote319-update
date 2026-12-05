package com.noor.launcher.feature.islamic

import android.content.ActivityNotFoundException
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.component.pressScale
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.displayName
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.core.ui.use24HourClock

/** A tool on the hub. [sacred] ones (the Quran, the adhkar, the Qibla, prayer) carry the gold mark. */
private data class HubTool(val screen: IslamicScreen, val icon: ImageVector, val title: Int, val subtitle: Int, val sacred: Boolean)

private val gridTools = listOf(
    HubTool(IslamicScreen.Quran, NoorIcons.Quran, R.string.tool_quran, R.string.tool_quran_sub, sacred = true),
    HubTool(IslamicScreen.Adhkar, NoorIcons.Hand, R.string.tool_adhkar, R.string.tool_adhkar_sub, sacred = true),
    HubTool(IslamicScreen.Prayers, NoorIcons.Mosque, R.string.tool_prayers, R.string.tool_prayers_sub, sacred = true),
    HubTool(IslamicScreen.Qibla, NoorIcons.Qibla, R.string.tool_qibla, R.string.tool_qibla_sub, sacred = true),
    HubTool(IslamicScreen.Tasbih, NoorIcons.Tasbih, R.string.tool_tasbih, R.string.tool_tasbih_sub, sacred = false),
    HubTool(IslamicScreen.Calendar, NoorIcons.Calendar, R.string.tool_calendar, R.string.tool_calendar_sub, sacred = false),
)

@Composable
fun HubPage(
    navigate: (IslamicScreen) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: (String) -> Unit,
    viewModel: IslamicViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val prayer by viewModel.prayer.collectAsStateWithLifecycle()
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    IslamicPageScaffold(stringResource(R.string.islamic_center), onBack) {
        IslamicList {
            item {
                HeroCard(
                    settings = settings,
                    prayer = prayer,
                    hijriLine = settings?.let { s -> hijriLine(viewModel, s) },
                    onOpen = { navigate(IslamicScreen.Prayers) },
                    onSetLocation = { onOpenSettings(IslamicSettingsLinks.LOCATION) },
                    modifier = Modifier.padding(top = NoorSpacing.sm),
                )
            }
            item {
                ContinueReadingCard(
                    reading = reading,
                    onClick = {
                        val at = reading
                        navigate(if (at != null) IslamicScreen.Reader(at.ref.surah, at.ref.ayah) else IslamicScreen.Quran)
                    },
                    modifier = Modifier.padding(top = NoorSpacing.md),
                )
            }
            item { Spacer(Modifier.height(NoorSpacing.md)) }
            items(gridTools.chunked(2), key = { row -> row.first().title }) { row ->
                TwoColumns(
                    modifier = Modifier.padding(bottom = NoorSpacing.md).height(IntrinsicSize.Max),
                    start = { m -> row[0].let { ToolTile(it.icon, stringResource(it.title), stringResource(it.subtitle), { navigate(it.screen) }, m, it.sacred) } },
                    end = row.getOrNull(1)?.let { tool ->
                        { m -> ToolTile(tool.icon, stringResource(tool.title), stringResource(tool.subtitle), { navigate(tool.screen) }, m, tool.sacred) }
                    },
                )
            }
            item {
                WideTile(NoorIcons.Crescent, stringResource(R.string.tool_night), stringResource(R.string.tool_night_sub)) {
                    navigate(IslamicScreen.Night)
                }
            }
            item {
                // NOOR's Fajr and Jumu'ah alarms live in their own screen, shared with the work alarm.
                val context = LocalContext.current
                WideTile(
                    NoorIcons.Alarm,
                    stringResource(R.string.tool_alarms),
                    stringResource(R.string.tool_alarms_sub),
                    Modifier.padding(top = NoorSpacing.md),
                ) {
                    try {
                        context.startActivity(NoorScreens.alarms(context))
                    } catch (e: ActivityNotFoundException) {
                        // Only in a build without the alarms screen.
                    }
                }
            }
            item { SourceNote(stringResource(R.string.hub_sources)) }
        }
    }
}

@Composable
private fun hijriLine(viewModel: IslamicViewModel, settings: NoorSettings): String {
    val numerals = LocalAppearance.current.numerals
    val arabic = isArabicUi()
    val locale = currentLocale()
    val today = viewModel.today(settings.prayer)
    val hijri = viewModel.hijriToday(settings.prayer)
    return "${NoorFormat.weekday(today, locale)} ${NoorFormat.hijri(hijri, arabic, numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}"
}

@Composable
private fun HeroCard(
    settings: NoorSettings?,
    prayer: PrayerState?,
    hijriLine: String?,
    onOpen: () -> Unit,
    onSetLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Noor.colors
    val interaction = remember { MutableInteractionSource() }
    val ready = prayer as? PrayerState.Ready
    Box(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .pressScale(interaction)
            .glass(colors, NoorShapes.extraLarge, strong = true, islamicTint = true)
            .clip(NoorShapes.extraLarge)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpen),
    ) {
        StarOrnament(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(NoorSpacing.xl), verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
            if (hijriLine != null) {
                Text(hijriLine, style = Noor.type.titleSmall, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
            }
            val now = ready?.now
            if (now != null) {
                Text(
                    "${NoorFormat.gregorian(now.toLocalDate(), currentLocale(), LocalAppearance.current.numerals)} ${stringResource(UiR.string.noor_gregorian_suffix)}",
                    style = Noor.type.bodySmall,
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(NoorSpacing.md))
            when (prayer) {
                is PrayerState.Ready -> NextPrayerBlock(prayer)
                PrayerState.NeedsLocation -> {
                    Text(stringResource(R.string.hub_location_title), style = Noor.type.title, color = colors.textPrimary)
                    Text(stringResource(R.string.hub_location_message), style = Noor.type.bodySmall, color = colors.textSecondary)
                    Spacer(Modifier.height(NoorSpacing.sm))
                    NoorSecondaryButton(stringResource(R.string.hub_set_location), onSetLocation, icon = NoorIcons.Location, contentColor = colors.islamic)
                }
                is PrayerState.Unavailable -> Text(stringResource(R.string.hub_unavailable), style = Noor.type.body, color = colors.textSecondary)
                null -> Spacer(Modifier.height(64.dp))
            }
            val location = settings?.prayer?.location
            if (ready != null && location != null) {
                Spacer(Modifier.height(NoorSpacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(NoorIcons.Location, null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(NoorSpacing.xs))
                    Text(location.displayName(), style = Noor.type.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun NextPrayerBlock(prayer: PrayerState.Ready) {
    val colors = Noor.colors
    val arabic = isArabicUi()
    val next = prayer.next
    val name = if (arabic) next.prayer.arabicNameOn(next.isFriday) else next.prayer.englishNameOn(next.isFriday)
    val time = NoorFormat.time(next.time, use24HourClock(), LocalAppearance.current.numerals, currentLocale())
    val tomorrow = next.time.toLocalDate().isAfter(prayer.now.toLocalDate())
    Text(
        if (tomorrow) "${stringResource(R.string.hub_next_prayer)} · ${stringResource(R.string.hub_tomorrow)}" else stringResource(R.string.hub_next_prayer),
        style = Noor.type.label,
        color = colors.textSecondary,
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        // The prayer at hand is what the gold is for on this card.
        Text(name, style = Noor.type.display, color = colors.islamic, modifier = Modifier.weight(1f))
        Text(time, style = Noor.type.number, color = colors.textPrimary)
    }
    Text(remainingText(next.minutesRemaining), style = Noor.type.body, color = colors.textSecondary)
}

/** A quiet eight-pointed star in the card's top corner, NOOR's Islamic signature. */
@Composable
private fun StarOrnament(modifier: Modifier) {
    val tint = Noor.colors.islamic
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val radius = size.height * 0.55f
        val x = if (rtl) radius * 0.35f else size.width - radius * 0.35f
        val c = Offset(x, radius * 0.25f)
        drawPath(eightPointStar(c, radius), tint.copy(alpha = 0.10f), style = Stroke(width = 1.2.dp.toPx()))
        drawPath(eightPointStar(c, radius * 0.72f), tint.copy(alpha = 0.07f), style = Stroke(width = 1.dp.toPx()))
        drawPath(eightPointStar(c, radius * 0.44f), tint.copy(alpha = 0.05f))
    }
}

@Composable
private fun ContinueReadingCard(reading: ReadingPosition?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val arabic = isArabicUi()
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .pressScale(interaction)
            .heightIn(min = 72.dp)
            .glass(colors, NoorShapes.large)
            .clip(NoorShapes.large)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphCircle(NoorIcons.Quran)
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (reading != null) R.string.hub_continue_reading else R.string.hub_start_reading),
                style = Noor.type.titleSmall,
                color = colors.textPrimary,
            )
            val sub = if (reading != null) {
                val name = if (arabic) reading.surah.arabicName else reading.surah.transliteratedName
                stringResource(R.string.hub_reading_position, name, num(reading.ref.ayah))
            } else {
                stringResource(R.string.hub_start_reading_sub)
            }
            Text(sub, style = Noor.type.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(NoorIcons.Forward, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun WideTile(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = Noor.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .pressScale(interaction)
            .heightIn(min = 72.dp)
            .glass(colors, NoorShapes.large)
            .clip(NoorShapes.large)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphCircle(icon, sacred = false)
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = Noor.type.titleSmall, color = colors.textPrimary)
            Text(subtitle, style = Noor.type.bodySmall, color = colors.textSecondary)
        }
        Icon(NoorIcons.Forward, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}
