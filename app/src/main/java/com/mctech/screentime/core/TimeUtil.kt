package com.mctech.screentime.core

import android.content.Context
import com.mctech.screentime.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Days are represented as epoch-day ints, weeks start on Monday. */
object TimeUtil {
    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun dayOf(ms: Long): Int = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay().toInt()
    fun today(): Int = dayOf(System.currentTimeMillis())
    fun dayStart(day: Int): Long = LocalDate.ofEpochDay(day.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    fun dayEnd(day: Int): Long = dayStart(day + 1)
    fun date(day: Int): LocalDate = LocalDate.ofEpochDay(day.toLong())

    /** Monday = 0 … Sunday = 6 */
    fun weekdayIndex(day: Int): Int = date(day).dayOfWeek.value - 1
    fun weekStart(day: Int): Int = day - weekdayIndex(day)
    fun monthStart(day: Int): Int = date(day).withDayOfMonth(1).toEpochDay().toInt()
    fun monthEnd(day: Int): Int = date(day).with(TemporalAdjusters.lastDayOfMonth()).toEpochDay().toInt()

    fun minuteOfDay(ms: Long): Int {
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        return t.hour * 60 + t.minute
    }

    fun hourOf(ms: Long): Int = Instant.ofEpochMilli(ms).atZone(zone).hour

    fun nextHourBoundary(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()

    /** Start of the minute containing [ms]. */
    fun minuteFloor(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(zone).truncatedTo(ChronoUnit.MINUTES).toInstant().toEpochMilli()

    fun isMonday(day: Int) = date(day).dayOfWeek == DayOfWeek.MONDAY

    fun formatDuration(context: Context, ms: Long): String {
        val totalMin = (ms / 60_000L).coerceAtLeast(0)
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            ms in 1 until 60_000 -> context.getString(R.string.fmt_less_than_minute)
            h == 0L -> context.getString(R.string.fmt_minutes, m)
            m == 0L -> context.getString(R.string.fmt_hours, h)
            else -> context.getString(R.string.fmt_hours_minutes, h, m)
        }
    }

    fun formatClock(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60 % 24, minuteOfDay % 60)
}
