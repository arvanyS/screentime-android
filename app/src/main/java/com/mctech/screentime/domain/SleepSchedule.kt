package com.mctech.screentime.domain

import com.mctech.screentime.data.SleepConfig
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** When sleep mode is on */
object SleepSchedule {
    private const val LOOKAHEAD_MIN = 8 * 1440

    private fun isOnAt(cfg: SleepConfig, t: ZonedDateTime) = cfg.isOnAt(t.dayOfWeek.value - 1, t.hour * 60 + t.minute)

    fun isOn(cfg: SleepConfig, ms: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        isOnAt(cfg, Instant.ofEpochMilli(ms).atZone(zone))

    /** Next on/off switch */
    fun nextChange(cfg: SleepConfig, ms: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (!cfg.active) return null
        val start = Instant.ofEpochMilli(ms).atZone(zone).truncatedTo(ChronoUnit.MINUTES)
        val now = isOnAt(cfg, start)
        for (i in 1..LOOKAHEAD_MIN) {
            val t = start.plusMinutes(i.toLong())
            if (isOnAt(cfg, t) != now) return t.toInstant().toEpochMilli()
        }
        return null
    }
}
