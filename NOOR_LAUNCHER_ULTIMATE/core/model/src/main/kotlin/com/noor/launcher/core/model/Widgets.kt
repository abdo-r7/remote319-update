package com.noor.launcher.core.model

/**
 * The sizes of a widget in Smart Tools. Every widget is one of these, so the stack keeps one
 * rhythm whatever app made the widget:
 *
 * * [SMALL]: a square half as wide as the stack; two sit side by side.
 * * [SLIM]: the full width, half as tall as a small one. Only for apps' one-row widgets (a
 *   search bar, a music strip), which Android has and iOS does not.
 * * [MEDIUM]: the full width, as tall as a small one.
 * * [LARGE]: the full width, as tall as two small ones and the gap between them.
 */
enum class WidgetSize { SMALL, SLIM, MEDIUM, LARGE }

/**
 * NOOR's own widgets, drawn by NOOR from what is on the phone. [id] is what is stored; [sizes]
 * the sizes each one is designed for, smallest first.
 *
 * Not here on purpose: weather. NOOR has no weather source and shows no made-up forecast; a
 * weather app's own widget can be added.
 */
enum class NoorWidgetKind(val id: String, val sizes: List<WidgetSize>) {
    PRAYER("prayer", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM, WidgetSize.LARGE)),
    CLOCK("clock", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM)),
    QURAN("quran", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM, WidgetSize.LARGE)),
    CALENDAR("calendar", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM, WidgetSize.LARGE)),
    BATTERY("battery", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM)),
    TASBIH("tasbih", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM)),

    /** NOOR AI: opens the assistant, or asks it one of a few suggestions (brief: "AI Widget"). */
    AI("ai", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM)),

    /** The open tasks; a tap on a task's circle ticks it off (brief: "Tasks Widget"). */
    TASKS("tasks", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM, WidgetSize.LARGE)),

    /** What plays, with its buttons, from Android's media sessions (brief: "Music Widget"). */
    MUSIC("music", listOf(WidgetSize.SMALL, WidgetSize.MEDIUM)),
    ;

    companion object {
        fun fromId(id: String): NoorWidgetKind? = entries.firstOrNull { it.id == id }
    }
}

/** One widget in Smart Tools, in the order the user arranged them. */
sealed interface SmartWidget {
    /** The stored row; stable while the widget exists. */
    val id: Long
    val size: WidgetSize

    data class Noor(override val id: Long, val kind: NoorWidgetKind, override val size: WidgetSize) : SmartWidget

    /**
     * A widget of another app, hosted through Android's AppWidgetHost. [provider] is the
     * flattened component of its AppWidgetProvider; [userSerial] the profile it belongs to.
     */
    data class App(
        override val id: Long,
        val appWidgetId: Int,
        val provider: String,
        val userSerial: Long,
        override val size: WidgetSize,
    ) : SmartWidget
}

/** How Smart Tools lays its widgets out: small ones pair up side by side, the rest take a row. */
object SmartToolsLayout {
    /** The widgets row by row. A small widget with no small one after it keeps its half of the row. */
    fun rows(widgets: List<SmartWidget>): List<List<SmartWidget>> {
        val rows = mutableListOf<List<SmartWidget>>()
        var i = 0
        while (i < widgets.size) {
            val first = widgets[i]
            val second = widgets.getOrNull(i + 1)
            if (first.size == WidgetSize.SMALL && second?.size == WidgetSize.SMALL) {
                rows += listOf(first, second)
                i += 2
            } else {
                rows += listOf(first)
                i += 1
            }
        }
        return rows
    }

    /** The stack seen on a first run: prayer, time and battery, the Quran, the tasbih and the date. */
    val defaults: List<Pair<NoorWidgetKind, WidgetSize>> = listOf(
        NoorWidgetKind.PRAYER to WidgetSize.MEDIUM,
        NoorWidgetKind.CLOCK to WidgetSize.SMALL,
        NoorWidgetKind.BATTERY to WidgetSize.SMALL,
        NoorWidgetKind.QURAN to WidgetSize.MEDIUM,
        NoorWidgetKind.TASBIH to WidgetSize.SMALL,
        NoorWidgetKind.CALENDAR to WidgetSize.SMALL,
    )
}

/**
 * The size of each [WidgetSize] in dp for a stack [width] wide with [gap] between widgets.
 * A small widget is square.
 */
data class WidgetFrame(val width: Float, val gap: Float) {
    val small: Float get() = (width - gap) / 2

    fun widthOf(size: WidgetSize): Float = if (size == WidgetSize.SMALL) small else width

    fun heightOf(size: WidgetSize): Float = when (size) {
        WidgetSize.SMALL, WidgetSize.MEDIUM -> small
        WidgetSize.SLIM -> (small - gap) / 2
        WidgetSize.LARGE -> small * 2 + gap
    }

    companion object {
        /** NOOR's stack: the screen less 16 dp each side, 16 dp between widgets. */
        fun forScreen(screenWidthDp: Float): WidgetFrame = WidgetFrame(width = screenWidthDp - 32f, gap = 16f)
    }
}

/**
 * What an app says about its widget's size (AppWidgetProviderInfo), in dp. [resizeMinWidth] and
 * [resizeMinHeight] are how small it may be made when it can be resized that way (0 = not said);
 * [targetColumns] and [targetRows] the cells it asks for on Android 12 and later (0 = not said).
 */
data class AppWidgetSpec(
    val minWidth: Float,
    val minHeight: Float,
    val resizeMinWidth: Float = 0f,
    val resizeMinHeight: Float = 0f,
    val resizesHorizontally: Boolean = false,
    val resizesVertically: Boolean = false,
    val targetColumns: Int = 0,
    val targetRows: Int = 0,
) {
    private fun leastWidth(): Float = if (resizesHorizontally && resizeMinWidth > 0f) minOf(resizeMinWidth, minWidth) else minWidth
    private fun leastHeight(): Float = if (resizesVertically && resizeMinHeight > 0f) minOf(resizeMinHeight, minHeight) else minHeight

    /**
     * The sizes this widget fits in [frame], smallest first. A widget bigger than every size
     * still gets the largest, where Android lays it out as well as it can.
     */
    fun sizesIn(frame: WidgetFrame): List<WidgetSize> {
        val fitting = WidgetSize.entries.filter { size ->
            frame.widthOf(size) + TOLERANCE >= leastWidth() && frame.heightOf(size) + TOLERANCE >= leastHeight()
        }
        return fitting.ifEmpty { listOf(WidgetSize.LARGE) }
    }

    /** The size a new widget starts at: the one its app asks for where it says, else the first that fits. */
    fun defaultSizeIn(frame: WidgetFrame): WidgetSize {
        val sizes = sizesIn(frame)
        val asked = when {
            targetColumns <= 0 || targetRows <= 0 -> null
            targetRows >= 3 -> WidgetSize.LARGE
            targetColumns <= 2 -> WidgetSize.SMALL
            targetRows == 1 -> WidgetSize.SLIM
            else -> WidgetSize.MEDIUM
        }
        return asked?.takeIf { it in sizes } ?: sizes.first()
    }

    private companion object {
        /** Apps round their sizes to Android's old cell formula (70 × n − 30 dp); allow a little. */
        const val TOLERANCE = 2f
    }
}
