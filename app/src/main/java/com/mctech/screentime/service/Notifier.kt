package com.mctech.screentime.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.mctech.screentime.R
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.domain.LimitKind
import com.mctech.screentime.ui.MainActivity

class Notifier(context: Context) {
    private val app = context.applicationContext
    private val nm = NotificationManagerCompat.from(app)
    private var lastStatusKey: String? = null

    init {
        val sys = app.getSystemService(NotificationManager::class.java)
        sys.createNotificationChannels(
            listOf(
                NotificationChannel(CH_STATUS, app.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) },
                NotificationChannel(CH_WARN, app.getString(R.string.channel_warnings), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CH_ALERT, app.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CH_SUMMARY, app.getString(R.string.channel_summary), NotificationManager.IMPORTANCE_DEFAULT),
            )
        )
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        app, 0, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @SuppressLint("MissingPermission")
    private fun post(id: Int, b: NotificationCompat.Builder) {
        if (!nm.areNotificationsEnabled()) return
        runCatching { nm.notify(id, b.build()) }
    }

    private fun base(channel: String) = NotificationCompat.Builder(app, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentIntent(openApp())

    /** Keeps the process, and its screen filter, alive */
    fun startForeground(service: Service, strict: Boolean) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        runCatching { ServiceCompat.startForeground(service, ID_STATUS, status(0, strict).build(), type) }
            .onFailure { Log.w("ScreenTime", "foreground failed", it) }
    }

    private fun status(activeRules: Int, strict: Boolean): NotificationCompat.Builder {
        val text = buildString {
            append(app.getString(R.string.status_active_rules, activeRules))
            if (strict) append(" · ").append(app.getString(R.string.status_strict))
        }
        return base(CH_STATUS).setOngoing(true).setSilent(true).setShowWhen(false)
            .setContentTitle(app.getString(R.string.status_title)).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
    }

    /** Silent ongoing status */
    fun idle(activeRules: Int, strict: Boolean) {
        val key = "idle|$activeRules|$strict"
        if (key == lastStatusKey) return
        lastStatusKey = key
        post(ID_STATUS, status(activeRules, strict))
    }

    /** System-rendered countdown */
    fun countdown(label: String, endAt: Long, launchesLeft: Int?) {
        val key = "cd|$label|${endAt / 1000}|$launchesLeft"
        if (key == lastStatusKey) return
        lastStatusKey = key
        val text = buildString {
            append(app.getString(R.string.status_until, TimeUtil.formatClock(TimeUtil.minuteOfDay(endAt))))
            if (launchesLeft != null) append(" · ").append(app.getString(R.string.status_launches_left, launchesLeft))
        }
        post(ID_STATUS, base(CH_STATUS).setOngoing(true).setSilent(true)
            .setContentTitle(app.getString(R.string.status_remaining_for, label)).setContentText(text)
            .setWhen(endAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .setPriority(NotificationCompat.PRIORITY_LOW))
    }

    fun launchesStatus(label: String, launchesLeft: Int) {
        val key = "ls|$label|$launchesLeft"
        if (key == lastStatusKey) return
        lastStatusKey = key
        post(ID_STATUS, base(CH_STATUS).setOngoing(true).setSilent(true).setShowWhen(false)
            .setContentTitle(label).setContentText(app.getString(R.string.status_launches_left, launchesLeft)))
    }

    fun warning(label: String, minutes: Int, kind: LimitKind?, endAt: Long) {
        val text = if (kind == LimitKind.SCHEDULE)
            app.getString(R.string.warn_schedule, TimeUtil.formatClock(TimeUtil.minuteOfDay(endAt)), minutes)
        else app.getString(R.string.warn_time, minutes)
        post(ID_WARN, base(CH_WARN).setAutoCancel(true).setContentTitle(label).setContentText(text)
            .setTimeoutAfter(minutes * 60_000L).setPriority(NotificationCompat.PRIORITY_HIGH))
    }

    fun launchWarning(label: String, left: Int) {
        val text = if (left <= 0) app.getString(R.string.warn_last_launch) else app.getString(R.string.warn_launches_left, left)
        post(ID_WARN, base(CH_WARN).setAutoCancel(true).setContentTitle(label).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH))
    }

    fun serviceProblem() {
        post(ID_ALERT, base(CH_ALERT).setAutoCancel(true)
            .setContentTitle(app.getString(R.string.alert_service_title))
            .setContentText(app.getString(R.string.alert_service_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(app.getString(R.string.alert_service_text))))
    }

    fun weeklySummary(text: String) {
        post(ID_SUMMARY, base(CH_SUMMARY).setAutoCancel(true)
            .setContentTitle(app.getString(R.string.summary_title)).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)))
    }

    fun clearProblem() = nm.cancel(ID_ALERT)

    fun clearStatus(service: Service) {
        lastStatusKey = null
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        nm.cancel(ID_STATUS)
    }

    companion object {
        const val CH_STATUS = "status"
        const val CH_WARN = "warnings"
        const val CH_ALERT = "alerts"
        const val CH_SUMMARY = "summary"
        const val ID_STATUS = 1
        const val ID_WARN = 2
        const val ID_ALERT = 3
        const val ID_SUMMARY = 4
    }
}
