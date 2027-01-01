package com.mctech.screentime.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.db.AppDatabase
import com.mctech.screentime.data.db.DailyMetaEntity
import com.mctech.screentime.data.db.DailyUsageEntity
import com.mctech.screentime.data.db.HourlyUsageEntity
import com.mctech.screentime.data.db.LimitedUsageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AppUsage {
    var ms: Long = 0
    var launches: Int = 0
    var lastEnd: Long = 0
}

class RangeUsage(
    val apps: Map<String, AppUsage>,
    /** Per-hour foreground time */
    val hourly: LongArray,
    val unlocks: Int,
) {
    fun ms(pkg: String) = apps[pkg]?.ms ?: 0L
    companion object { val EMPTY = RangeUsage(emptyMap(), LongArray(24), 0) }
}

/** Usage from UsageEvents, history in Room */
class UsageRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val state: StateStore,
    private val settings: SettingsRepository,
    private val installedAt: (String) -> Long,
) {
    private val usm = context.getSystemService(UsageStatsManager::class.java)
    private val snapshotMutex = Mutex()

    @Volatile private var excludedCache: Set<String>? = null

    /** Packages not counted as apps */
    fun excluded(): Set<String> = excludedCache ?: buildExcluded().also { excludedCache = it }

    fun invalidateExcluded() { excludedCache = null }

    private fun buildExcluded(): Set<String> {
        // Not real apps
        val set = hashSetOf(context.packageName, "com.android.systemui", "android")
        set += com.mctech.screentime.service.GuardService.SYSTEM_OVERLAYS
        val pm = context.packageManager
        runCatching {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.queryIntentActivities(home, 0).forEach { set += it.activityInfo.packageName }
        }
        runCatching {
            context.getSystemService(InputMethodManager::class.java)
                ?.inputMethodList?.forEach { set += it.packageName }
        }
        return set
    }

    /** Parses usage events */
    fun compute(start: Long, end: Long): RangeUsage {
        val now = System.currentTimeMillis()
        val stop = minOf(end, now)
        if (stop <= start) return RangeUsage.EMPTY
        val events = runCatching { usm.queryEvents(start, stop) }.getOrNull() ?: return RangeUsage.EMPTY
        val excluded = excluded()
        // User-excluded apps too
        val hourlyExcluded = excluded + settings.current.statsExcluded
        val apps = HashMap<String, AppUsage>()
        val hourly = LongArray(24)
        val resumed = HashMap<String, HashSet<String>>()
        val startedAt = HashMap<String, Long>()
        val seen = HashSet<String>()
        var stateKnown = false
        var unlocks = 0

        fun add(pkg: String, s: Long, t: Long) {
            if (t <= s) return
            val a = apps.getOrPut(pkg) { AppUsage() }
            a.ms += t - s
            a.lastEnd = t
            if (pkg !in hourlyExcluded) {
                var cur = s
                while (cur < t) {
                    val seg = minOf(t, TimeUtil.nextHourBoundary(cur))
                    hourly[TimeUtil.hourOf(cur)] += seg - cur
                    cur = seg
                }
            }
        }

        fun closeAll(t: Long) {
            for ((pkg, s) in startedAt) add(pkg, s, t)
            startedAt.clear()
            resumed.clear()
        }

        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val t = e.timeStamp
            val pkg = e.packageName ?: continue
            when (e.eventType) {
                ACTIVITY_RESUMED -> {
                    seen += pkg
                    val set = resumed.getOrPut(pkg) { HashSet() }
                    if (set.isEmpty()) {
                        startedAt[pkg] = t
                        val a = apps.getOrPut(pkg) { AppUsage() }
                        if (a.lastEnd == 0L || t - a.lastEnd > ExtraTime.LAUNCH_GRACE_MS) a.launches++
                    }
                    set += e.className ?: ""
                }
                ACTIVITY_PAUSED, ACTIVITY_STOPPED -> {
                    val set = resumed[pkg]
                    if (set.isNullOrEmpty()) {
                        // Already in front at start, or since installed
                        if (!stateKnown && pkg !in seen && e.eventType == ACTIVITY_PAUSED) {
                            add(pkg, maxOf(start, installedAt(pkg)), t)
                        }
                        seen += pkg
                        continue
                    }
                    set.remove(e.className ?: "")
                    if (set.isEmpty()) {
                        startedAt.remove(pkg)?.let { add(pkg, it, t) }
                    }
                }
                SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN -> { closeAll(t); stateKnown = true }
                DEVICE_STARTUP -> { closeAll(t); stateKnown = true }
                KEYGUARD_HIDDEN -> unlocks++
            }
        }
        closeAll(stop)
        return RangeUsage(apps, hourly, unlocks)
    }

    fun computeDay(day: Int): RangeUsage = compute(TimeUtil.dayStart(day), TimeUtil.dayEnd(day))

    suspend fun today(): RangeUsage = withContext(Dispatchers.Default) { computeDay(TimeUtil.today()) }

    /** Today's usage of a limited app, kept across reinstalls */
    suspend fun limitedMs(pkg: String, systemMs: Long): Long {
        val today = TimeUtil.today()
        val installed = installedAt(pkg)
        if (installed == 0L) return systemMs
        val row = db.limitedUsage().get(pkg, today)
        val base = if (row != null && row.installedAt != installed) row.totalMs else row?.baseMs ?: 0L
        // Android drops usage of removed apps
        val ms = if (base == 0L) systemMs
        else base + compute(maxOf(installed, TimeUtil.dayStart(today)), TimeUtil.dayEnd(today)).ms(pkg)
        db.limitedUsage().upsert(LimitedUsageEntity(today, pkg, installed, base, maxOf(ms, row?.totalMs ?: 0L)))
        return ms
    }

    /** Saves the total when the app is left */
    suspend fun saveLimited(pkg: String, ms: Long) = db.limitedUsage().raise(pkg, TimeUtil.today(), ms)

    /** Snapshots completed days */
    suspend fun ensureHistory() = withContext(Dispatchers.IO) {
        val today = TimeUtil.today()
        if (state.lastSnapshotDay >= today - 1) return@withContext
        snapshotMutex.withLock {
            val last = state.lastSnapshotDay.let { if (it == Int.MIN_VALUE) today - 10 else it }
            var d = maxOf(last + 1, today - 10)
            val excluded = excluded()
            while (d < today) {
                val r = computeDay(d)
                val limited = db.limitedUsage().forDay(d).associate { it.pkg to it.totalMs }
                val rows = r.apps.filter { it.key !in excluded && (it.value.ms > 0 || it.value.launches > 0) }
                    .map { DailyUsageEntity(d, it.key, maxOf(it.value.ms, limited[it.key] ?: 0L), it.value.launches) } +
                    limited.filter { it.key !in r.apps && it.value > 0 }.map { DailyUsageEntity(d, it.key, it.value, 0) }
                if (rows.isNotEmpty()) db.usage().upsertDaily(rows)
                db.usage().upsertHourly((0 until 24).map { HourlyUsageEntity(d, it, r.hourly[it]) }.filter { it.ms > 0 })
                db.usage().upsertMeta(DailyMetaEntity(d, r.unlocks))
                state.lastSnapshotDay = d
                d++
            }
        }
    }

    /** This week's usage */
    suspend fun weekMs(pkg: String, todayMs: Long): Long {
        val today = TimeUtil.today()
        val ws = TimeUtil.weekStart(today)
        if (ws == today) return todayMs
        ensureHistory()
        return db.usage().pkgMs(pkg, ws, today - 1) + todayMs
    }

    private companion object {
        // Raw event type values
        const val ACTIVITY_RESUMED = 1
        const val ACTIVITY_PAUSED = 2
        const val ACTIVITY_STOPPED = 23
        const val SCREEN_NON_INTERACTIVE = 16
        const val KEYGUARD_HIDDEN = 18
        const val DEVICE_SHUTDOWN = 26
        const val DEVICE_STARTUP = 27
    }
}
