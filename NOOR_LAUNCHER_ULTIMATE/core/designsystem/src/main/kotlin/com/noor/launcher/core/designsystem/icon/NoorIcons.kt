package com.noor.launcher.core.designsystem.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * NOOR's own icon set: 24 dp grid, 1.75 dp rounded strokes, drawn in code (no icon font, no
 * extended icon library). Tinted by the caller, so every glyph follows the theme.
 */
object NoorIcons {
    val Search by lazy { icon("Search") { stroke { circle(10.5f, 10.5f, 6.5f); line(15.3f, 15.3f, 20f, 20f) } } }
    val Mic by lazy {
        icon("Mic") {
            stroke {
                roundRect(9f, 3f, 15f, 14.5f, 3f)
                moveTo(5.5f, 11.5f); arcToRelative(6.5f, 6.5f, 0f, false, false, 13f, 0f)
                line(12f, 18f, 12f, 21f); line(9f, 21f, 15f, 21f)
            }
        }
    }
    val Settings by lazy { icon("Settings") { stroke { gear(12f, 12f, 9.3f, 7.2f, 8) }; stroke { circle(12f, 12f, 2.9f) } } }
    val Tune by lazy {
        icon("Tune") {
            stroke {
                line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f)
            }
            fill { circle(15f, 7f, 2.2f); circle(8.5f, 12f, 2.2f); circle(13f, 17f, 2.2f) }
        }
    }
    val Apps by lazy {
        icon("Apps") {
            fill { for (y in listOf(6f, 12f, 18f)) for (x in listOf(6f, 12f, 18f)) circle(x, y, 1.7f) }
        }
    }
    val Quran by lazy {
        icon("Quran") {
            stroke {
                moveTo(12f, 6.5f)
                curveTo(10f, 5f, 7f, 4.5f, 3.5f, 5f); verticalLineTo(18f)
                curveTo(7f, 17.5f, 10f, 18f, 12f, 19.5f)
                curveTo(14f, 18f, 17f, 17.5f, 20.5f, 18f); verticalLineTo(5f)
                curveTo(17f, 4.5f, 14f, 5f, 12f, 6.5f); close()
                line(12f, 6.5f, 12f, 19.5f)
                line(6f, 9f, 9.5f, 9.6f); line(6f, 12f, 9.5f, 12.6f); line(14.5f, 9.6f, 18f, 9f); line(14.5f, 12.6f, 18f, 12f)
            }
        }
    }
    val Qibla by lazy {
        icon("Qibla") {
            stroke {
                roundRect(5f, 7.5f, 19f, 20.5f, 1.4f)
                line(5f, 11f, 19f, 11f)
                roundRect(13.2f, 14f, 16.2f, 20.5f, 0.6f)
                moveTo(12f, 2.5f); lineTo(14f, 5.2f); moveTo(12f, 2.5f); lineTo(10f, 5.2f)
            }
        }
    }
    val Tasbih by lazy {
        icon("Tasbih") {
            fill {
                val beads = 11
                for (i in 0 until beads) {
                    val a = -PI / 2 + (i + 0.5) * (2 * PI / (beads + 1))
                    circle(12f + 6.4f * cos(a).toFloat(), 10f + 6.4f * sin(a).toFloat(), 1.25f)
                }
            }
            stroke { line(12f, 16.4f, 12f, 21f); line(10.6f, 21f, 13.4f, 21f) }
        }
    }
    val Mosque by lazy {
        icon("Mosque") {
            stroke {
                line(2.5f, 20.5f, 21.5f, 20.5f)
                moveTo(7.5f, 20.5f); verticalLineTo(14.5f)
                curveTo(7.5f, 11.6f, 9.6f, 10f, 12f, 8.8f)
                curveTo(14.4f, 10f, 16.5f, 11.6f, 16.5f, 14.5f); verticalLineTo(20.5f)
                line(12f, 8.8f, 12f, 6.4f)
                moveTo(10.6f, 20.5f); verticalLineTo(18f); arcToRelative(1.4f, 1.4f, 0f, false, true, 2.8f, 0f); verticalLineTo(20.5f)
                line(4.2f, 20.5f, 4.2f, 11.5f); line(19.8f, 20.5f, 19.8f, 11.5f)
                moveTo(3.2f, 11.5f); lineTo(4.2f, 9.6f); lineTo(5.2f, 11.5f)
                moveTo(18.8f, 11.5f); lineTo(19.8f, 9.6f); lineTo(20.8f, 11.5f)
            }
            fill { circle(12f, 5.2f, 1f) }
        }
    }
    val Crescent by lazy {
        icon("Crescent") {
            stroke {
                moveTo(19.5f, 14.8f)
                arcTo(8.6f, 8.6f, 0f, true, true, 9.2f, 4.5f)
                arcTo(6.9f, 6.9f, 0f, false, false, 19.5f, 14.8f); close()
            }
        }
    }
    val Sun by lazy {
        icon("Sun") {
            stroke {
                circle(12f, 12f, 4f)
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    line(12f + 6.5f * cos(a).toFloat(), 12f + 6.5f * sin(a).toFloat(), 12f + 8.8f * cos(a).toFloat(), 12f + 8.8f * sin(a).toFloat())
                }
            }
        }
    }
    val Close by lazy { icon("Close") { stroke { line(6.5f, 6.5f, 17.5f, 17.5f); line(17.5f, 6.5f, 6.5f, 17.5f) } } }
    val Back by lazy { icon("Back", autoMirror = true) { stroke(2f) { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) } } }
    val Forward by lazy { icon("Forward", autoMirror = true) { stroke(2f) { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) } } }
    val ChevronUp by lazy { icon("ChevronUp") { stroke(2f) { moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f) } } }
    val ChevronDown by lazy { icon("ChevronDown") { stroke(2f) { moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f) } } }
    val Check by lazy { icon("Check") { stroke(2f) { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) } } }
    val Plus by lazy { icon("Plus") { stroke(2f) { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) } } }
    val Minus by lazy { icon("Minus") { stroke(2f) { line(5f, 12f, 19f, 12f) } } }
    val Trash by lazy {
        icon("Trash") {
            stroke {
                line(4f, 7f, 20f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 20f); horizontalLineTo(16.5f); lineTo(17.5f, 7f)
                moveTo(9.5f, 7f); verticalLineTo(4.5f); horizontalLineTo(14.5f); verticalLineTo(7f)
                line(10.2f, 11f, 10.5f, 16.5f); line(13.8f, 11f, 13.5f, 16.5f)
            }
        }
    }
    val Info by lazy { icon("Info") { stroke { circle(12f, 12f, 9f); line(12f, 11f, 12f, 16.5f) }; fill { circle(12f, 7.8f, 1.1f) } } }
    val EyeOff by lazy {
        icon("EyeOff") {
            stroke {
                moveTo(2.5f, 12f)
                curveTo(5f, 7f, 8.5f, 5f, 12f, 5f); curveTo(15.5f, 5f, 19f, 7f, 21.5f, 12f)
                curveTo(19f, 17f, 15.5f, 19f, 12f, 19f); curveTo(8.5f, 19f, 5f, 17f, 2.5f, 12f); close()
                circle(12f, 12f, 3f)
                line(4f, 4f, 20f, 20f)
            }
        }
    }
    val Eye by lazy {
        icon("Eye") {
            stroke {
                moveTo(2.5f, 12f)
                curveTo(5f, 7f, 8.5f, 5f, 12f, 5f); curveTo(15.5f, 5f, 19f, 7f, 21.5f, 12f)
                curveTo(19f, 17f, 15.5f, 19f, 12f, 19f); curveTo(8.5f, 19f, 5f, 17f, 2.5f, 12f); close()
                circle(12f, 12f, 3f)
            }
        }
    }
    val Lock by lazy {
        icon("Lock") {
            stroke {
                roundRect(5f, 10.5f, 19f, 20.5f, 2.5f)
                moveTo(8f, 10.5f); verticalLineTo(7.5f); arcToRelative(4f, 4f, 0f, false, true, 8f, 0f); verticalLineTo(10.5f)
                line(12f, 14.2f, 12f, 16.8f)
            }
        }
    }
    val Home by lazy {
        icon("Home") {
            stroke {
                moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f); verticalLineTo(19.5f)
                arcToRelative(1f, 1f, 0f, false, true, -1f, 1f); horizontalLineTo(5f)
                arcToRelative(1f, 1f, 0f, false, true, -1f, -1f); close()
                moveTo(10f, 20.5f); verticalLineTo(15f); horizontalLineTo(14f); verticalLineTo(20.5f)
            }
        }
    }
    val Folder by lazy {
        icon("Folder") {
            stroke {
                moveTo(3.5f, 7f); arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, -1.5f); horizontalLineTo(9.5f)
                lineTo(11.5f, 8f); horizontalLineTo(19f); arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, 1.5f); verticalLineTo(18f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, 1.5f); horizontalLineTo(5f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, -1.5f); close()
            }
        }
    }
    val Location by lazy {
        icon("Location") {
            stroke {
                moveTo(12f, 21f); curveTo(12f, 21f, 5f, 14.6f, 5f, 9.6f)
                arcToRelative(7f, 7f, 0f, false, true, 14f, 0f); curveTo(19f, 14.6f, 12f, 21f, 12f, 21f); close()
                circle(12f, 9.6f, 2.5f)
            }
        }
    }
    val Bell by lazy {
        icon("Bell") {
            stroke {
                moveTo(6f, 16.5f); verticalLineTo(11f); arcToRelative(6f, 6f, 0f, false, true, 12f, 0f); verticalLineTo(16.5f)
                lineTo(19.5f, 18f); horizontalLineTo(4.5f); close()
                moveTo(10f, 20.5f); arcToRelative(2f, 2f, 0f, false, false, 4f, 0f)
            }
        }
    }
    val Palette by lazy {
        icon("Palette") {
            stroke {
                moveTo(12f, 3.5f); arcToRelative(8.5f, 8.5f, 0f, true, false, 0f, 17f)
                curveToRelative(1.2f, 0f, 1.8f, -0.9f, 1.5f, -2f); curveToRelative(-0.4f, -1.3f, 0.5f, -2.5f, 1.9f, -2.5f)
                horizontalLineTo(17f); arcToRelative(3.5f, 3.5f, 0f, false, false, 3.5f, -3.5f)
                curveTo(20.5f, 7.2f, 16.7f, 3.5f, 12f, 3.5f); close()
            }
            fill { circle(7.6f, 11.2f, 1.2f); circle(9.6f, 7.4f, 1.2f); circle(14.2f, 7f, 1.2f) }
        }
    }
    val Gesture by lazy {
        icon("Gesture") {
            stroke {
                line(12f, 3.5f, 12f, 20.5f); line(3.5f, 12f, 20.5f, 12f)
                moveTo(9.5f, 6f); lineTo(12f, 3.5f); lineTo(14.5f, 6f)
                moveTo(9.5f, 18f); lineTo(12f, 20.5f); lineTo(14.5f, 18f)
                moveTo(6f, 9.5f); lineTo(3.5f, 12f); lineTo(6f, 14.5f)
                moveTo(18f, 9.5f); lineTo(20.5f, 12f); lineTo(18f, 14.5f)
            }
        }
    }
    val Shield by lazy {
        icon("Shield") {
            stroke {
                moveTo(12f, 3f); lineTo(19.5f, 6f); verticalLineTo(11.5f)
                curveTo(19.5f, 16f, 16.3f, 19.7f, 12f, 21f); curveTo(7.7f, 19.7f, 4.5f, 16f, 4.5f, 11.5f); verticalLineTo(6f); close()
                moveTo(9f, 12f); lineTo(11.2f, 14.2f); lineTo(15.2f, 10f)
            }
        }
    }
    val Sparkle by lazy {
        icon("Sparkle") {
            stroke {
                moveTo(11f, 4f); curveTo(11.6f, 8.6f, 14.4f, 11.4f, 19f, 12f)
                curveTo(14.4f, 12.6f, 11.6f, 15.4f, 11f, 20f); curveTo(10.4f, 15.4f, 7.6f, 12.6f, 3f, 12f)
                curveTo(7.6f, 11.4f, 10.4f, 8.6f, 11f, 4f); close()
            }
            fill { circle(19f, 5f, 1.2f) }
        }
    }
    val Compass by lazy {
        icon("Compass") {
            stroke { circle(12f, 12f, 9f) }
            stroke { moveTo(12f, 6.2f); lineTo(14.3f, 12f); lineTo(12f, 17.8f); lineTo(9.7f, 12f); close() }
        }
    }
    val Clock by lazy { icon("Clock") { stroke { circle(12f, 12f, 9f); moveTo(12f, 7f); verticalLineTo(12f); lineTo(15.5f, 14f) } } }
    val Calendar by lazy {
        icon("Calendar") {
            stroke { roundRect(4f, 5.5f, 20f, 20.5f, 2.2f); line(4f, 10f, 20f, 10f); line(8.5f, 3.5f, 8.5f, 7f); line(15.5f, 3.5f, 15.5f, 7f) }
        }
    }
    val Edit by lazy {
        icon("Edit") {
            stroke {
                moveTo(4f, 20f); lineTo(4.8f, 16.2f); lineTo(15.5f, 5.5f)
                arcToRelative(2f, 2f, 0f, false, true, 2.8f, 0f); lineTo(18.5f, 5.7f)
                arcToRelative(2f, 2f, 0f, false, true, 0f, 2.8f); lineTo(7.8f, 19.2f); close()
                line(13.5f, 7.5f, 16.5f, 10.5f)
            }
        }
    }
    val More by lazy { icon("More") { fill { circle(12f, 5.5f, 1.7f); circle(12f, 12f, 1.7f); circle(12f, 18.5f, 1.7f) } } }
    val Refresh by lazy {
        icon("Refresh") {
            stroke {
                moveTo(19.5f, 12f); arcToRelative(7.5f, 7.5f, 0f, true, true, -2.2f, -5.3f)
                moveTo(19.5f, 4.5f); verticalLineTo(8.5f); horizontalLineTo(15.5f)
            }
        }
    }
    val Flashlight by lazy {
        icon("Flashlight") {
            stroke {
                moveTo(8f, 3.5f); horizontalLineTo(16f); verticalLineTo(7f); lineTo(14.5f, 10f); verticalLineTo(20.5f)
                horizontalLineTo(9.5f); verticalLineTo(10f); lineTo(8f, 7f); close()
                line(12f, 13f, 12f, 15.5f)
            }
        }
    }
    val Pages by lazy {
        icon("Pages") {
            stroke { roundRect(4f, 4f, 11f, 11f, 2f); roundRect(13f, 4f, 20f, 11f, 2f); roundRect(4f, 13f, 11f, 20f, 2f); roundRect(13f, 13f, 20f, 20f, 2f) }
        }
    }
    val Star by lazy {
        icon("Star") {
            stroke {
                val pts = (0 until 10).map { i ->
                    val r = if (i % 2 == 0) 9f else 4f
                    val a = -PI / 2 + i * PI / 5
                    (12f + r * cos(a).toFloat()) to (12.6f + r * sin(a).toFloat())
                }
                moveTo(pts[0].first, pts[0].second); pts.drop(1).forEach { lineTo(it.first, it.second) }; close()
            }
        }
    }
    val Globe by lazy {
        icon("Globe") {
            stroke {
                circle(12f, 12f, 9f)
                moveTo(12f, 3f); curveTo(9f, 6f, 9f, 18f, 12f, 21f); moveTo(12f, 3f); curveTo(15f, 6f, 15f, 18f, 12f, 21f)
                line(3.5f, 9f, 20.5f, 9f); line(3.5f, 15f, 20.5f, 15f)
            }
        }
    }
    val Gauge by lazy {
        icon("Gauge") {
            stroke { moveTo(4.2f, 17.5f); arcTo(8.5f, 8.5f, 0f, true, true, 19.8f, 17.5f); line(12f, 14f, 16f, 9.5f) }
            fill { circle(12f, 14f, 1.5f) }
        }
    }
    val Wallpaper by lazy {
        icon("Wallpaper") {
            stroke {
                roundRect(3.5f, 5f, 20.5f, 19f, 2.2f)
                moveTo(3.5f, 16f); lineTo(9f, 11f); lineTo(13f, 14.5f); lineTo(15.5f, 12.5f); lineTo(20.5f, 16.5f)
            }
            fill { circle(15.5f, 8.8f, 1.5f) }
        }
    }
    val Bookmark by lazy {
        icon("Bookmark") { stroke { moveTo(6.5f, 4f); horizontalLineTo(17.5f); verticalLineTo(20.5f); lineTo(12f, 16.5f); lineTo(6.5f, 20.5f); close() } }
    }
    val Hand by lazy {
        icon("Hand") {
            stroke {
                moveTo(8f, 12.5f); verticalLineTo(5.5f); arcToRelative(1.5f, 1.5f, 0f, false, true, 3f, 0f); verticalLineTo(11f)
                moveTo(11f, 10.5f); verticalLineTo(4.5f); arcToRelative(1.5f, 1.5f, 0f, false, true, 3f, 0f); verticalLineTo(11f)
                moveTo(14f, 10.5f); verticalLineTo(6f); arcToRelative(1.5f, 1.5f, 0f, false, true, 3f, 0f); verticalLineTo(14f)
                curveTo(17f, 18f, 14.8f, 20.5f, 11.5f, 20.5f); curveTo(9f, 20.5f, 7.6f, 19.2f, 6.4f, 17.2f)
                lineTo(4.4f, 13.8f); arcToRelative(1.4f, 1.4f, 0f, false, true, 2.3f, -1.6f); lineTo(8f, 14f)
            }
        }
    }

    /** Decorative eight-pointed star (two squares), a classic motif of Islamic geometry. */
    val EightPointStar by lazy {
        icon("EightPointStar") {
            stroke(1.4f) {
                roundRect(6f, 6f, 18f, 18f, 0.4f)
                moveTo(12f, 3.5f); lineTo(20.5f, 12f); lineTo(12f, 20.5f); lineTo(3.5f, 12f); close()
                circle(12f, 12f, 2.4f)
            }
        }
    }

    // Search results: contacts, files and quick answers.
    val Person by lazy {
        icon("Person") {
            stroke {
                circle(12f, 8.5f, 3.6f)
                moveTo(5f, 20f); curveTo(5.6f, 16.2f, 8.4f, 14f, 12f, 14f); curveTo(15.6f, 14f, 18.4f, 16.2f, 19f, 20f)
            }
        }
    }
    val Phone by lazy {
        icon("Phone") {
            stroke {
                moveTo(6.6f, 3.5f); lineTo(9.3f, 3.9f); lineTo(10.4f, 8.1f); lineTo(8.4f, 9.6f)
                curveTo(9.5f, 12f, 11.9f, 14.5f, 14.4f, 15.6f); lineTo(15.9f, 13.6f); lineTo(20.1f, 14.7f); lineTo(20.5f, 17.4f)
                curveTo(20.5f, 19.2f, 19.1f, 20.5f, 17.4f, 20.5f); curveTo(10.3f, 20.1f, 3.9f, 13.7f, 3.5f, 6.6f)
                curveTo(3.5f, 4.9f, 4.8f, 3.5f, 6.6f, 3.5f); close()
            }
        }
    }
    val Message by lazy {
        icon("Message") {
            stroke {
                moveTo(6.5f, 4.5f); horizontalLineTo(17.5f); arcToRelative(2.5f, 2.5f, 0f, false, true, 2.5f, 2.5f); verticalLineTo(13.5f)
                arcToRelative(2.5f, 2.5f, 0f, false, true, -2.5f, 2.5f); horizontalLineTo(11.5f); lineTo(7.5f, 19.8f); verticalLineTo(16f)
                horizontalLineTo(6.5f); arcToRelative(2.5f, 2.5f, 0f, false, true, -2.5f, -2.5f); verticalLineTo(7f)
                arcToRelative(2.5f, 2.5f, 0f, false, true, 2.5f, -2.5f); close()
            }
        }
    }
    val Document by lazy {
        icon("Document") {
            stroke {
                moveTo(7f, 3f); horizontalLineTo(13.5f); lineTo(18.5f, 8f); verticalLineTo(19.5f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, 1.5f); horizontalLineTo(7f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, -1.5f); verticalLineTo(4.5f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, -1.5f); close()
                moveTo(13.5f, 3f); verticalLineTo(8f); horizontalLineTo(18.5f)
                line(8.5f, 12.5f, 15.5f, 12.5f); line(8.5f, 16f, 15.5f, 16f)
            }
        }
    }
    val Calculator by lazy {
        icon("Calculator") {
            stroke { roundRect(5.5f, 3f, 18.5f, 21f, 2f); roundRect(8f, 5.5f, 16f, 9f, 0.8f) }
            fill {
                circle(9f, 12.8f, 1f); circle(12f, 12.8f, 1f); circle(15f, 12.8f, 1f)
                circle(9f, 16.8f, 1f); circle(12f, 16.8f, 1f); circle(15f, 16.8f, 1f)
            }
        }
    }
    val Image by lazy {
        icon("Image") {
            stroke {
                roundRect(3.5f, 5f, 20.5f, 19f, 2f)
                circle(8.5f, 9.5f, 1.6f)
                moveTo(4f, 17f); lineTo(9.5f, 12f); lineTo(13f, 15f); lineTo(15.5f, 12.5f); lineTo(20f, 16.5f)
            }
        }
    }
    val Play by lazy {
        icon("Play") { stroke { circle(12f, 12f, 9f); moveTo(10f, 8.5f); lineTo(15.5f, 12f); lineTo(10f, 15.5f); close() } }
    }
    val Bolt by lazy {
        icon("Bolt") {
            stroke { moveTo(13f, 3f); lineTo(5.5f, 13.5f); horizontalLineTo(11.5f); lineTo(10.5f, 21f); lineTo(18.5f, 10f); horizontalLineTo(12.5f); close() }
        }
    }
    val Copy by lazy {
        icon("Copy") {
            stroke {
                roundRect(8.5f, 8.5f, 19.5f, 19.5f, 2f)
                moveTo(15.5f, 8.5f); verticalLineTo(6f); arcToRelative(1.5f, 1.5f, 0f, false, false, -1.5f, -1.5f); horizontalLineTo(6f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, -1.5f, 1.5f); verticalLineTo(14f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, 1.5f, 1.5f); horizontalLineTo(8.5f)
            }
        }
    }
    val Share by lazy {
        icon("Share") {
            stroke {
                line(12f, 3.5f, 12f, 14.5f); moveTo(8f, 7.5f); lineTo(12f, 3.5f); lineTo(16f, 7.5f)
                moveTo(8.5f, 10.5f); horizontalLineTo(6.5f); arcToRelative(1.5f, 1.5f, 0f, false, false, -1.5f, 1.5f); verticalLineTo(19f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, 1.5f, 1.5f); horizontalLineTo(17.5f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, 1.5f, -1.5f); verticalLineTo(12f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, -1.5f, -1.5f); horizontalLineTo(15.5f)
            }
        }
    }
    val BookmarkFilled by lazy {
        icon("BookmarkFilled") {
            fill { moveTo(6.5f, 4f); horizontalLineTo(17.5f); verticalLineTo(20.5f); lineTo(12f, 16.5f); lineTo(6.5f, 20.5f); close() }
            stroke { moveTo(6.5f, 4f); horizontalLineTo(17.5f); verticalLineTo(20.5f); lineTo(12f, 16.5f); lineTo(6.5f, 20.5f); close() }
        }
    }

    /** Text size: a small and a large letter. */
    val TextSize by lazy {
        icon("TextSize") {
            stroke {
                moveTo(3f, 19f); lineTo(7f, 9.5f); lineTo(11f, 19f); line(4.6f, 15.5f, 9.4f, 15.5f)
                moveTo(11.5f, 19f); lineTo(16.5f, 5f); lineTo(21.5f, 19f); line(13.6f, 14f, 19.4f, 14f)
            }
        }
    }
    val BellOff by lazy {
        icon("BellOff") {
            stroke {
                moveTo(6f, 16.5f); verticalLineTo(11f); arcToRelative(6f, 6f, 0f, false, true, 12f, 0f); verticalLineTo(16.5f)
                lineTo(19.5f, 18f); horizontalLineTo(4.5f); close()
                moveTo(10f, 20.5f); arcToRelative(2f, 2f, 0f, false, false, 4f, 0f)
                line(4f, 4f, 20f, 20f)
            }
        }
    }

    /** Widgets: two small tiles over a wide one, as Smart Tools lays them out. */
    val Widgets by lazy {
        icon("Widgets") {
            stroke { roundRect(3.5f, 3.5f, 10.5f, 10.5f, 2.2f); roundRect(13.5f, 3.5f, 20.5f, 10.5f, 2.2f); roundRect(3.5f, 13.5f, 20.5f, 20.5f, 2.2f) }
        }
    }
    val Battery by lazy {
        icon("Battery") {
            stroke { roundRect(2.5f, 7f, 18.5f, 17f, 2.4f); line(21f, 10.5f, 21f, 13.5f) }
            fill { roundRect(5f, 9.5f, 12f, 14.5f, 0.8f) }
        }
    }

    // NOOR AI.

    /** Send: an arrow rising, as a message leaves. The same in both directions. */
    val Send by lazy { icon("Send") { stroke(2f) { line(12f, 19f, 12f, 5.5f); moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f) } } }

    /** Stop a reply being written. */
    val Stop by lazy { icon("Stop") { fill { roundRect(7f, 7f, 17f, 17f, 2.6f) } } }

    /** Attach a file: a paperclip. */
    val Attach by lazy {
        icon("Attach") {
            stroke {
                moveTo(17.5f, 11.5f); lineTo(11.3f, 17.7f); arcTo(4.2f, 4.2f, 0f, false, true, 5.4f, 11.8f)
                lineTo(12.4f, 4.8f); arcTo(2.9f, 2.9f, 0f, false, true, 16.5f, 8.9f)
                lineTo(9.7f, 15.7f); arcTo(1.5f, 1.5f, 0f, false, true, 7.6f, 13.6f); lineTo(13.8f, 7.4f)
            }
        }
    }

    /** The API key. */
    val Key by lazy {
        icon("Key") {
            stroke { circle(8f, 16f, 3.6f); line(10.6f, 13.4f, 19.5f, 4.5f); line(16.2f, 7.8f, 18.4f, 10f); line(13.9f, 10.1f, 15.6f, 11.8f) }
        }
    }

    /** A fingerprint, for NOOR's lock: open arcs around a core line. */
    val Fingerprint by lazy {
        icon("Fingerprint") {
            stroke {
                moveTo(6.6f, 5.4f); arcTo(9.6f, 9.6f, 0f, false, true, 17.4f, 5.4f)
                moveTo(4.6f, 13.5f); verticalLineTo(12f); arcTo(7.4f, 7.4f, 0f, false, true, 19.4f, 12f); verticalLineTo(14f)
                moveTo(7.8f, 19.2f); verticalLineTo(12f); arcTo(4.2f, 4.2f, 0f, false, true, 16.2f, 12f); verticalLineTo(15f)
                curveTo(16.2f, 16.9f, 15.7f, 18.6f, 14.8f, 20f)
                moveTo(12f, 12f); verticalLineTo(15.2f); curveTo(12f, 17.2f, 11.3f, 19f, 10.2f, 20.5f)
            }
        }
    }

    /** Delete the last digit: a tag pointing back, with a cross. Mirrors in RTL, as the text does. */
    val Backspace by lazy {
        icon("Backspace", autoMirror = true) {
            stroke {
                moveTo(9f, 5.5f); lineTo(19.5f, 5.5f); arcTo(1.5f, 1.5f, 0f, false, true, 21f, 7f); lineTo(21f, 17f)
                arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 18.5f); lineTo(9f, 18.5f); lineTo(3f, 12f); close()
                line(11.8f, 9.6f, 16.6f, 14.4f); line(16.6f, 9.6f, 11.8f, 14.4f)
            }
        }
    }

    /** A new conversation: a page and a pen. */
    val Compose by lazy {
        icon("Compose") {
            stroke {
                moveTo(11f, 4.5f); lineTo(6.5f, 4.5f); arcTo(2f, 2f, 0f, false, false, 4.5f, 6.5f); lineTo(4.5f, 17.5f)
                arcTo(2f, 2f, 0f, false, false, 6.5f, 19.5f); lineTo(17.5f, 19.5f); arcTo(2f, 2f, 0f, false, false, 19.5f, 17.5f); lineTo(19.5f, 13f)
            }
            stroke { moveTo(17.8f, 3.8f); lineTo(20.2f, 6.2f); lineTo(12f, 14.4f); lineTo(8.8f, 15.2f); lineTo(9.6f, 12f); close() }
        }
    }
    val Alarm by lazy {
        icon("Alarm") {
            stroke {
                circle(12f, 13f, 7f)
                moveTo(12f, 9.3f); verticalLineTo(13f); lineTo(14.6f, 14.6f)
                line(3.6f, 6.4f, 6.6f, 3.6f)
                line(20.4f, 6.4f, 17.4f, 3.6f)
                line(7.4f, 18.4f, 5.9f, 20.3f)
                line(16.6f, 18.4f, 18.1f, 20.3f)
            }
        }
    }
    val Sunrise by lazy {
        icon("Sunrise") {
            stroke {
                moveTo(7f, 16.5f); arcTo(5f, 5f, 0f, false, true, 17f, 16.5f)
                line(3f, 16.5f, 21f, 16.5f)
                line(7f, 20f, 17f, 20f)
                line(12f, 5.5f, 12f, 8.2f)
                line(5.3f, 9.4f, 7f, 11.1f)
                line(18.7f, 9.4f, 17f, 11.1f)
            }
        }
    }
    val Briefcase by lazy {
        icon("Briefcase") {
            stroke {
                roundRect(3.5f, 7.5f, 20.5f, 19.5f, 2.2f)
                moveTo(9f, 7.5f); verticalLineTo(5.8f); arcTo(1.3f, 1.3f, 0f, false, true, 10.3f, 4.5f); horizontalLineTo(13.7f)
                arcTo(1.3f, 1.3f, 0f, false, true, 15f, 5.8f); verticalLineTo(7.5f)
                line(3.5f, 12.5f, 20.5f, 12.5f)
                line(12f, 11.3f, 12f, 13.7f)
            }
        }
    }

    // Control Center.

    /** Wi-Fi: three arcs over a dot. */
    val Wifi by lazy {
        icon("Wifi") {
            stroke {
                moveTo(8.6f, 15.1f); arcTo(4.8f, 4.8f, 0f, false, true, 15.4f, 15.1f)
                moveTo(6f, 12.5f); arcTo(8.5f, 8.5f, 0f, false, true, 18f, 12.5f)
                moveTo(3.4f, 9.9f); arcTo(12.2f, 12.2f, 0f, false, true, 20.6f, 9.9f)
            }
            fill { circle(12f, 18.6f, 1.35f) }
        }
    }
    val Bluetooth by lazy {
        icon("Bluetooth") { stroke { moveTo(7f, 7.5f); lineTo(16.5f, 16f); lineTo(12f, 20f); verticalLineTo(4f); lineTo(16.5f, 8f); lineTo(7f, 16.5f) } }
    }
    val Airplane by lazy {
        icon("Airplane") {
            stroke {
                moveTo(10.8f, 9.2f); verticalLineTo(4.4f); arcTo(1.2f, 1.2f, 0f, false, true, 13.2f, 4.4f); verticalLineTo(9.2f)
                lineTo(20.5f, 13.5f); verticalLineTo(15.3f); lineTo(13.2f, 13f); verticalLineTo(17.6f); lineTo(15.5f, 19.3f)
                verticalLineTo(20.8f); lineTo(12f, 19.8f); lineTo(8.5f, 20.8f); verticalLineTo(19.3f); lineTo(10.8f, 17.6f)
                verticalLineTo(13f); lineTo(3.5f, 15.3f); verticalLineTo(13.5f); close()
            }
        }
    }

    /** Mobile data: signal bars rising. */
    val Cellular by lazy {
        icon("Cellular") { stroke(2.4f) { line(5f, 19f, 5f, 16f); line(9.5f, 19f, 9.5f, 13f); line(14f, 19f, 14f, 9.5f); line(18.5f, 19f, 18.5f, 5.5f) } }
    }

    /** The dark theme: a circle, half filled. */
    val DarkTheme by lazy {
        icon("DarkTheme") {
            stroke { circle(12f, 12f, 8.5f) }
            fill { moveTo(12f, 3.5f); arcTo(8.5f, 8.5f, 0f, false, true, 12f, 20.5f); close() }
        }
    }
    val RotationLock by lazy {
        icon("RotationLock") {
            stroke {
                moveTo(14.7f, 4.5f); arcTo(8f, 8f, 0f, true, true, 9.3f, 4.5f)
                moveTo(6.6f, 2.7f); lineTo(9.3f, 4.5f); lineTo(7.3f, 7f)
                roundRect(9f, 11.2f, 15f, 16f, 1.2f)
                moveTo(10.4f, 11.2f); verticalLineTo(9.9f); arcTo(1.6f, 1.6f, 0f, false, true, 13.6f, 9.9f); verticalLineTo(11.2f)
            }
        }
    }
    val BatterySaver by lazy {
        icon("BatterySaver") {
            stroke { roundRect(2.5f, 7f, 18.5f, 17f, 2.4f); line(21f, 10.5f, 21f, 13.5f); line(10.5f, 9.6f, 10.5f, 14.4f); line(8.1f, 12f, 12.9f, 12f) }
        }
    }

    /** Volume: a speaker sounding. */
    val Speaker by lazy {
        icon("Speaker") {
            stroke {
                moveTo(4f, 9.5f); horizontalLineTo(7.5f); lineTo(12f, 5.5f); verticalLineTo(18.5f); lineTo(7.5f, 14.5f); horizontalLineTo(4f); close()
                moveTo(15f, 9f); arcTo(4.2f, 4.2f, 0f, false, true, 15f, 15f)
                moveTo(17.5f, 6.5f); arcTo(7.8f, 7.8f, 0f, false, true, 17.5f, 17.5f)
            }
        }
    }

    // Media transport glyphs are filled, and never mirrored: they name the direction of the tape.

    val PlayFilled by lazy { icon("PlayFilled") { fill { moveTo(8f, 5.2f); lineTo(18.5f, 12f); lineTo(8f, 18.8f); close() } } }
    val Pause by lazy { icon("Pause") { fill { roundRect(7f, 5.5f, 10.5f, 18.5f, 1.2f); roundRect(13.5f, 5.5f, 17f, 18.5f, 1.2f) } } }
    val SkipNext by lazy {
        icon("SkipNext") { fill { moveTo(3.5f, 6.5f); lineTo(11.5f, 12f); lineTo(3.5f, 17.5f); close(); moveTo(12f, 6.5f); lineTo(20f, 12f); lineTo(12f, 17.5f); close() } }
    }
    val SkipPrevious by lazy {
        icon("SkipPrevious") { fill { moveTo(20.5f, 6.5f); lineTo(12.5f, 12f); lineTo(20.5f, 17.5f); close(); moveTo(12f, 6.5f); lineTo(4f, 12f); lineTo(12f, 17.5f); close() } }
    }
    val Music by lazy {
        icon("Music") {
            stroke { moveTo(9.5f, 17f); verticalLineTo(5.6f); lineTo(19f, 3.8f); verticalLineTo(15.5f) }
            fill { circle(7.3f, 17.2f, 2.3f); circle(16.8f, 15.7f, 2.3f) }
        }
    }

    /** Opens a page of Android's, outside NOOR. */
    val ArrowUpRight by lazy {
        icon("ArrowUpRight", autoMirror = true) { stroke(2f) { line(7f, 17f, 17f, 7f); moveTo(9f, 7f); lineTo(17f, 7f); lineTo(17f, 15f) } }
    }

    /** The Control Center: two switches. */
    val Toggles by lazy {
        icon("Toggles") {
            stroke { roundRect(3.5f, 5f, 20.5f, 11f, 3f); roundRect(3.5f, 13f, 20.5f, 19f, 3f) }
            fill { circle(6.6f, 8f, 1.6f); circle(17.4f, 16f, 1.6f) }
        }
    }

    // NOOR's spaces.

    /** Driving mode and the car's own app: a car seen from the front, its lights and wheels. */
    val Car by lazy {
        icon("Car") {
            stroke {
                moveTo(5f, 11f); lineTo(6.6f, 6.4f); arcTo(1.6f, 1.6f, 0f, false, true, 8.1f, 5.3f); horizontalLineTo(15.9f)
                arcTo(1.6f, 1.6f, 0f, false, true, 17.4f, 6.4f); lineTo(19f, 11f)
                roundRect(3.5f, 11f, 20.5f, 17f, 2f)
                line(6.5f, 17f, 6.5f, 19f)
                line(17.5f, 17f, 17.5f, 19f)
            }
            fill { circle(7.3f, 14f, 1.2f); circle(16.7f, 14f, 1.2f) }
        }
    }

    /** Navigation: the arrow a map follows. */
    val Navigation by lazy {
        icon("Navigation") {
            stroke { moveTo(12f, 3.5f); lineTo(19f, 20f); lineTo(12f, 16.2f); lineTo(5f, 20f); close() }
        }
    }

    /** Tasks: two ticked lines and an open one. Mirrored in right-to-left, so the ticks lead. */
    val Checklist by lazy {
        icon("Checklist", autoMirror = true) {
            stroke {
                moveTo(3.6f, 6.4f); lineTo(5.2f, 8f); lineTo(8.2f, 4.8f)
                line(11.5f, 6.5f, 20.5f, 6.5f)
                moveTo(3.6f, 12f); lineTo(5.2f, 13.6f); lineTo(8.2f, 10.4f)
                line(11.5f, 12f, 20.5f, 12f)
                circle(5.9f, 17.8f, 2f)
                line(11.5f, 17.8f, 20.5f, 17.8f)
            }
        }
    }
}

