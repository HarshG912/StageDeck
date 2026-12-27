package com.stagedeck.controller.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TalkTimerStateTest {
    @Test
    fun `countdown transitions through normal, amber warning, and red overtime`() {
        var timer = TalkTimerState(targetDurationMinutes = 5, elapsedSeconds = 0L, isRunning = true)
        assertEquals("05:00", timer.formattedReadout())
        assertEquals(TimerUrgency.NORMAL, timer.urgency)

        // Advance to 1m 59s remaining (181s elapsed of 300s)
        timer = TalkTimerReducer.tick(timer, 181L)
        assertEquals("01:59", timer.formattedReadout())
        assertEquals(TimerUrgency.WARNING_AMBER, timer.urgency)

        // Advance past 5m into overtime (-00:15)
        timer = TalkTimerReducer.tick(timer, 134L)
        assertEquals("-00:15", timer.formattedReadout())
        assertEquals(TimerUrgency.OVERTIME_RED, timer.urgency)
    }

    @Test
    fun `count-up mode formats elapsed time cleanly`() {
        var timer = TalkTimerState(targetDurationMinutes = null, elapsedSeconds = 0L, isRunning = true)
        timer = TalkTimerReducer.tick(timer, 125L)
        assertEquals("02:05", timer.formattedReadout())
        assertEquals(TimerUrgency.NORMAL, timer.urgency)
    }
}
