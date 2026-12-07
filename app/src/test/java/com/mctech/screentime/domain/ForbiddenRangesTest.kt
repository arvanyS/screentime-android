package com.mctech.screentime.domain

import com.mctech.screentime.data.AppRule
import com.mctech.screentime.data.Days
import com.mctech.screentime.data.MinuteRange
import com.mctech.screentime.data.Ranges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForbiddenRangesTest {
    private fun rule(vararg r: MinuteRange, days: Int = Days.ALL) =
        AppRule("p", blockEnabled = true, blockRanges = r.toList(), blockDays = days)

    @Test
    fun wrappingRangeCoversBothSidesOfMidnight() {
        val r = MinuteRange(22 * 60, 7 * 60)
        assertTrue(r.contains(23 * 60))
        assertTrue(r.contains(0))
        assertTrue(r.contains(6 * 60 + 59))
        assertFalse(r.contains(7 * 60))
        assertFalse(r.contains(12 * 60))
        assertEquals(9 * 60, r.length)
    }

    @Test
    fun addMergesOverlapsAndKeepsMidnightRunTogether() {
        var list = listOf(MinuteRange(23 * 60, 7 * 60))
        list = Ranges.add(list, MinuteRange(6 * 60, 9 * 60))
        assertEquals(listOf(MinuteRange(23 * 60, 9 * 60)), list)
        list = Ranges.add(list, MinuteRange(13 * 60, 14 * 60))
        assertEquals(listOf(MinuteRange(13 * 60, 14 * 60), MinuteRange(23 * 60, 9 * 60)), list)
    }

    @Test
    fun rangeEndingAtMidnightStaysSeparate() {
        val list = Ranges.add(emptyList(), MinuteRange(20 * 60, 0))
        assertEquals(listOf(MinuteRange(20 * 60, 0)), list)
        assertTrue(rule(*list.toTypedArray()).isBlockedAt(0, 23 * 60 + 59))
        assertFalse(rule(*list.toTypedArray()).isBlockedAt(0, 0))
    }

    @Test
    fun wholeDay() {
        val list = Ranges.add(listOf(MinuteRange(0, 720)), MinuteRange(720, 0))
        assertEquals(listOf(MinuteRange(0, 1440)), list)
        assertTrue(rule(*list.toTypedArray()).isBlockedAt(3, 600))
    }

    @Test
    fun daysAreRespected() {
        val r = rule(MinuteRange(0, 1440), days = Days.WEEKEND)
        assertFalse(r.isBlockedAt(0, 600)) // Monday
        assertTrue(r.isBlockedAt(5, 600)) // Saturday
    }

    @Test
    fun overnightRangeBelongsToTheDayItStarts() {
        val friday = 1 shl 4
        val r = rule(MinuteRange(22 * 60, 7 * 60), days = friday)
        assertTrue(r.isBlockedAt(4, 23 * 60)) // Friday night
        assertTrue(r.isBlockedAt(5, 6 * 60)) // Saturday morning
        assertFalse(r.isBlockedAt(4, 6 * 60)) // Friday morning belongs to Thursday night
        assertFalse(r.isBlockedAt(5, 23 * 60))
    }

    @Test
    fun looserWhenForbiddenTimeIsRemovedOrDayDropped() {
        val old = rule(MinuteRange(22 * 60, 7 * 60))
        assertTrue(RuleEngine.isLooser(old, old.copy(blockRanges = emptyList())))
        assertTrue(RuleEngine.isLooser(old, old.copy(blockEnabled = false)))
        assertTrue(RuleEngine.isLooser(old, old.copy(blockDays = Days.WEEKDAYS)))
        assertTrue(RuleEngine.isLooser(old, old.copy(blockRanges = listOf(MinuteRange(23 * 60, 7 * 60)))))
        assertFalse(RuleEngine.isLooser(old, old.copy(blockRanges = listOf(MinuteRange(21 * 60, 8 * 60)))))
        assertFalse(RuleEngine.isLooser(old, old.copy(dailyLimitMin = 30)))
    }

    @Test
    fun looserLimits() {
        val old = AppRule("p", dailyLimitMin = 60, dailyLaunches = 5)
        assertTrue(RuleEngine.isLooser(old, old.copy(dailyLimitMin = 61)))
        assertTrue(RuleEngine.isLooser(old, old.copy(dailyLimitMin = null)))
        assertTrue(RuleEngine.isLooser(old, old.copy(enabled = false)))
        assertTrue(RuleEngine.isLooser(old, null))
        assertFalse(RuleEngine.isLooser(old, old.copy(dailyLimitMin = 30, weeklyLimitMin = 300)))
        assertFalse(RuleEngine.isLooser(null, old))
    }
}
