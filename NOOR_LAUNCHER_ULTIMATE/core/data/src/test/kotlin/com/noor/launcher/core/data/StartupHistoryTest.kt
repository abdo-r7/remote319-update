package com.noor.launcher.core.data

import android.app.ApplicationStartInfo.START_TIMESTAMP_FIRST_FRAME
import android.app.ApplicationStartInfo.START_TIMESTAMP_FULLY_DRAWN
import android.app.ApplicationStartInfo.START_TIMESTAMP_LAUNCH
import android.app.ApplicationStartInfo.START_TYPE_COLD
import android.app.ApplicationStartInfo.START_TYPE_HOT
import android.app.ApplicationStartInfo.START_TYPE_UNSET
import android.app.ApplicationStartInfo.START_TYPE_WARM
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.performance.StartKind
import com.noor.launcher.core.data.performance.StartupRecord
import com.noor.launcher.core.data.performance.startupRecordOf
import com.noor.launcher.core.data.performance.summarize
import org.junit.Test

/**
 * The Performance page shows only what Android itself measured on the phone: the time from the
 * request to open NOOR to its first frame, and to the complete home. Nothing NOOR guesses.
 */
class StartupHistoryTest {
    private val boot = 9_000_000_000_000L

    private fun ms(value: Long) = value * 1_000_000L

    @Test
    fun `a start is timed from the request to the first frame and to the complete home`() {
        val record = startupRecordOf(
            START_TYPE_COLD,
            mapOf(START_TIMESTAMP_LAUNCH to boot, START_TIMESTAMP_FIRST_FRAME to boot + ms(412), START_TIMESTAMP_FULLY_DRAWN to boot + ms(655)),
        )
        assertThat(record).isEqualTo(StartupRecord(StartKind.COLD, firstFrameMillis = 412, fullyDrawnMillis = 655, launchNanos = boot))
    }

    @Test
    fun `a start that drew nothing, or of no known kind, is not a start anyone waited for`() {
        // An alarm or a widget update can start NOOR's process with no screen at all.
        assertThat(startupRecordOf(START_TYPE_COLD, mapOf(START_TIMESTAMP_LAUNCH to boot))).isNull()
        assertThat(startupRecordOf(START_TYPE_UNSET, mapOf(START_TIMESTAMP_LAUNCH to boot, START_TIMESTAMP_FIRST_FRAME to boot + ms(80)))).isNull()
        assertThat(startupRecordOf(START_TYPE_HOT, mapOf(START_TIMESTAMP_FIRST_FRAME to boot + ms(80)))).isNull()
    }

    @Test
    fun `times that don't add up are left out rather than shown`() {
        // A complete home before the first frame: the first frame stands, the other is dropped.
        val record = startupRecordOf(
            START_TYPE_WARM,
            mapOf(START_TIMESTAMP_LAUNCH to boot, START_TIMESTAMP_FIRST_FRAME to boot + ms(200), START_TIMESTAMP_FULLY_DRAWN to boot + ms(150)),
        )
        assertThat(record?.firstFrameMillis).isEqualTo(200)
        assertThat(record?.fullyDrawnMillis).isNull()
        // No time at all, a frame before the request, or more than a minute: not a real start.
        assertThat(startupRecordOf(START_TYPE_HOT, mapOf(START_TIMESTAMP_LAUNCH to boot, START_TIMESTAMP_FIRST_FRAME to boot))).isNull()
        assertThat(startupRecordOf(START_TYPE_HOT, mapOf(START_TIMESTAMP_LAUNCH to boot, START_TIMESTAMP_FIRST_FRAME to boot - ms(5)))).isNull()
        assertThat(startupRecordOf(START_TYPE_COLD, mapOf(START_TIMESTAMP_LAUNCH to boot, START_TIMESTAMP_FIRST_FRAME to boot + ms(61_000)))).isNull()
    }

    @Test
    fun `the page shows the newest start of each kind, whatever order Android lists them in`() {
        val oldCold = StartupRecord(StartKind.COLD, 900, 1_200, launchNanos = boot)
        val newCold = StartupRecord(StartKind.COLD, 430, 640, launchNanos = boot + ms(60_000))
        val hot = StartupRecord(StartKind.HOT, 70, null, launchNanos = boot + ms(90_000))
        val summary = summarize(listOf(oldCold, hot, newCold), supported = true)
        assertThat(summary.cold).isEqualTo(newCold)
        assertThat(summary.hot).isEqualTo(hot)
        assertThat(summary.warm).isNull()
        assertThat(summary.measured).isTrue()

        val none = summarize(emptyList(), supported = true)
        assertThat(none.measured).isFalse()
        assertThat(none.supported).isTrue()
    }
}
