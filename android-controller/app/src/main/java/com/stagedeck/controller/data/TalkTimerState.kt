package com.stagedeck.controller.data

import kotlin.math.abs

enum class TimerUrgency {
    NORMAL,
    WARNING_AMBER,
    OVERTIME_RED,
}

data class TalkTimerState(
    val targetDurationMinutes: Int? = null, // null = elapsed count-up mode
    val elapsedSeconds: Long = 0L,
    val isRunning: Boolean = false,
    val autoStartOnNext: Boolean = true,
) {
    val isCountdownMode: Boolean
        get() = targetDurationMinutes != null && targetDurationMinutes > 0

    val targetSeconds: Long
        get() = (targetDurationMinutes ?: 0).toLong() * 60L

    val remainingSeconds: Long
        get() = targetSeconds - elapsedSeconds

    val urgency: TimerUrgency
        get() {
            if (!isCountdownMode) return TimerUrgency.NORMAL
            return when {
                remainingSeconds <= 0L -> TimerUrgency.OVERTIME_RED
                remainingSeconds < 120L -> TimerUrgency.WARNING_AMBER
                else -> TimerUrgency.NORMAL
            }
        }

    fun formattedReadout(): String {
        val displaySeconds = if (isCountdownMode) remainingSeconds else elapsedSeconds
        val sign = if (displaySeconds < 0L) "-" else ""
        val absSec = abs(displaySeconds)
        val mins = absSec / 60L
        val secs = absSec % 60L
        return "%s%02d:%02d".format(sign, mins, secs)
    }
}

object TalkTimerReducer {
    fun start(state: TalkTimerState): TalkTimerState = state.copy(isRunning = true)

    fun pause(state: TalkTimerState): TalkTimerState = state.copy(isRunning = false)

    fun reset(state: TalkTimerState): TalkTimerState = state.copy(
        elapsedSeconds = 0L,
        isRunning = false,
    )

    fun tick(state: TalkTimerState, deltaSeconds: Long = 1L): TalkTimerState {
        if (!state.isRunning || deltaSeconds <= 0L) return state
        return state.copy(elapsedSeconds = state.elapsedSeconds + deltaSeconds)
    }

    fun onNextSlidePressed(state: TalkTimerState): TalkTimerState {
        return if (state.autoStartOnNext && !state.isRunning && state.elapsedSeconds == 0L) {
            state.copy(isRunning = true)
        } else {
            state
        }
    }
}
