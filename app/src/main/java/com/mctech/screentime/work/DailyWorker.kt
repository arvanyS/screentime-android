package com.mctech.screentime.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.core.localized
import com.mctech.screentime.graph
import com.mctech.screentime.service.Notifier
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** History, health check, weekly summary */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val g = ctx.graph
        if (Permissions.hasUsageAccess(ctx)) g.usage.ensureHistory()
        g.guard.prune()

        val s = g.settings.current
        if (s.onboardingDone && !Permissions.coreReady(ctx)) Notifier(ctx).serviceProblem()

        val today = TimeUtil.today()
        val thisWeek = TimeUtil.weekStart(today)
        if (g.state.lastWeeklySummaryDay < thisWeek && g.state.firstRunDay < thisWeek) {
            g.state.lastWeeklySummaryDay = today
            weeklySummary(ctx, thisWeek)?.let { Notifier(ctx).weeklySummary(it) }
        }
        return Result.success()
    }

    private suspend fun weeklySummary(context: Context, thisWeek: Int): String? {
        val dao = context.graph.db.usage()
        val ctx = context.localized()
        val skip = context.graph.settings.current.statsExcluded
        val last = dao.perApp(thisWeek - 7, thisWeek - 1).filter { it.pkg !in skip }
        val total = last.sumOf { it.ms }
        if (total <= 0) return null
        val before = dao.perApp(thisWeek - 14, thisWeek - 8).filter { it.pkg !in skip }.sumOf { it.ms }
        val top = last.maxByOrNull { it.ms }
        val sb = StringBuilder(ctx.getString(R.string.summary_total, TimeUtil.formatDuration(ctx, total)))
        if (before > 0) {
            val pct = ((total - before) * 100.0 / before).roundToInt()
            sb.append(' ').append(
                if (pct <= 0) ctx.getString(R.string.summary_less, abs(pct)) else ctx.getString(R.string.summary_more, pct)
            )
        }
        top?.let {
            sb.append('\n').append(
                ctx.getString(R.string.summary_top, context.graph.appInfo.label(it.pkg), TimeUtil.formatDuration(ctx, it.ms))
            )
        }
        return sb.toString()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DailyWorker>(6, TimeUnit.HOURS).build(),
            )
        }
    }
}
