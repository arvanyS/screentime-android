package com.mctech.screentime.domain

import com.mctech.screentime.data.AppJson
import com.mctech.screentime.data.AppSettings
import com.mctech.screentime.data.ChallengeConfig
import com.mctech.screentime.data.Days
import com.mctech.screentime.data.MinuteRange
import com.mctech.screentime.data.SleepConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** 1.3 sleep mode */
class Release13Test {
    private val zone = ZoneId.of("Europe/Istanbul")
    private val night = SleepConfig(enabled = true, ranges = listOf(MinuteRange(23 * 60, 7 * 60)))

    // 2026-12-14 is a Monday
    private fun at(day: Int, h: Int, m: Int = 0) =
        LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun overnightRangeIsOnAcrossMidnight() {
        assertTrue(SleepSchedule.isOn(night, at(14, 23, 30), zone))
        assertTrue(SleepSchedule.isOn(night, at(15, 3), zone))
        assertFalse(SleepSchedule.isOn(night, at(15, 7), zone))
        assertFalse(SleepSchedule.isOn(night, at(15, 22, 59), zone))
    }

    @Test
    fun nextChangeIsTheNextBoundary() {
        assertEquals(at(14, 23), SleepSchedule.nextChange(night, at(14, 22, 10), zone))
        assertEquals(at(15, 7), SleepSchedule.nextChange(night, at(14, 23, 30), zone))
    }

    @Test
    fun nothingToScheduleWhenOffOrAlwaysOn() {
        assertNull(SleepSchedule.nextChange(night.copy(enabled = false), at(14, 12), zone))
        assertNull(SleepSchedule.nextChange(night.copy(ranges = listOf(MinuteRange(0, 1440))), at(14, 12), zone))
        // No effect chosen means off
        val none = night.copy(grayscale = false)
        assertFalse(SleepSchedule.isOn(none, at(15, 3), zone))
    }

    @Test
    fun rangeBelongsToItsStartDay() {
        val friday = night.copy(days = 1 shl 4)
        assertTrue(SleepSchedule.isOn(friday, at(18, 23, 30), zone)) // Friday night
        assertTrue(SleepSchedule.isOn(friday, at(19, 3), zone)) // Saturday morning
        assertFalse(SleepSchedule.isOn(friday, at(19, 23, 30), zone)) // Saturday night
        assertEquals(at(25, 23), SleepSchedule.nextChange(friday, at(19, 8), zone)) // next Friday
    }

    @Test
    fun warmSliderSplitsAtAQuarter() {
        assertEquals(0f, SleepConfig.warmSystemShare(0), 0.001f)
        assertEquals(0.6f, SleepConfig.warmSystemShare(15), 0.001f)
        assertEquals(1f, SleepConfig.warmSystemShare(25), 0.001f)
        assertEquals(1f, SleepConfig.warmSystemShare(100), 0.001f)
        // Overlay only past system max
        assertEquals(0f, SleepConfig.warmOverlayShare(0), 0.001f)
        assertEquals(0f, SleepConfig.warmOverlayShare(25), 0.001f)
        assertEquals(0.4f, SleepConfig.warmOverlayShare(55), 0.001f)
        assertEquals(1f, SleepConfig.warmOverlayShare(100), 0.001f)
    }

    @Test
    fun weakeningSleepModeIsLoosening() {
        assertTrue(night.copy(enabled = false).isLooserThan(night))
        assertTrue(night.copy(ranges = listOf(MinuteRange(0, 7 * 60))).isLooserThan(night))
        assertTrue(night.copy(days = Days.WEEKDAYS).isLooserThan(night))
        assertTrue(night.copy(grayscale = false, dimEnabled = true).isLooserThan(night))
        val dim = night.copy(dimEnabled = true, dimLevel = 50)
        assertTrue(dim.copy(dimLevel = 30).isLooserThan(dim))
        val warm = night.copy(warmEnabled = true, warmLevel = 60)
        assertTrue(warm.copy(warmLevel = 40).isLooserThan(warm))
        val guarded = night.copy(challenge = ChallengeConfig(mathEnabled = true))
        assertTrue(guarded.copy(challenge = ChallengeConfig.NONE).isLooserThan(guarded))
    }

    @Test
    fun strengtheningSleepModeIsNotLoosening() {
        assertFalse(night.copy(ranges = listOf(MinuteRange(22 * 60, 8 * 60))).isLooserThan(night))
        assertFalse(night.copy(dimEnabled = true).isLooserThan(night))
        assertFalse(night.copy(challenge = ChallengeConfig(mathEnabled = true)).isLooserThan(night))
        // Off sleep mode is free
        val off = night.copy(enabled = false)
        assertFalse(off.copy(grayscale = false).isLooserThan(off))
    }

    @Test
    fun sleepHasNoChallengeByDefault() {
        assertTrue(SleepConfig().challenge.isEmpty)
        // Import guarded only with challenges
        val s = AppSettings(sleep = night)
        assertFalse(RuleEngine.isLooser(s, s.copy(sleep = night.copy(enabled = false))))
        val guarded = AppSettings(sleep = night.copy(challenge = ChallengeConfig(mathEnabled = true)))
        assertTrue(RuleEngine.isLooser(guarded, guarded.copy(sleep = guarded.sleep.copy(enabled = false))))
    }

    @Test
    fun oldSettingsAndBackupsStillLoad() {
        val s = AppJson.decodeFromString(AppSettings.serializer(), """{"strictMode":false}""")
        assertFalse(s.strictMode)
        assertEquals(SleepConfig(), s.sleep)
        assertFalse(s.sleep.enabled)
    }
}
