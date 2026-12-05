package com.noor.launcher.core.data.performance

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationStartInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** How NOOR was started, as Android names it. */
enum class StartKind {
    /** Its process was not running (after a restart of the phone, or after Android reclaimed it). */
    COLD,

    /** The process was running, but the home screen had to be created again. */
    WARM,

    /** The home screen was already there and only came back to the front. */
    HOT,
}

/**
 * One start of NOOR, as Android itself measured it on this phone. Times count from the moment
 * Android received the request to open NOOR.
 */
data class StartupRecord(
    val kind: StartKind,
    /** Until NOOR's first frame was on the screen. */
    val firstFrameMillis: Long,
    /** Until the home was complete (pages, dock and apps read); null when Android didn't record it. */
    val fullyDrawnMillis: Long?,
    /** When the start began, on Android's clock: orders the records, means nothing on its own. */
    val launchNanos: Long = 0,
)

/** The latest start of each kind; all null before Android has recorded one. */
data class StartupSummary(
    /** Whether Android keeps start records on this phone (Android 15 and later). */
    val supported: Boolean,
    val cold: StartupRecord? = null,
    val warm: StartupRecord? = null,
    val hot: StartupRecord? = null,
) {
    val measured: Boolean get() = cold != null || warm != null || hot != null
}

/** Android's own record of NOOR's starts. NOOR measures nothing itself and sends none of it anywhere. */
interface StartupHistory {
    fun summary(): StartupSummary
}

@Singleton
class AndroidStartupHistory @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : StartupHistory {
    override fun summary(): StartupSummary {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return StartupSummary(supported = false)
        return summarize(records(), supported = true)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun records(): List<StartupRecord> {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        // A system that refuses (or a vendor build that throws) leaves the page saying "not measured".
        val starts = runCatching { manager.getHistoricalProcessStartReasons(MAX_RECORDS) }.getOrNull().orEmpty()
        return starts.mapNotNull { startupRecordOf(it.startType, it.startupTimestamps) }
    }

    private companion object {
        const val MAX_RECORDS = 20
    }
}

/**
 * NOOR's record of one of Android's: the time to the first frame and to the complete home, from
 * the launch request. A start that drew no frame (an alarm or a widget update that started the
 * process in the background) is not a start the user waited for, and is left out, as are records
 * whose times don't add up: NOOR shows no number it can't stand behind.
 *
 * The constants are inlined when compiled, so this runs on any Android version; it only ever
 * receives Android 15's records.
 */
@SuppressLint("InlinedApi")
internal fun startupRecordOf(startType: Int, timestampsNanos: Map<Int, Long>): StartupRecord? {
    val kind = when (startType) {
        ApplicationStartInfo.START_TYPE_COLD -> StartKind.COLD
        ApplicationStartInfo.START_TYPE_WARM -> StartKind.WARM
        ApplicationStartInfo.START_TYPE_HOT -> StartKind.HOT
        else -> return null
    }
    val launch = timestampsNanos[ApplicationStartInfo.START_TIMESTAMP_LAUNCH] ?: return null
    val firstFrame = timestampsNanos[ApplicationStartInfo.START_TIMESTAMP_FIRST_FRAME]?.minus(launch) ?: return null
    if (firstFrame !in NANOS_PER_MILLI..MAX_PLAUSIBLE_NANOS) return null
    val fullyDrawn = timestampsNanos[ApplicationStartInfo.START_TIMESTAMP_FULLY_DRAWN]?.minus(launch)?.takeIf { it >= firstFrame }
    return StartupRecord(
        kind = kind,
        firstFrameMillis = firstFrame / NANOS_PER_MILLI,
        fullyDrawnMillis = fullyDrawn?.div(NANOS_PER_MILLI),
        launchNanos = launch,
    )
}

/** The newest record of each kind, whatever order Android lists them in. */
internal fun summarize(records: List<StartupRecord>, supported: Boolean): StartupSummary {
    val newest = records.sortedByDescending { it.launchNanos }
    return StartupSummary(
        supported = supported,
        cold = newest.firstOrNull { it.kind == StartKind.COLD },
        warm = newest.firstOrNull { it.kind == StartKind.WARM },
        hot = newest.firstOrNull { it.kind == StartKind.HOT },
    )
}

private const val NANOS_PER_MILLI = 1_000_000L

/** A minute: a "start" longer than that is a record gone wrong, not a start anyone waited through. */
private const val MAX_PLAUSIBLE_NANOS = 60_000L * NANOS_PER_MILLI
