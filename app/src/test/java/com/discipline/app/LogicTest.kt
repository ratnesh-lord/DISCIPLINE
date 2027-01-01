package com.discipline.app

import com.discipline.app.core.DotFont
import com.discipline.app.core.Logic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test
    fun milestones() {
        assertEquals(3, Logic.nextMilestone(0))
        assertEquals(7, Logic.nextMilestone(3))
        assertEquals(730, Logic.nextMilestone(365))
        assertEquals(0.5f, Logic.milestoneProgress(5 * Logic.DAY_MS), 0.001f)
    }

    @Test
    fun runs() {
        val done = setOf(1L, 2L, 3L, 7L, 8L)
        assertEquals(2, Logic.currentRun(done, 9L))
        assertEquals(0, Logic.currentRun(done, 10L))
        assertEquals(3, Logic.bestRun(done))
    }

    @Test
    fun successfulDaysSkipRelapses() {
        assertEquals(4, Logic.successfulDays(listOf(1L to 3L, 3L to 5L), setOf(3L)).size)
    }

    @Test
    fun scoreAndLevels() {
        assertEquals(100, Logic.score(10, 10, 120, 120, 10, true, true))
        assertEquals(0, Logic.score(0, 0, 0, 120, 0, false, false))
        assertEquals(1, Logic.level(99))
        assertEquals(2, Logic.level(100))
        assertEquals(3, Logic.level(300))
    }

    @Test
    fun timers() {
        assertEquals(5000L, Logic.elapsed(2000L, 10000L, 13000L))
        assertEquals(2000L, Logic.elapsed(2000L, 0L, 13000L))
        assertEquals("25:00", Logic.clock(1500000L))
        assertEquals("1:00:05", Logic.clock(3605000L))
    }

    @Test
    fun boxBreathing() {
        val box = intArrayOf(4, 4, 4, 4)
        assertEquals(1, Logic.breathPhase(box, 5000L).first)
        assertEquals(0, Logic.breathPhase(box, 16000L).first)
        assertEquals(2, Logic.breathPhase(intArrayOf(4, 0, 6, 0), 4000L).first)
    }

    @Test
    fun dotFontLightsDots() {
        var n = 0
        DotFont.forEachDot("1:") { _, _ -> n++ }
        assertTrue(n > 5)
    }
}
