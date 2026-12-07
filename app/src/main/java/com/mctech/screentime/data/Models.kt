package com.mctech.screentime.data

import kotlinx.serialization.Serializable

object Days {
    const val ALL = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000

    /** Monday = 0 … Sunday = 6 */
    fun has(mask: Int, dayIndex: Int) = mask and (1 shl dayIndex) != 0
    fun toggle(mask: Int, dayIndex: Int) = mask xor (1 shl dayIndex)
    fun count(mask: Int) = Integer.bitCount(mask and ALL)
}

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
enum class Difficulty { EASY, MEDIUM, HARD }

@Serializable
enum class TextLength { SHORT, MEDIUM, LONG }

enum class BlockReason { SCHEDULE, DAILY_TIME, WEEKLY_TIME, DAILY_LAUNCHES, WEEKLY_LAUNCHES }

/**
 * A forbidden stretch of the day on the 24-hour clock, [start] inclusive, [end] exclusive, in minutes.
 * If [end] <= [start] the range wraps past midnight (22:00–07:00 → start 1320, end 420);
 * start 0 / end 1440 is the whole day. Ranges repeat on every selected day.
 */
@Serializable
data class MinuteRange(val start: Int, val end: Int) {
    fun contains(minute: Int) = if (start < end) minute in start until end else minute >= start || minute < end
    val length get() = if (start < end) end - start else 1440 - start + end
}

object Ranges {
    const val DAY = 1440

    fun toMask(ranges: List<MinuteRange>): BooleanArray {
        val m = BooleanArray(DAY)
        for (r in ranges) for (i in 0 until r.length) m[(r.start + i) % DAY] = true
        return m
    }

    /** Merges overlapping or touching ranges; a run crossing midnight stays one wrapping range. */
    fun fromMask(m: BooleanArray): List<MinuteRange> {
        val free = (0 until DAY).firstOrNull { !m[it] } ?: return listOf(MinuteRange(0, DAY))
        val out = ArrayList<MinuteRange>()
        var i = 1
        while (i <= DAY) {
            val idx = (free + i) % DAY
            if (m[idx]) {
                var len = 0
                while (len < DAY && m[(idx + len) % DAY]) len++
                out += MinuteRange(idx, (idx + len) % DAY)
                i += len
            } else i++
        }
        return out.sortedBy { it.start }
    }

    fun add(ranges: List<MinuteRange>, r: MinuteRange): List<MinuteRange> {
        val m = toMask(ranges)
        for (i in 0 until r.length) m[(r.start + i) % DAY] = true
        return fromMask(m)
    }
}

@Serializable
data class ChallengeConfig(
    val mathEnabled: Boolean = true,
    val mathDifficulty: Difficulty = Difficulty.MEDIUM,
    val mathCount: Int = 3,
    val textEnabled: Boolean = false,
    val textLength: TextLength = TextLength.MEDIUM,
    val textCount: Int = 1,
    val stepsEnabled: Boolean = false,
    val steps: Int = 100,
    val barcodeEnabled: Boolean = false,
) {
    val isEmpty get() = !mathEnabled && !textEnabled && !stepsEnabled && !barcodeEnabled

    /** True if [this] is easier than [other] in any way (a challenge removed or reduced). */
    fun isWeakerThan(other: ChallengeConfig): Boolean {
        if (other.mathEnabled && (!mathEnabled || mathDifficulty < other.mathDifficulty || mathCount < other.mathCount)) return true
        if (other.textEnabled && (!textEnabled || textLength < other.textLength || textCount < other.textCount)) return true
        if (other.stepsEnabled && (!stepsEnabled || steps < other.steps)) return true
        if (other.barcodeEnabled && !barcodeEnabled) return true
        return false
    }

    companion object {
        val PROTECTION_DEFAULT = ChallengeConfig(mathEnabled = true, mathDifficulty = Difficulty.HARD, mathCount = 5)
    }
}

@Serializable
data class AppRule(
    val packageName: String,
    val enabled: Boolean = true,
    val dailyLimitMin: Int? = null,
    val weeklyLimitMin: Int? = null,
    val dailyLaunches: Int? = null,
    val weeklyLaunches: Int? = null,
    /** "Forbidden times": the app cannot be used inside [blockRanges] on [blockDays]. */
    val blockEnabled: Boolean = false,
    val blockRanges: List<MinuteRange> = emptyList(),
    val blockDays: Int = Days.ALL,
    val challenge: ChallengeConfig = ChallengeConfig(),
) {
    val hasAnyLimit: Boolean
        get() = dailyLimitMin != null || weeklyLimitMin != null || dailyLaunches != null ||
            weeklyLaunches != null || scheduleActive

    val scheduleActive: Boolean
        get() = blockEnabled && blockRanges.isNotEmpty() && (blockDays and Days.ALL) != 0

    /**
     * Like an alarm, a range belongs to the day it starts on: with only Friday selected,
     * 22:00–07:00 blocks Friday night and Saturday until 07:00.
     */
    fun isBlockedAt(weekday: Int, minute: Int): Boolean {
        if (!scheduleActive) return false
        val today = Days.has(blockDays, weekday)
        val yesterday = Days.has(blockDays, (weekday + 6) % 7)
        return blockRanges.any { r ->
            if (r.start < r.end) today && minute >= r.start && minute < r.end
            else (today && minute >= r.start) || (yesterday && minute < r.end)
        }
    }
}

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** "" = follow system, otherwise a language tag ("tr", "en"). */
    val language: String = "",
    val warningThresholds: List<Int> = listOf(5, 1),
    val liveCountdown: Boolean = true,
    val launchWarning: Boolean = true,
    val extraTimeEnabled: Boolean = true,
    val extraTimeMinutes: Int = 10,
    val extraTimeDailyMax: Int = 3,
    val extraTimeEscalate: Boolean = true,
    val launchGraceSec: Int = 60,
    val strictMode: Boolean = false,
    val protectionChallenge: ChallengeConfig = ChallengeConfig.PROTECTION_DEFAULT,
    val hideIcon: Boolean = false,
    val onboardingDone: Boolean = false,
)
