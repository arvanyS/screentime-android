package com.mctech.screentime.domain

import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.AppRule
import com.mctech.screentime.data.AppSettings
import com.mctech.screentime.data.BlockReason
import com.mctech.screentime.data.OverrideState
import java.util.BitSet

enum class LimitKind { TIME, SCHEDULE }

sealed interface Evaluation {
    data class Blocked(val reason: BlockReason) : Evaluation
    data class Allowed(
        /** Time until the app gets blocked, null if no time based limit applies. */
        val remainingMs: Long?,
        val kind: LimitKind?,
        /** When the service must evaluate again (limit end or midnight). */
        val recheckAt: Long?,
        /** Launches left after this one, null if no launch limit applies. */
        val launchesLeft: Int?,
    ) : Evaluation
}

data class UsageInput(
    val todayMs: Long,
    val weekMs: Long,
    val launchesToday: Int,
    val launchesWeek: Int,
    val isNewLaunch: Boolean,
)

object RuleEngine {
    private const val MINUTES_PER_DAY = 1440

    fun isBlockedAt(rule: AppRule, ms: Long): Boolean =
        rule.isBlockedAt(TimeUtil.weekdayIndex(TimeUtil.dayOf(ms)), TimeUtil.minuteOfDay(ms))

    /** Milliseconds until the next forbidden minute (scans up to 2 days, minute by minute). */
    fun scheduleRemaining(rule: AppRule, now: Long): Long? {
        var weekday = TimeUtil.weekdayIndex(TimeUtil.dayOf(now))
        var minute = TimeUtil.minuteOfDay(now)
        val base = TimeUtil.minuteFloor(now)
        for (i in 1..2 * MINUTES_PER_DAY) {
            minute++
            if (minute == MINUTES_PER_DAY) { minute = 0; weekday = (weekday + 1) % 7 }
            if (rule.isBlockedAt(weekday, minute)) return base + i * 60_000L - now
        }
        return null
    }

    fun evaluate(rule: AppRule, now: Long, u: UsageInput, ov: OverrideState): Evaluation {
        if (!rule.enabled || ov.unlockedToday || !rule.hasAnyLimit) return Evaluation.Allowed(null, null, null, null)
        val day = TimeUtil.dayOf(now)
        val weekday = TimeUtil.weekdayIndex(day)
        var remaining: Long? = null
        var kind: LimitKind? = null
        fun consider(r: Long?, k: LimitKind) {
            if (r != null && (remaining == null || r < remaining!!)) { remaining = r; kind = k }
        }

        if (rule.scheduleActive) {
            val forbidden = rule.isBlockedAt(weekday, TimeUtil.minuteOfDay(now))
            if (!forbidden) consider(scheduleRemaining(rule, now), LimitKind.SCHEDULE)
            else if (now < ov.scheduleExtraUntil) consider(ov.scheduleExtraUntil - now, LimitKind.SCHEDULE)
            else return Evaluation.Blocked(BlockReason.SCHEDULE)
        }

        rule.dailyLimitMin?.let {
            val r = it * 60_000L + ov.extraMsToday - u.todayMs
            if (r <= 0) return Evaluation.Blocked(BlockReason.DAILY_TIME)
            consider(r, LimitKind.TIME)
        }
        rule.weeklyLimitMin?.let {
            val r = it * 60_000L + ov.extraMsWeek - u.weekMs
            if (r <= 0) return Evaluation.Blocked(BlockReason.WEEKLY_TIME)
            consider(r, LimitKind.TIME)
        }

        var launchesLeft: Int? = null
        val used = if (u.isNewLaunch) 1 else 0
        rule.dailyLaunches?.let {
            val allowed = it + ov.extraLaunchesToday
            if (u.isNewLaunch && u.launchesToday >= allowed) return Evaluation.Blocked(BlockReason.DAILY_LAUNCHES)
            launchesLeft = allowed - u.launchesToday - used
        }
        rule.weeklyLaunches?.let {
            val allowed = it + ov.extraLaunchesWeek
            if (u.isNewLaunch && u.launchesWeek >= allowed) return Evaluation.Blocked(BlockReason.WEEKLY_LAUNCHES)
            val left = allowed - u.launchesWeek - used
            launchesLeft = launchesLeft?.let { l -> minOf(l, left) } ?: left
        }

        val midnight = TimeUtil.dayEnd(day) + 1_000
        val recheck = remaining?.let { minOf(now + it, midnight) } ?: midnight
        return Evaluation.Allowed(remaining, kind, recheck, launchesLeft)
    }

    // --- "Is this change loosening the restrictions?" ------------------------------------------

    private fun forbiddenMinutes(rule: AppRule): BitSet {
        val bits = BitSet(7 * MINUTES_PER_DAY)
        if (!rule.scheduleActive) return bits
        for (wd in 0 until 7) for (m in 0 until MINUTES_PER_DAY) {
            if (rule.isBlockedAt(wd, m)) bits.set(wd * MINUTES_PER_DAY + m)
        }
        return bits
    }

    private fun looserLimit(old: Int?, new: Int?) = old != null && (new == null || new > old)

    fun isLooser(old: AppRule?, new: AppRule?): Boolean {
        if (old == null || !old.enabled) return false
        if (new == null || !new.enabled) return true
        if (looserLimit(old.dailyLimitMin, new.dailyLimitMin)) return true
        if (looserLimit(old.weeklyLimitMin, new.weeklyLimitMin)) return true
        if (looserLimit(old.dailyLaunches, new.dailyLaunches)) return true
        if (looserLimit(old.weeklyLaunches, new.weeklyLaunches)) return true
        if (old.scheduleActive) {
            val lost = forbiddenMinutes(old)
            lost.andNot(forbiddenMinutes(new))
            if (!lost.isEmpty) return true
        }
        return new.challenge.isWeakerThan(old.challenge)
    }

    fun isLooser(old: AppSettings, new: AppSettings): Boolean {
        if (old.strictMode && !new.strictMode) return true
        // Without extra time a solved challenge unlocks the app for the whole day.
        if (old.extraTimeEnabled && !new.extraTimeEnabled) return true
        if (old.extraTimeEnabled && new.extraTimeEnabled && (
                new.extraTimeMinutes > old.extraTimeMinutes || new.extraTimeDailyMax > old.extraTimeDailyMax ||
                    (old.extraTimeEscalate && !new.extraTimeEscalate))
        ) return true
        if (new.launchGraceSec > old.launchGraceSec) return true
        if (new.protectionChallenge.isWeakerThan(old.protectionChallenge)) return true
        return false
    }
}

/** Short-lived permission to change protected things after solving the protection challenge. */
object ProtectionPass {
    @Volatile private var until = 0L
    fun isActive() = System.currentTimeMillis() < until
    fun grant(minutes: Int = 3) { until = System.currentTimeMillis() + minutes * 60_000L }
    fun revoke() { until = 0 }
}
