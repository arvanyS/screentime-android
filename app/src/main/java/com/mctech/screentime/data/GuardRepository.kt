package com.mctech.screentime.data

import com.mctech.screentime.core.Hashing
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.db.AppDatabase
import com.mctech.screentime.data.db.BarcodeEntity
import com.mctech.screentime.data.db.EventEntity
import com.mctech.screentime.data.db.EventType
import com.mctech.screentime.data.db.OverrideEntity

/** Today's challenge exceptions */
data class OverrideState(
    val extraMsToday: Long = 0,
    val extraMsWeek: Long = 0,
    val extraLaunchesToday: Int = 0,
    val extraLaunchesWeek: Int = 0,
    val scheduleExtraUntil: Long = 0,
    val grantsToday: Int = 0,
    val unlockedToday: Boolean = false,
)

class GuardRepository(private val db: AppDatabase) {

    suspend fun log(type: Int, pkg: String?, value: Long = 0, time: Long = System.currentTimeMillis()) {
        db.events().insert(EventEntity(time = time, day = TimeUtil.dayOf(time), type = type, pkg = pkg, value = value))
    }

    suspend fun launchesToday(pkg: String, day: Int = TimeUtil.today()): Int =
        db.events().count(EventType.LAUNCH, pkg, day, day)

    suspend fun launchesWeek(pkg: String, day: Int = TimeUtil.today()): Int =
        db.events().count(EventType.LAUNCH, pkg, TimeUtil.weekStart(day), day)

    suspend fun overrideState(pkg: String, day: Int = TimeUtil.today()): OverrideState {
        val week = db.overrides().range(pkg, TimeUtil.weekStart(day), day)
        val today = week.firstOrNull { it.day == day }
        return OverrideState(
            extraMsToday = today?.extraMs ?: 0,
            extraMsWeek = week.sumOf { it.extraMs },
            extraLaunchesToday = today?.extraLaunches ?: 0,
            extraLaunchesWeek = week.sumOf { it.extraLaunches },
            scheduleExtraUntil = scheduleExtraUntil(pkg, day, today),
            grantsToday = today?.grants ?: 0,
            unlockedToday = today?.unlocked ?: false,
        )
    }

    /** Includes yesterday's overnight extension */
    private suspend fun scheduleExtraUntil(pkg: String, day: Int, today: OverrideEntity?): Long =
        maxOf(today?.scheduleExtraUntil ?: 0L, db.overrides().get(pkg, day - 1)?.scheduleExtraUntil ?: 0L)

    /** Grants extra time, launch or schedule */
    suspend fun grantExtra(pkg: String, reason: BlockReason, minutes: Int) {
        val day = TimeUtil.today()
        val cur = db.overrides().get(pkg, day) ?: OverrideEntity(day = day, pkg = pkg)
        val now = System.currentTimeMillis()
        val next = when (reason) {
            BlockReason.DAILY_LAUNCHES, BlockReason.WEEKLY_LAUNCHES ->
                cur.copy(extraLaunches = cur.extraLaunches + 1, grants = cur.grants + 1)
            BlockReason.SCHEDULE ->
                cur.copy(scheduleExtraUntil = maxOf(now, scheduleExtraUntil(pkg, day, cur)) + minutes * 60_000L, grants = cur.grants + 1)
            else -> cur.copy(extraMs = cur.extraMs + minutes * 60_000L, grants = cur.grants + 1)
        }
        db.overrides().upsert(next)
        log(EventType.EXTRA_GRANTED, pkg, if (reason == BlockReason.DAILY_LAUNCHES || reason == BlockReason.WEEKLY_LAUNCHES) 0 else minutes.toLong())
    }

    suspend fun unlockToday(pkg: String) {
        val day = TimeUtil.today()
        val cur = db.overrides().get(pkg, day) ?: OverrideEntity(day = day, pkg = pkg)
        db.overrides().upsert(cur.copy(unlocked = true, grants = cur.grants + 1))
        log(EventType.UNLOCKED_DAY, pkg)
    }

    // Barcodes

    val barcodes = db.barcodes().observeAll()

    suspend fun barcodeCount(): Int = db.barcodes().all().size

    /** False if already registered */
    suspend fun addBarcode(raw: String, label: String): Boolean {
        val hash = Hashing.barcode(raw)
        if (db.barcodes().countHash(hash) > 0) return false
        db.barcodes().insert(BarcodeEntity(label = label, hash = hash, createdAt = System.currentTimeMillis()))
        return true
    }

    suspend fun matchesBarcode(raw: String): Boolean = db.barcodes().countHash(Hashing.barcode(raw)) > 0
    suspend fun renameBarcode(id: Long, label: String) = db.barcodes().rename(id, label)
    suspend fun deleteBarcode(id: Long) = db.barcodes().delete(id)

    suspend fun prune() {
        val today = TimeUtil.today()
        db.events().prune(today - 400)
        db.overrides().prune(today - 14)
    }
}
