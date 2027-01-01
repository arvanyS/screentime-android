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

/** Minute range, may wrap */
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

    /** Mask to ranges */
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

    /** Moves one end */
    fun resize(r: MinuteRange, moveEnd: Boolean, delta: Int): MinuteRange? {
        val len = (if (moveEnd) r.length + delta else r.length - delta).coerceAtMost(DAY)
        if (len <= 0) return null
        val start = if (moveEnd) r.start else (r.start + r.length - len).mod(DAY)
        return if (start == 0 && len == DAY) MinuteRange(0, DAY) else MinuteRange(start, (start + len) % DAY)
    }

    /** Ranges belong to their start day */
    fun covers(ranges: List<MinuteRange>, days: Int, weekday: Int, minute: Int): Boolean {
        val today = Days.has(days, weekday)
        val yesterday = Days.has(days, (weekday + 6) % 7)
        return ranges.any { r ->
            if (r.start < r.end) today && minute >= r.start && minute < r.end
            else (today && minute >= r.start) || (yesterday && minute < r.end)
        }
    }

    /** Merges, keeps start days */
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

    /** Same enabled tasks, hidden values ignored */
    fun sameTasks(other: ChallengeConfig) = !isWeakerThan(other) && !other.isWeakerThan(this)

    /** Barcode needs a registered barcode */
    fun usable(hasBarcodes: Boolean) = if (hasBarcodes) this else copy(barcodeEnabled = false)

    companion object {
        const val MIN_WAIT_MINUTES = 2

        /** Extra wait before removing protection */
        const val REMOVAL_WAIT_MINUTES = 5

        /** New rules: no challenge */
        val NONE = ChallengeConfig(mathEnabled = false)

        /** Protection default: five minute wait */
        val PROTECTION_DEFAULT = NONE.copy(waitEnabled = true, waitMinutes = 5)

        /** Protection defaults before 1.3.1 */
        val OLD_PROTECTION_DEFAULTS = listOf(
            NONE.copy(mathEnabled = true, mathDifficulty = Difficulty.HARD, mathCount = 5),
            NONE.copy(textEnabled = true, textLength = TextLength.LONG, textCount = 2),
        )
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

    /** Actually limits something */
    val active: Boolean get() = enabled && hasAnyLimit

    val scheduleActive: Boolean
        get() = blockEnabled && blockRanges.isNotEmpty() && (blockDays and Days.ALL) != 0

    /** Ranges belong to their start day */
    fun isBlockedAt(weekday: Int, minute: Int): Boolean =
        scheduleActive && Ranges.covers(blockRanges, blockDays, weekday, minute)
}

/** Sleep mode settings */
@Serializable
data class SleepConfig(
    val enabled: Boolean = false,
    val ranges: List<MinuteRange> = listOf(MinuteRange(23 * 60, 7 * 60)),
    val days: Int = Days.ALL,
    val grayscale: Boolean = true,
    val dimEnabled: Boolean = false,
    /** Percent, higher is darker */
    val dimLevel: Int = 40,
    val warmEnabled: Boolean = false,
    /** 0–100, system filter then overlay */
    val warmLevel: Int = 50,
    /** Challenge to loosen */
    val challenge: ChallengeConfig = ChallengeConfig.NONE,
) {
    val hasEffect get() = grayscale || dimEnabled || warmEnabled

    val active get() = enabled && hasEffect && ranges.isNotEmpty() && (days and Days.ALL) != 0

    fun isOnAt(weekday: Int, minute: Int) = active && Ranges.covers(ranges, days, weekday, minute)

    /** Fully switches off [old]? */
    fun turnsOff(old: SleepConfig) = old.active && !active

    /** Easier than [old]? */
    fun isLooserThan(old: SleepConfig): Boolean {
        if (!old.active) return false
        if (!active) return true
        for (wd in 0 until 7) for (m in 0 until Ranges.DAY) {
            if (old.isOnAt(wd, m) && !isOnAt(wd, m)) return true
        }
        if (old.grayscale && !grayscale) return true
        if (old.dimEnabled && (!dimEnabled || dimLevel < old.dimLevel)) return true
        if (old.warmEnabled && (!warmEnabled || warmLevel < old.warmLevel)) return true
        return challenge.isWeakerThan(old.challenge)
    }

    companion object {
        const val MIN_DIM = 10
        const val MAX_DIM = 90
        const val MAX_WARM = 100
        const val WARM_SYSTEM_SPLIT = 25

        /** System filter strength, 0–1 */
        fun warmSystemShare(level: Int) = (level / WARM_SYSTEM_SPLIT.toFloat()).coerceIn(0f, 1f)

        /** Overlay strength, 0–1 */
        fun warmOverlayShare(level: Int) =
            ((level - WARM_SYSTEM_SPLIT) / (MAX_WARM - WARM_SYSTEM_SPLIT).toFloat()).coerceIn(0f, 1f)
    }
}

/** Fixed extra time and opening rules */
object ExtraTime {
    const val MINUTES = 10
    const val DAILY_MAX = 3

    /** Quick returns are not new opens */
    const val LAUNCH_GRACE_MS = 60_000L
}

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val warningThresholds: List<Int> = listOf(5, 1),
    val liveCountdown: Boolean = true,
    val launchWarning: Boolean = true,
    val strictMode: Boolean = true,
    val protectionChallenge: ChallengeConfig = ChallengeConfig.PROTECTION_DEFAULT,
    val hideIcon: Boolean = false,
    val onboardingDone: Boolean = false,
    /** Not counted in screen time */
    val statsExcluded: Set<String> = emptySet(),
    val sleep: SleepConfig = SleepConfig(),
    /** Saved format, 0 = before 1.3.1 */
    val schema: Int = 0,
) {
    /** Replaces untouched old defaults once */
    fun migrated(): AppSettings = if (schema >= SCHEMA) this else copy(
        schema = SCHEMA,
        protectionChallenge = if (ChallengeConfig.OLD_PROTECTION_DEFAULTS.any { it.sameTasks(protectionChallenge) }) {
            ChallengeConfig.PROTECTION_DEFAULT
        } else protectionChallenge,
    )

    companion object { private const val SCHEMA = 1 }
}
