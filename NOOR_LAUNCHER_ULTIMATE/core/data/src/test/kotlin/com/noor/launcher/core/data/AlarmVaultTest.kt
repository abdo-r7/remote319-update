package com.noor.launcher.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.alarm.AlarmSlot
import com.noor.launcher.core.data.alarm.AlarmVault
import com.noor.launcher.core.data.alarm.RingPurpose
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.data.alarm.SnoozeBlock
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.NumeralStyle
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** What an armed alarm carries, and the vault that keeps it through a restart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmVaultTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    private val fajr = RingSpec(
        kind = AlarmKind.FAJR,
        purpose = RingPurpose.ALARM,
        at = 1_796_000_000_000,
        plannedAt = 1_796_000_000_000,
        day = 20_791,
        zone = "Africa/Cairo",
        prayerTime = 1_796_000_000_000,
        sunrise = 1_796_005_100_000,
        snoozeDeadline = 1_796_004_200_000,
        snoozeMinutes = 5,
        maxSnoozes = 2,
        challenge = AlarmChallenge.MATH,
        soundUri = "content://media/internal/audio/media/42",
        vibrate = false,
        riseSeconds = 60,
        wakeCheckMinutes = 5,
    )

    @After
    fun tearDown() {
        File(context.createDeviceProtectedStorageContext().noBackupFilesDir, "alarms").deleteRecursively()
    }

    @Test
    fun `a ring survives the trip through its intent whole`() {
        assertThat(RingSpec.fromJson(fajr.toJson())).isEqualTo(fajr)
        val bare = fajr.copy(prayerTime = null, sunrise = null, snoozeDeadline = null, soundUri = null)
        assertThat(RingSpec.fromJson(bare.toJson())).isEqualTo(bare)
    }

    @Test
    fun `anything incomplete is not a ring`() {
        assertThat(RingSpec.fromJson(null)).isNull()
        assertThat(RingSpec.fromJson("")).isNull()
        assertThat(RingSpec.fromJson("{\"kind\":\"FAJR\"}")).isNull()
        assertThat(RingSpec.fromJson("{\"kind\":\"SUNSET\",\"purpose\":\"ALARM\"}")).isNull()
        assertThat(RingSpec.fromJson("not json")).isNull()
    }

    @Test
    fun `a snooze counts itself and keeps the planned ring`() {
        val snoozed = fajr.snoozed(fajr.at + 60_000)
        assertThat(snoozed.purpose).isEqualTo(RingPurpose.SNOOZE)
        assertThat(snoozed.at).isEqualTo(fajr.at + 6 * 60_000)
        assertThat(snoozed.plannedAt).isEqualTo(fajr.plannedAt)
        assertThat(snoozed.snoozesUsed).isEqualTo(1)
        assertThat(snoozed.snoozed(snoozed.at).snoozeBlock(snoozed.at)).isEqualTo(SnoozeBlock.NONE_LEFT)
    }

    @Test
    fun `snoozing stops before the deadline and when none are left`() {
        assertThat(fajr.snoozeBlock(fajr.at)).isNull()
        // Five minutes from here would end past the deadline.
        assertThat(fajr.snoozeBlock(checkNotNull(fajr.snoozeDeadline) - 4 * 60_000)).isEqualTo(SnoozeBlock.DEADLINE)
        assertThat(fajr.copy(maxSnoozes = 0).snoozeBlock(fajr.at)).isEqualTo(SnoozeBlock.NONE_LEFT)
        // A try-out from settings may always be snoozed: it only stops.
        assertThat(fajr.copy(purpose = RingPurpose.PREVIEW, maxSnoozes = 0).snoozeBlock(fajr.at)).isNull()
    }

    @Test
    fun `the vault keeps what is armed in device-protected storage`() {
        val wake = fajr.copy(purpose = RingPurpose.WAKE_PROMPT, at = fajr.at + 300_000)
        AlarmVault(context).update {
            it.copy(
                upcoming = mapOf(AlarmKind.FAJR to listOf(fajr, fajr.copy(at = fajr.at + 86_400_000))),
                pending = listOf(wake),
                numerals = NumeralStyle.EASTERN_ARABIC,
                use24HourClock = true,
                handled = mapOf(AlarmSlot.RING_WORK to 1_795_000_000_000),
            )
        }
        // A fresh vault, as after a restart: read from the file.
        val read = AlarmVault(context).read()
        assertThat(read.upcoming.getValue(AlarmKind.FAJR)).containsExactly(fajr, fajr.copy(at = fajr.at + 86_400_000)).inOrder()
        assertThat(read.pending).containsExactly(wake)
        assertThat(read.numerals).isEqualTo(NumeralStyle.EASTERN_ARABIC)
        assertThat(read.use24HourClock).isTrue()
        assertThat(read.handled).containsExactly(AlarmSlot.RING_WORK, 1_795_000_000_000)
        assertThat(File(context.createDeviceProtectedStorageContext().noBackupFilesDir, "alarms/armed.json").exists()).isTrue()
    }

    @Test
    fun `an unreadable vault is empty, not a crash`() {
        val file = File(context.createDeviceProtectedStorageContext().noBackupFilesDir, "alarms/armed.json")
        file.parentFile?.mkdirs()
        file.writeText("{ broken")
        assertThat(AlarmVault(context).read()).isEqualTo(AlarmVault.State())
    }
}
