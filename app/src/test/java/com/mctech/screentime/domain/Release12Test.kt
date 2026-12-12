package com.mctech.screentime.domain

import com.mctech.screentime.data.AppRule
import com.mctech.screentime.data.AppSettings
import com.mctech.screentime.data.ChallengeConfig
import com.mctech.screentime.data.Days
import com.mctech.screentime.data.MinuteRange
import com.mctech.screentime.data.Ranges
import com.mctech.screentime.data.TextLength
import com.mctech.screentime.data.Difficulty
import com.mctech.screentime.ui.challenge.ChallengeStep
import com.mctech.screentime.ui.challenge.MathGen
import com.mctech.screentime.ui.challenge.buildSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.2 behaviour */
class Release12Test {
    private val monday = 1

    @Test
    fun addingRangesKeepsThemOnTheirDayWhenNotEveryDayIsSelected() {
        val before = AppRule("p", blockEnabled = true, blockRanges = listOf(MinuteRange(0, 420)), blockDays = monday)
        val merged = Ranges.add(before.blockRanges, MinuteRange(1320, 0), before.blockDays)
        val after = before.copy(blockRanges = merged)
        assertTrue(after.isBlockedAt(0, 3 * 60)) // Monday 03:00 still forbidden
        assertTrue(after.isBlockedAt(0, 23 * 60)) // Monday 23:00 added
        assertFalse(after.isBlockedAt(1, 3 * 60)) // nothing moved to Tuesday
        assertFalse(RuleEngine.isLooser(before, after)) // adding is never loosening
    }

    @Test
    fun addingInsideAnOvernightRangeOnTheSameDayIsKept() {
        val before = AppRule("p", blockEnabled = true, blockRanges = listOf(MinuteRange(1380, 420)), blockDays = monday)
        val after = before.copy(blockRanges = Ranges.add(before.blockRanges, MinuteRange(0, 60), monday))
        assertTrue(after.isBlockedAt(0, 30))
        assertTrue(after.isBlockedAt(1, 6 * 60))
    }

    @Test
    fun partialDayMergeStillJoinsOverlaps() {
        val list = Ranges.add(listOf(MinuteRange(600, 720)), MinuteRange(700, 800), monday)
        assertEquals(listOf(MinuteRange(600, 800)), list)
    }

    @Test
    fun saveAsksOnlyWhenLoosening() {
        val old = AppRule(
            "p", dailyLimitMin = 60, weeklyLimitMin = 300, dailyLaunches = 5, weeklyLaunches = 20,
            blockEnabled = true, blockRanges = listOf(MinuteRange(1320, 420)), blockDays = Days.WEEKDAYS,
        )
        // More time or launches → challenge
        assertTrue(RuleEngine.isLooser(old, old.copy(dailyLimitMin = 90)))
        assertTrue(RuleEngine.isLooser(old, old.copy(weeklyLimitMin = 400)))
        assertTrue(RuleEngine.isLooser(old, old.copy(dailyLaunches = 6)))
        assertTrue(RuleEngine.isLooser(old, old.copy(weeklyLaunches = 21)))
        // Less forbidden time → challenge
        assertTrue(RuleEngine.isLooser(old, old.copy(blockRanges = listOf(MinuteRange(1380, 420)))))
        assertTrue(RuleEngine.isLooser(old, old.copy(blockDays = Days.toggle(old.blockDays, 0))))
        // Tightening → no challenge
        assertFalse(RuleEngine.isLooser(old, old.copy(dailyLimitMin = 30, weeklyLimitMin = 200, dailyLaunches = 3, weeklyLaunches = 10)))
        assertFalse(RuleEngine.isLooser(old, old.copy(blockRanges = listOf(MinuteRange(1260, 480)), blockDays = Days.ALL)))
    }

    @Test
    fun resizingARangeEnd() {
        val night = MinuteRange(1320, 420) // 22:00–07:00
        assertEquals(MinuteRange(1320, 300), Ranges.resize(night, moveEnd = true, delta = -120))
        assertEquals(MinuteRange(1380, 420), Ranges.resize(night, moveEnd = false, delta = 60))
        assertEquals(MinuteRange(1320, 480), Ranges.resize(night, moveEnd = true, delta = 60))
        assertEquals(null, Ranges.resize(night, moveEnd = true, delta = -540))
        assertEquals(MinuteRange(0, 1440), Ranges.resize(MinuteRange(0, 1380), moveEnd = true, delta = 300))
    }

    @Test
    fun shrinkingAForbiddenRangeAsksOnSave() {
        val old = AppRule("p", blockEnabled = true, blockRanges = listOf(MinuteRange(1320, 420)), blockDays = Days.ALL)
        val shrunk = old.copy(blockRanges = listOfNotNull(Ranges.resize(old.blockRanges[0], moveEnd = true, delta = -60)))
        val grown = old.copy(blockRanges = listOfNotNull(Ranges.resize(old.blockRanges[0], moveEnd = false, delta = -60)))
        assertTrue(RuleEngine.isLooser(old, shrunk))
        assertFalse(RuleEngine.isLooser(old, grown))
    }

    @Test
    fun waitChallenge() {
        val withWait = ChallengeConfig.NONE.copy(waitEnabled = true, waitMinutes = 5)
        assertFalse(withWait.isEmpty)
        assertTrue(withWait.copy(waitMinutes = 2).isWeakerThan(withWait))
        assertTrue(withWait.copy(waitEnabled = false).isWeakerThan(withWait))
        assertFalse(withWait.copy(waitMinutes = 10).isWeakerThan(withWait))
        assertEquals(listOf(ChallengeStep.WaitStep(10)), buildSteps(withWait, 2, hasBarcodes = false))
        // Minimum two minutes
        assertEquals(listOf(ChallengeStep.WaitStep(2)), buildSteps(withWait.copy(waitMinutes = 1), 1, false))
    }

    @Test
    fun defaults() {
        assertTrue(ChallengeConfig.NONE.isEmpty)
        assertTrue(AppSettings().strictMode)
        val p = AppSettings().protectionChallenge
        assertFalse(p.mathEnabled)
        assertTrue(p.textEnabled)
        assertEquals(TextLength.LONG, p.textLength)
        assertEquals(2, p.textCount)
    }

    @Test
    fun mathAnswersAreNeverNegative() {
        for (d in Difficulty.entries) repeat(20_000) {
            val p = MathGen.next(d)
            assertTrue("${p.text} = ${p.answer}", p.answer >= 0)
        }
    }
}
