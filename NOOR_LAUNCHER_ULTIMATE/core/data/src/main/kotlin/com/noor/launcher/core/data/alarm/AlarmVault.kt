package com.noor.launcher.core.data.alarm

import android.content.Context
import android.os.UserManager
import androidx.core.util.AtomicFile
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.NumeralStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the user has unlocked the phone since it started, so the encrypted storage can be read. */
object DirectBoot {
    fun isUnlocked(context: Context): Boolean = context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
}

/**
 * What NOOR has armed, kept in device-protected storage: the one place Android lets an app read
 * after a restart before the phone is unlocked. A phone that restarts at night to update is
 * still locked at Fajr, so the alarms are set again from here, and ring.
 *
 * It holds only what ringing needs (times, the chosen sound, how to stop it, the numerals to
 * show). NOOR's settings stay in the encrypted storage that opens with the first unlock.
 */
@Singleton
class AlarmVault @Inject constructor(@param:ApplicationContext context: Context) {
    private val file = AtomicFile(File(context.createDeviceProtectedStorageContext().noBackupFilesDir, PATH))
    private val lock = Any()

    data class State(
        /** Per alarm, its next planned rings, soonest first: the first is armed. */
        val upcoming: Map<AlarmKind, List<RingSpec>> = emptyMap(),
        /** Snoozes and the Fajr wake check, armed as they happen. */
        val pending: List<RingSpec> = emptyList(),
        val numerals: NumeralStyle = NumeralStyle.WESTERN,
        /** Null follows the phone's 12/24-hour setting. */
        val use24HourClock: Boolean? = null,
        /**
         * Per slot, the time of the last alarm already handled, so one delivered twice (by Android
         * and again by the catch-up after an update) rings once.
         */
        val handled: Map<AlarmSlot, Long> = emptyMap(),
    )

    fun read(): State = synchronized(lock) { load() }

    /** Reads, changes and writes in one step; returns what was written. */
    fun update(transform: (State) -> State): State = synchronized(lock) {
        val next = transform(load())
        save(next)
        next
    }

    private fun load(): State {
        val text = try {
            file.readFully().toString(Charsets.UTF_8)
        } catch (e: IOException) {
            return State()
        }
        return runCatching { parse(text) }.getOrDefault(State())
    }

    private fun save(state: State) {
        file.baseFile.parentFile?.mkdirs()
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            return
        }
        try {
            out.write(serialize(state).toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
        }
    }

    private fun serialize(state: State): String = JSONObject().apply {
        put(VERSION, CURRENT)
        put(NUMERALS, state.numerals.name)
        state.use24HourClock?.let { put(CLOCK_24, it) }
        put(UPCOMING, JSONObject().apply { state.upcoming.forEach { (kind, specs) -> put(kind.name, specs.toJson()) } })
        put(PENDING, state.pending.toJson())
        put(HANDLED, JSONObject().apply { state.handled.forEach { (slot, at) -> put(slot.name, at) } })
    }.toString()

    private fun parse(text: String): State {
        val o = JSONObject(text)
        if (o.optInt(VERSION) != CURRENT) return State()
        val upcoming = o.optJSONObject(UPCOMING)
        return State(
            upcoming = AlarmKind.entries.associateWith { kind -> upcoming?.optJSONArray(kind.name).toSpecs() }.filterValues { it.isNotEmpty() },
            pending = o.optJSONArray(PENDING).toSpecs(),
            numerals = runCatching { NumeralStyle.valueOf(o.getString(NUMERALS)) }.getOrDefault(NumeralStyle.WESTERN),
            use24HourClock = if (o.has(CLOCK_24)) o.getBoolean(CLOCK_24) else null,
            handled = o.optJSONObject(HANDLED)?.let { h ->
                AlarmSlot.entries.filter { h.has(it.name) }.associateWith { h.getLong(it.name) }
            }.orEmpty(),
        )
    }

    private fun List<RingSpec>.toJson(): JSONArray = JSONArray().also { array -> forEach { array.put(JSONObject(it.toJson())) } }

    private fun JSONArray?.toSpecs(): List<RingSpec> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { RingSpec.fromJson(optJSONObject(it)?.toString()) }
    }

    private companion object {
        const val PATH = "alarms/armed.json"
        const val VERSION = "v"
        const val CURRENT = 1
        const val NUMERALS = "numerals"
        const val CLOCK_24 = "clock24"
        const val UPCOMING = "upcoming"
        const val PENDING = "pending"
        const val HANDLED = "handled"
    }
}
