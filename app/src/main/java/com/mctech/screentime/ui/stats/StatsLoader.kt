package com.mctech.screentime.ui.stats

import com.mctech.screentime.AppGraph
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.RangeUsage
import com.mctech.screentime.data.db.EventType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Period { DAY, WEEK, MONTH }

data class AppStat(
    val pkg: String,
    val label: String,
    val ms: Long,
    val launches: Int,
    /** Listed, not counted in totals */
    val excluded: Boolean = false,
)

class StatsData(
    val from: Int,
    val to: Int,
    val total: Long,
    val prevTotal: Long,
    val dailyAverage: Long,
    val unlocks: Int,
    val launches: Int,
    val apps: List<AppStat>,
    /** Hourly or daily values */
    val bars: List<Long>,
    /** Weekday × hour */
    val heat: Array<LongArray>,
    /** Event type → count */
    val events: Map<Int, Int>,
    val streak: Int,
    val allTimeSteps: Long,
)

fun periodRange(period: Period, anchor: Int): Pair<Int, Int> = when (period) {
    Period.DAY -> anchor to anchor
    Period.WEEK -> TimeUtil.weekStart(anchor).let { it to it + 6 }
    Period.MONTH -> TimeUtil.monthStart(anchor) to TimeUtil.monthEnd(anchor)
}

/** History plus live today */
object StatsLoader {

    suspend fun load(g: AppGraph, period: Period, anchor: Int, hasUsageAccess: Boolean): StatsData = withContext(Dispatchers.IO) {
        val today = TimeUtil.today()
        val (from, rangeEnd) = periodRange(period, anchor)
        val to = minOf(rangeEnd, today)
        if (hasUsageAccess) g.usage.ensureHistory()
        val dao = g.db.usage()
        val excluded = g.usage.excluded()
        val userExcluded = g.settings.current.statsExcluded
        val exceptList = userExcluded.toList()

        val live: RangeUsage? = if (hasUsageAccess && to == today && from <= today) g.usage.computeDay(today) else null
        val pastEnd = minOf(to, today - 1)
        val hasPast = from <= pastEnd

        // Apps
        val perApp = HashMap<String, Pair<Long, Int>>()
        if (hasPast) dao.perApp(from, pastEnd).forEach { perApp[it.pkg] = it.ms to it.launches }
        live?.apps?.forEach { (pkg, u) ->
            if (pkg in excluded) return@forEach
            val cur = perApp[pkg] ?: (0L to 0)
            perApp[pkg] = (cur.first + u.ms) to (cur.second + u.launches)
        }
        val apps = perApp.filter { it.value.first > 0 }
            .map { AppStat(it.key, g.appInfo.label(it.key), it.value.first, it.value.second, it.key in userExcluded) }
            .sortedWith(compareBy<AppStat> { it.excluded }.thenByDescending { it.ms })
        val counted = apps.filter { !it.excluded }
        val total = counted.sumOf { it.ms }

        // Per day totals
        val perDay = HashMap<Int, Long>()
        if (hasPast) dao.perDay(from, pastEnd, exceptList).forEach { perDay[it.day] = it.ms }
        if (live != null) perDay[today] = live.apps.filterKeys { it !in excluded && it !in userExcluded }.values.sumOf { it.ms }

        // Hourly + heatmap
        val heat = Array(7) { LongArray(24) }
        val dayHours = LongArray(24)
        if (hasPast) dao.hourly(from, pastEnd).forEach {
            heat[TimeUtil.weekdayIndex(it.day)][it.hour] += it.ms
            if (period == Period.DAY) dayHours[it.hour] += it.ms
        }
        live?.let { l ->
            val wd = TimeUtil.weekdayIndex(today)
            for (h in 0 until 24) {
                heat[wd][h] += l.hourly[h]
                if (period == Period.DAY) dayHours[h] += l.hourly[h]
            }
        }

        val bars = if (period == Period.DAY) dayHours.toList()
        else (from..rangeEnd).map { perDay[it] ?: 0L }

        // Unlocks
        var unlocks = if (hasPast) dao.metas(from, pastEnd).sumOf { it.unlocks } else 0
        if (live != null) unlocks += live.unlocks

        // Previous period
        val len = rangeEnd - from + 1
        val prevFrom = if (period == Period.MONTH) TimeUtil.monthStart(from - 1) else from - len
        val prevTo = from - 1
        val prevTotal = dao.perDay(prevFrom, prevTo, exceptList).sumOf { it.ms }

        val daysElapsed = (to - from + 1).coerceAtLeast(1)
        val events = g.db.events().countsByType(from, to).associate { it.type to it.count }

        StatsData(
            from = from, to = to, total = total, prevTotal = prevTotal,
            dailyAverage = total / daysElapsed,
            unlocks = unlocks, launches = counted.sumOf { it.launches },
            apps = apps, bars = bars, heat = heat, events = events,
            streak = streak(g, today), allTimeSteps = g.db.events().sumAll(EventType.STEPS),
        )
    }

    /** Days without extra time or unlock */
    private suspend fun streak(g: AppGraph, today: Int): Int {
        val first = g.state.firstRunDay.takeIf { it != Int.MIN_VALUE } ?: today
        val bad = g.db.events().daysWith(listOf(EventType.EXTRA_GRANTED, EventType.UNLOCKED_DAY), first).toHashSet()
        var d = today
        var n = 0
        while (d >= first && d !in bad) { n++; d-- }
        return n
    }
}