private class IconScope(private val builder: ImageVector.Builder) {
    fun stroke(width: Float = 1.75f, block: PathBuilder.() -> Unit) {
        builder.path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    fun fill(block: PathBuilder.() -> Unit) {
        builder.path(fill = SolidColor(Color.Black), pathBuilder = block)
    }
}

private fun icon(name: String, autoMirror: Boolean = false, block: IconScope.() -> Unit): ImageVector {
    val builder = ImageVector.Builder(
        name = "Noor.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    )
    IconScope(builder).block()
    return builder.build()
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, true, true, 2 * r, 0f)
    arcToRelative(r, r, 0f, true, true, -2 * r, 0f)
    close()
}

private fun PathBuilder.line(x1: Float, y1: Float, x2: Float, y2: Float) {
    moveTo(x1, y1)
    lineTo(x2, y2)
}

private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
    moveTo(l + rad, t)
    lineTo(r - rad, t)
    arcTo(rad, rad, 0f, false, true, r, t + rad)
    lineTo(r, b - rad)
    arcTo(rad, rad, 0f, false, true, r - rad, b)
    lineTo(l + rad, b)
    arcTo(rad, rad, 0f, false, true, l, b - rad)
    lineTo(l, t + rad)
    arcTo(rad, rad, 0f, false, true, l + rad, t)
    close()
}

/** Polygonal gear: flat-topped teeth, round joins soften it at icon size. */
private fun PathBuilder.gear(cx: Float, cy: Float, outer: Float, inner: Float, teeth: Int) {
    val step = 2 * PI / teeth
    var first = true
    for (i in 0 until teeth) {
        val base = i * step
        val angles = listOf(base - step * 0.17 to outer, base + step * 0.17 to outer, base + step * 0.33 to inner, base + step * 0.67 to inner)
        for ((a, r) in angles) {
            val x = cx + r * cos(a).toFloat()
            val y = cy + r * sin(a).toFloat()
            if (first) { moveTo(x, y); first = false } else lineTo(x, y)
        }
    }
    close()
}
