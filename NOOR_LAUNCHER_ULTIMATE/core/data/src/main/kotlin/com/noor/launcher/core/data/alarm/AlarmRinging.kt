package com.noor.launcher.core.data.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The alarm ringing now, shared by the ring service that plays it, the ring screen that shows it
 * and the notification buttons that stop it. Only the service rings; the others ask it through
 * [snooze] and [dismiss].
 */
@Singleton
class AlarmRinging @Inject constructor() {
    sealed interface State {
        data object Idle : State

        /** [startedAt]: when it began ringing (epoch ms), so the screen can say how long. */
        data class Ringing(val spec: RingSpec, val startedAt: Long) : State

        /** It stopped: the ring screen shows what comes after (the dhikr of waking, the snooze time). */
        data class Ended(val spec: RingSpec, val ending: Ending, val snoozedUntil: Long? = null) : State
    }

    enum class Ending {
        /** Snoozed by the user. */
        SNOOZED,

        /** Stopped by the user. */
        DISMISSED,

        /** Ten minutes without an answer: snoozed by itself when it could, silenced otherwise. */
        TIMED_OUT,

        /** Another alarm came while it rang and took its place. */
        REPLACED,
    }

    /** What the ring service does when asked. */
    interface Controller {
        fun snooze()
        fun dismiss()
    }

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()

    @Volatile private var controller: Controller? = null

    fun started(spec: RingSpec, startedAt: Long, controller: Controller) {
        this.controller = controller
        mutableState.value = State.Ringing(spec, startedAt)
    }

    fun ended(spec: RingSpec, ending: Ending, snoozedUntil: Long? = null) {
        controller = null
        mutableState.value = State.Ended(spec, ending, snoozedUntil)
    }

    /** The ring screen closed after the alarm ended: nothing is left to show. */
    fun clear() {
        if (mutableState.value is State.Ended) mutableState.value = State.Idle
    }

    /** False when nothing rings (the screen or the button came too late). */
    fun snooze(): Boolean = controller?.let { it.snooze(); true } ?: false

    fun dismiss(): Boolean = controller?.let { it.dismiss(); true } ?: false
}
