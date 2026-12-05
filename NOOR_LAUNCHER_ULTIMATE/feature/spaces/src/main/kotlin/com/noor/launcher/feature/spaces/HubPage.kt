package com.noor.launcher.feature.spaces

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat

/**
 * The spaces, one tap each: driving first, the space people open in a hurry, then a grid of two by
 * two. Spaces that need an integration NOOR doesn't have yet are not shown as buttons
 * (docs/ECOSYSTEM.md lists them).
 */
@Composable
internal fun HubPage(state: SpacesUiState, navigate: (SpacesScreen) -> Unit, onBack: () -> Unit, actions: SpacesActions) {
    val colors = Noor.colors
    SpacePage(stringResource(R.string.spaces_title), onBack) {
        SpaceList {
            item {
                Text(
                    stringResource(R.string.spaces_intro),
                    style = Noor.type.body,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = NoorSpacing.screen).padding(bottom = NoorSpacing.lg),
                )
            }
            item { DrivingHero(onClick = { navigate(SpacesScreen.Driving) }) }
            item { Spacer(Modifier.height(NoorSpacing.md)) }
            item {
                TileRow(
                    { m ->
                        GridTile(
                            NoorIcons.Airplane, colors.accentGlow, stringResource(R.string.space_travel), stringResource(R.string.space_travel_sub),
                            onClick = { navigate(SpacesScreen.Travel) }, modifier = m,
                        )
                    },
                    { m ->
                        GridTile(
                            NoorIcons.Play, colors.accentGlow, stringResource(R.string.space_entertainment), stringResource(R.string.space_entertainment_sub),
                            onClick = { navigate(SpacesScreen.Entertainment) }, modifier = m,
                        )
                    },
                    modifier = Modifier.height(IntrinsicSize.Max),
                )
            }
            item {
                val open = state.openTasks.size
                val tasksLine = if (state.tasks.isNullOrEmpty()) {
                    stringResource(R.string.space_tasks_sub)
                } else {
                    pluralStringResource(R.plurals.tasks_open_count, open, NoorFormat.number(open.toLong(), LocalAppearance.current.numerals))
                }
                TileRow(
                    { m ->
                        GridTile(
                            NoorIcons.Checklist, colors.accentGlow, stringResource(R.string.space_tasks), tasksLine,
                            onClick = { navigate(SpacesScreen.Tasks()) }, modifier = m,
                        )
                    },
                    { m ->
                        GridTile(
                            NoorIcons.Crescent, colors.islamic, stringResource(R.string.space_night), stringResource(R.string.space_night_sub),
                            onClick = { actions.onOpenIslamic(SpacesLinks.ISLAMIC_NIGHT) }, modifier = m,
                        )
                    },
                    modifier = Modifier.padding(top = NoorSpacing.md).height(IntrinsicSize.Max),
                )
            }
            item { Note(stringResource(R.string.spaces_more_note), Modifier.padding(top = NoorSpacing.sm)) }
        }
    }
}

/** Driving mode's card: strong glass, a big glyph and a road that runs into the distance. */
@Composable
private fun DrivingHero(onClick: () -> Unit) {
    val colors = Noor.colors
    CardButton(onClick, Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth(), strong = true) {
        Box(Modifier.fillMaxWidth().heightIn(min = 152.dp)) {
            RoadOrnament(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(NoorSpacing.xl)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(NoorIcons.Car, colors.accentGlow, size = 52.dp)
                    Spacer(Modifier.width(NoorSpacing.md))
                    Text(stringResource(R.string.space_driving), style = Noor.type.headline, color = colors.textPrimary)
                }
                Spacer(Modifier.height(NoorSpacing.md))
                Text(stringResource(R.string.space_driving_sub), style = Noor.type.body, color = colors.textSecondary)
            }
        }
    }
}

/** Two lanes meeting at the horizon, drawn faintly in the card's end corner. */
@Composable
private fun RoadOrnament(modifier: Modifier) {
    val tint = Noor.colors.accentGlow
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val horizonX = if (rtl) w * 0.16f else w * 0.84f
        val spread = w * 0.2f
        val stroke = Stroke(width = 1.4.dp.toPx())
        val vanishing = Offset(horizonX, h * 0.18f)
        drawLine(tint.copy(alpha = 0.16f), vanishing, Offset(horizonX - spread, h), stroke.width)
        drawLine(tint.copy(alpha = 0.16f), vanishing, Offset(horizonX + spread, h), stroke.width)
        // The dashed centre line, its dashes growing as they come closer.
        var y = h * 0.3f
        var dash = h * 0.04f
        while (y < h) {
            drawLine(tint.copy(alpha = 0.22f), Offset(horizonX, y), Offset(horizonX, (y + dash).coerceAtMost(h)), stroke.width)
            y += dash * 2f
            dash *= 1.35f
        }
    }
}
