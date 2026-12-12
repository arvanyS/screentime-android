package com.mctech.screentime.data

import kotlinx.serialization.Serializable

object Days {
    const val ALL = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000

    /** Monday = 0 … Sunday = 6 */
    fun has(mask: Int, dayIndex: Int) = mask and (1 shl dayIndex) != 0
    fun toggle(mask: Int, dayIndex: Int) = mask xor (1 shl dayIndex)
}

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
enum class Difficulty { EASY, MEDIUM, HARD }

@Serializable
enum class TextLength { SHORT, MEDIUM, LONG }

enum class BlockReason { SCHEDULE, DAILY_TIME, WEEKLY_TIME, DAILY_LAUNCHES, WEEKLY_LAUNCHES }

/** Forbidden minutes, may wrap past midnight */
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

    /** Merges ranges; midnight runs wrap */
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

    /** Moves one end; null if nothing is left */
    fun resize(r: MinuteRange, moveEnd: Boolean, delta: Int): MinuteRange? {
        val len = (if (moveEnd) r.length + delta else r.length - delta).coerceAtMost(DAY)
        if (len <= 0) return null
        val start = if (moveEnd) r.start else (r.start + r.length - len).mod(DAY)
        return if (start == 0 && len == DAY) MinuteRange(0, DAY) else MinuteRange(start, (start + len) % DAY)
    }

    /** Merges without moving ranges between days */
    fun add(ranges: List<MinuteRange>, r: MinuteRange, days: Int = Days.ALL): List<MinuteRange> {
        if (days and Days.ALL == Days.ALL) {
            val m = toMask(ranges)
            for (i in 0 until r.length) m[(r.start + i) % DAY] = true
            return fromMask(m)
        }
        val segs = (ranges + r).map { it.start to it.start + it.length }.sortedBy { it.first }
        val out = ArrayList<Pair<Int, Int>>()
        for (s in segs) {
            val last = out.lastOrNull()
            if (last != null && s.first <= last.second && maxOf(last.second, s.second) - last.first <= DAY) {
                out[out.lastIndex] = last.first to maxOf(last.second, s.second)
            } else out += s
        }
        return out.map { (a, b) ->
            when {
                a == 0 && b >= DAY -> MinuteRange(0, DAY)
                else -> MinuteRange(a, b % DAY)
            }
        }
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
    /** Countdown challenge, min 2 minutes */
    val waitEnabled: Boolean = false,
    val waitMinutes: Int = MIN_WAIT_MINUTES,
) {
    val isEmpty get() = !mathEnabled && !textEnabled && !stepsEnabled && !barcodeEnabled && !waitEnabled

    /** Easier than [other]? */
    fun isWeakerThan(other: ChallengeConfig): Boolean {
        if (other.mathEnabled && (!mathEnabled || mathDifficulty < other.mathDifficulty || mathCount < other.mathCount)) return true
        if (other.textEnabled && (!textEnabled || textLength < other.textLength || textCount < other.textCount)) return true
        if (other.stepsEnabled && (!stepsEnabled || steps < other.steps)) return true
        if (other.barcodeEnabled && !barcodeEnabled) return true
        if (other.waitEnabled && (!waitEnabled || waitMinutes < other.waitMinutes)) return true
        return false
    }

    companion object {
        const val MIN_WAIT_MINUTES = 2

        /** Strict default: two long texts */
        val PROTECTION_DEFAULT = ChallengeConfig(mathEnabled = false, textEnabled = true, textLength = TextLength.LONG, textCount = 2)

        /** New rules: no challenge */
        val NONE = ChallengeConfig(mathEnabled = false)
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
    /** Forbidden times */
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

    /** Ranges belong to their start day */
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
    /** Empty = system language */
    val language: String = "",
    val warningThresholds: List<Int> = listOf(5, 1),
    val liveCountdown: Boolean = true,
    val launchWarning: Boolean = true,
    val extraTimeEnabled: Boolean = true,
    val extraTimeMinutes: Int = 10,
    val extraTimeDailyMax: Int = 3,
    val extraTimeEscalate: Boolean = true,
    val launchGraceSec: Int = 60,
    val strictMode: Boolean = true,
    val protectionChallenge: ChallengeConfig = ChallengeConfig.PROTECTION_DEFAULT,
    val hideIcon: Boolean = false,
    val onboardingDone: Boolean = false,
    /** Not counted in screen time */
    val statsExcluded: Set<String> = emptySet(),
)
