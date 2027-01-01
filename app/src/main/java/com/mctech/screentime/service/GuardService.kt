package com.mctech.screentime.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.mctech.screentime.AppGraph
import com.mctech.screentime.R
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.AppRule
import com.mctech.screentime.data.BlockReason
import com.mctech.screentime.data.ExtraTime
import com.mctech.screentime.data.OverrideState
import com.mctech.screentime.data.db.EventType
import com.mctech.screentime.domain.Evaluation
import com.mctech.screentime.domain.LimitKind
import com.mctech.screentime.domain.ProtectionPass
import com.mctech.screentime.domain.RuleEngine
import com.mctech.screentime.domain.SleepSchedule
import com.mctech.screentime.domain.UsageInput
import com.mctech.screentime.graph
import com.mctech.screentime.ui.ChallengeActivity
import com.mctech.screentime.ui.block.BlockModel
import com.mctech.screentime.ui.block.BlockScreen
import com.mctech.screentime.ui.block.ProtectionScreen
import com.mctech.screentime.ui.theme.ScreenTimeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.ceil

/** Event-driven enforcement service */
class GuardService : AccessibilityService() {

    private lateinit var graph: AppGraph
    private lateinit var notifier: Notifier
    private lateinit var overlay: BlockOverlay
    private lateinit var filters: DisplayFilters
    private lateinit var detector: ProtectionDetector
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val workerExecutor = Executors.newSingleThreadExecutor()
    private val worker = workerExecutor.asCoroutineDispatcher()
    private val handler = Handler(Looper.getMainLooper())
    private val timerToken = Any()
    private val sleepToken = Any()

    private var rules: Map<String, AppRule> = emptyMap()
    private var ignored: Set<String> = emptySet()
    private var launchers: Set<String> = emptySet()
    private var current: String? = null
    /** Front since (wall clock) */
    private var currentSince = 0L
    private var generation = 0
    private var session: Session? = null
    private var lastBlocked: String? = null
    private val lastExit = HashMap<String, Long>()
    /** Mid-session blocks */
    private val resumePass = HashMap<String, Long>()
    private val warned = HashSet<String>()
    private var warnedDay = 0
    private var screenOn = true
    private var residualPkg: String? = null
    private var contentWatch = false
    private var lastProtectionAt = 0L
    private var lastResidualCheck = 0L
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L
    private var connected = false
    /** Last activity in system settings */
    private var settingsWindow: String? = null
    /** Filters off during uninstall */
    private var filtersHeld = false

    private val settings get() = graph.settings.current
    private val protectionCheck = Runnable { checkProtection() }

    /** Allowed app in front, usage at [at] */
    private class Session(val pkg: String, val ms: Long, val at: Long = SystemClock.elapsedRealtime())

    /** Limited apps can be removed or reinstalled */
    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Keep a running countdown
            if (session == null) updateIdle()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff()
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> onScreenOn()
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> syncSleep()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        graph = applicationContext.graph
        notifier = Notifier(this)
        notifier.clearProblem()
        notifier.startForeground(this, settings.strictMode)
        overlay = BlockOverlay(this)
        filters = DisplayFilters(this)
        refreshPackages()
        connected = true
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this, packageReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            graph.rules.rules.collect {
                rules = it
                onRulesChanged()
            }
        }
        scope.launch {
            graph.settings.settings.collect {
                updateContentWatch(current)
                if (current?.let { p -> rules[p] } == null) updateIdle()
                syncSleep()
            }
        }
        scope.launch { SleepPreview.state.collect { syncSleep() } }
        current = rootInActiveWindow?.packageName?.toString()
        updateIdle()
    }

    private fun refreshPackages() {
        graph.usage.invalidateExcluded()
        val ex = graph.usage.excluded()
        launchers = runCatching {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                // Settings has a fallback home screen
                .map { it.activityInfo.packageName }.toSet() - ProtectionDetector.SETTINGS_PACKAGES
        }.getOrDefault(emptySet())
        // Not counted as leaving an app
        ignored = ex - launchers - ProtectionDetector.SETTINGS_PACKAGES - packageName + SYSTEM_OVERLAYS
        detector = ProtectionDetector(this, launchers)
    }

    /** Button names follow the phone's language */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (connected) detector = ProtectionDetector(this, launchers)
    }

    // Events

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!connected) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString() ?: return
                // Panels only, not the shade
                if (pkg == ProtectionDetector.SYSTEM_UI && event.className?.startsWith("android.") == false && strictActive()) {
                    scheduleProtectionCheck(60)
                }
                if (pkg in ignored) return
                if (overlay.isShowing && pkg == packageName) return
                if (pkg in ProtectionDetector.SETTINGS_PACKAGES) {
                    // Dialogs keep their activity
                    event.className?.toString()?.takeIf { !it.startsWith("android.") }?.let { settingsWindow = it }
                } else settingsWindow = null
                if (watchProtection()) {
                    if (pkg in ProtectionDetector.SETTINGS_PACKAGES || pkg in launchers) scheduleProtectionCheck(120)
                }
                if (pkg != current) onForegroundChanged(pkg)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> if (contentWatch) scheduleProtectionCheck(300)
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> checkResidual()
        }
    }

    override fun onInterrupt() {}

    private fun onForegroundChanged(pkg: String) {
        val prev = current
        val now = System.currentTimeMillis()
        current = pkg
        currentSince = now
        generation++
        cancelTimers()
        endSession()
        if (prev != null && prev in rules) {
            if (prev == lastBlocked) lastBlocked = null else lastExit[prev] = now
        }
        if (filtersHeld && pkg !in ProtectionDetector.SETTINGS_PACKAGES) {
            filtersHeld = false
            syncSleep()
        }
        updateContentWatch(pkg)
        if (!screenOn) return
        val rule = rules[pkg]
        if (rule == null || !rule.active) {
            updateIdle()
            return
        }
        evaluate(pkg, rule, entry = true)
    }

    private fun onRulesChanged() {
        cancelTimers()
        val pkg = current
        val rule = pkg?.let { rules[it] }
        if (pkg != null && rule != null && rule.active && screenOn) {
            generation++
            evaluate(pkg, rule, entry = false)
        } else updateIdle()
    }

    private fun onScreenOff() {
        screenOn = false
        cancelTimers()
        endSession()
        // Don't cover the lock screen
        if (::overlay.isInitialized) overlay.hide()
        current?.let { if (it in rules) lastExit[it] = System.currentTimeMillis() }
        current = null
        generation++
        updateIdle()
    }

    private fun onScreenOn() {
        screenOn = true
        // Timers sleep with the CPU
        syncSleep()
        val pkg = rootInActiveWindow?.packageName?.toString() ?: return
        if (pkg in ignored) return
        // Enter only once per screen on
        if (pkg == current) return
        onForegroundChanged(pkg)
    }

    /** Keeps the usage if the app gets removed */
    private fun endSession() {
        val s = session ?: return
        session = null
        val ms = s.ms + SystemClock.elapsedRealtime() - s.at
        scope.launch(worker) { graph.usage.saveLimited(s.pkg, ms) }
    }

    // Evaluation

    private fun evaluate(pkg: String, rule: AppRule, entry: Boolean) {
        val gen = generation
        val now = System.currentTimeMillis()
        val resuming = now - (resumePass[pkg] ?: 0L) < RESUME_PASS_MS
        val isNewLaunch = entry && !resuming && now - (lastExit[pkg] ?: 0L) > ExtraTime.LAUNCH_GRACE_MS
        val since = currentSince
        scope.launch {
            val (ev, ov, usedMs) = withContext(worker) {
                val today = TimeUtil.today()
                val usage = graph.usage.computeDay(today)
                var todayMs = graph.usage.limitedMs(pkg, usage.ms(pkg))
                // Session started before midnight
                val dayStart = TimeUtil.dayStart(today)
                if (pkg !in usage.apps && since in 1 until dayStart) todayMs += now - dayStart
                val weekMs = if (rule.weeklyLimitMin != null) graph.usage.weekMs(pkg, todayMs) else 0L
                val lt = if (rule.dailyLaunches != null) graph.guard.launchesToday(pkg) else 0
                val lw = if (rule.weeklyLaunches != null) graph.guard.launchesWeek(pkg) else 0
                val ov = graph.guard.overrideState(pkg)
                val ev = RuleEngine.evaluate(rule, now, UsageInput(todayMs, weekMs, lt, lw, isNewLaunch), ov)
                if (ev is Evaluation.Allowed && isNewLaunch && (rule.dailyLaunches != null || rule.weeklyLaunches != null)) {
                    graph.guard.log(EventType.LAUNCH, pkg)
                }
                Triple(ev, ov, todayMs)
            }
            if (gen != generation || current != pkg) return@launch
            session = if (ev is Evaluation.Allowed) Session(pkg, usedMs) else null
            when (ev) {
                is Evaluation.Blocked -> {
                    val launchLimit = ev.reason == BlockReason.DAILY_LAUNCHES || ev.reason == BlockReason.WEEKLY_LAUNCHES
                    // Mid-session block keeps the session
                    if (!entry && !launchLimit) resumePass[pkg] = System.currentTimeMillis()
                    block(pkg, ev.reason, ov)
                }
                is Evaluation.Allowed -> {
                    if (entry) resumePass.remove(pkg)
                    onAllowed(pkg, ev, ov, isNewLaunch)
                }
            }
        }
    }

    private fun onAllowed(pkg: String, ev: Evaluation.Allowed, ov: OverrideState, newLaunch: Boolean) {
        val label = graph.appInfo.label(pkg)
        val now = System.currentTimeMillis()
        val remaining = ev.remainingMs
        val s = settings
        if (remaining != null) {
            val endAt = now + remaining
            scheduleWarnings(pkg, label, remaining, ev.kind, endAt, ov.grantsToday)
            if (s.liveCountdown && remaining < 24 * 3_600_000L) notifier.countdown(label, endAt, ev.launchesLeft) else updateIdle()
        } else if (ev.launchesLeft != null && s.liveCountdown) {
            notifier.launchesStatus(label, ev.launchesLeft)
        } else updateIdle()

        if (newLaunch && s.launchWarning && ev.launchesLeft != null && ev.launchesLeft <= 1) {
            notifier.launchWarning(label, ev.launchesLeft)
        }
        ev.recheckAt?.let { at ->
            postTimer(at - now + 300) {
                if (current == pkg && screenOn) rules[pkg]?.let { evaluate(pkg, it, entry = false) }
            }
        }
    }

    private fun scheduleWarnings(pkg: String, label: String, remaining: Long, kind: LimitKind?, endAt: Long, grants: Int) {
        val day = TimeUtil.today()
        if (day != warnedDay) { warned.clear(); warnedDay = day } // reset daily
        var immediate = false
        for (t in settings.warningThresholds.distinct().sortedDescending()) {
            if (t <= 0) continue
            val key = "$pkg|$day|$kind|$t|$grants"
            if (key in warned) continue
            val tMs = t * 60_000L
            if (remaining > tMs) {
                postTimer(remaining - tMs) {
                    if (current == pkg && warned.add(key)) notifier.warning(label, t, kind, endAt)
                }
            } else {
                warned += key
                immediate = true
            }
        }
        if (immediate && remaining > 0) notifier.warning(label, ceil(remaining / 60_000.0).toInt(), kind, endAt)
    }

    // Blocking

    private fun block(pkg: String, reason: BlockReason, ov: OverrideState) {
        lastBlocked = pkg
        cancelTimers()
        performGlobalAction(GLOBAL_ACTION_HOME)
        // Ignore duplicate block events
        val now = SystemClock.uptimeMillis()
        if (overlay.isShowing && pkg == lastBlockPkg && now - lastBlockAt < 2_500) return
        lastBlockPkg = pkg
        lastBlockAt = now
        val label = graph.appInfo.label(pkg)
        scope.launch(worker) { graph.guard.log(EventType.BLOCKED, pkg, reason.ordinal.toLong()) }
        val s = settings
        val model = BlockModel(
            label = label,
            reason = reason,
            extraLeft = (ExtraTime.DAILY_MAX - ov.grantsToday).coerceAtLeast(0),
        )
        overlay.show(this) {
            ScreenTimeTheme(s.theme) {
                BlockScreen(
                    model = model,
                    onHome = { overlay.hide() },
                    onUnlock = {
                        overlay.hide()
                        startActivity(ChallengeActivity.unlockIntent(this, pkg, reason))
                    },
                )
            }
        }
        raiseFilters()
        Toast.makeText(this, getString(R.string.toast_blocked, label), Toast.LENGTH_LONG).show()
        updateIdle()
        handler.postDelayed({ detectResidualWindow(pkg) }, 700)
    }

    /** PiP and floating windows survive HOME */
    private fun detectResidualWindow(pkg: String) {
        if (hasAppWindow(pkg)) {
            residualPkg = pkg
            pauseMedia()
            applyEventMask()
        }
    }

    private fun hasAppWindow(pkg: String): Boolean = runCatching {
        windows.any { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.root?.packageName == pkg }
    }.getOrDefault(false)

    private fun checkResidual() {
        val pkg = residualPkg ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastResidualCheck < 400) return
        lastResidualCheck = now
        if (!hasAppWindow(pkg)) {
            residualPkg = null
            applyEventMask()
            return
        }
        val active = runCatching { windows.firstOrNull { it.isActive }?.root?.packageName?.toString() }.getOrNull()
        if (active == pkg && !overlay.isShowing) {
            val rule = rules[pkg] ?: return
            current = pkg
            currentSince = System.currentTimeMillis()
            generation++
            // Reopening counts as a launch
            evaluate(pkg, rule, entry = true)
        }
    }

    private fun pauseMedia() {
        val am = getSystemService(AudioManager::class.java) ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .build()
        if (am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            handler.postDelayed({ am.abandonAudioFocusRequest(req) }, 800)
        }
    }

    // Strict mode

    private fun strictActive() = settings.strictMode && !ProtectionPass.isActive()

    /** Strict mode or system filters */
    private fun watchProtection() = strictActive() || (::filters.isInitialized && filters.systemApplied)

    private fun updateContentWatch(pkg: String?) {
        contentWatch = watchProtection() && pkg != null && pkg in ProtectionDetector.SETTINGS_PACKAGES
        if (!contentWatch) handler.removeCallbacks(protectionCheck)
        applyEventMask()
    }

    /** Noisy events only when needed */
    private fun applyEventMask() {
        val info = serviceInfo ?: return
        var types = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (contentWatch) types = types or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        if (residualPkg != null) types = types or AccessibilityEvent.TYPE_WINDOWS_CHANGED
        if (info.eventTypes != types) {
            info.eventTypes = types
            serviceInfo = info
        }
    }

    private fun scheduleProtectionCheck(delay: Long) {
        handler.removeCallbacks(protectionCheck)
        handler.postDelayed(protectionCheck, delay)
    }

    private fun checkProtection() {
        val strict = strictActive()
        if (!watchProtection() || (strict && overlay.isShowing)) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        val launcherMode = pkg in launchers
        val protected = when {
            pkg == ProtectionDetector.SYSTEM_UI -> strict && detector.isActiveAppsPanel(windows)
            launcherMode || pkg in ProtectionDetector.SETTINGS_PACKAGES -> detector.isProtectedScreen(root, settingsWindow, launcherMode)
            else -> false
        }
        if (!protected) return
        // Release filters before uninstall
        if (filters.systemApplied) {
            filtersHeld = true
            syncSleep()
        }
        if (!strict || overlay.isShowing) return
        val now = SystemClock.uptimeMillis()
        if (now - lastProtectionAt < 1500) return
        lastProtectionAt = now
        if (launcherMode) performGlobalAction(GLOBAL_ACTION_BACK)
        performGlobalAction(GLOBAL_ACTION_HOME)
        scope.launch(worker) { graph.guard.log(EventType.PROTECTION, pkg) }
        val s = settings
        overlay.show(this) {
            ScreenTimeTheme(s.theme) {
                ProtectionScreen(
                    onBack = { overlay.hide() },
                    onSolve = {
                        overlay.hide()
                        startActivity(ChallengeActivity.protectionIntent(this))
                    },
                )
            }
        }
        raiseFilters()
    }

    // Sleep mode

    /** Keeps tint above overlays */
    private fun raiseFilters() {
        if (::filters.isInitialized) filters.raiseOverlay()
    }

    private fun syncSleep() {
        if (!connected || !::filters.isInitialized) return
        handler.removeCallbacksAndMessages(sleepToken)
        val cfg = settings.sleep
        val now = System.currentTimeMillis()
        val preview = SleepPreview.state.value?.takeIf { it.isActive(now) }
        filters.apply(preview?.config ?: cfg.takeIf { SleepSchedule.isOn(it, now) }, allowSystem = !filtersHeld)
        // Release syncs again
        if (preview != null && preview.until == null) return
        val next = listOfNotNull(SleepSchedule.nextChange(cfg, now), preview?.until).minOrNull()
        if (next != null) handler.postAtTime({ syncSleep() }, sleepToken, SystemClock.uptimeMillis() + (next - now) + 500)
        updateContentWatch(current)
    }

    // Helpers

    private fun updateIdle() {
        if (!::notifier.isInitialized) return
        notifier.idle(graph.rules.countActive(rules.values), settings.strictMode)
    }

    private fun postTimer(delayMs: Long, block: () -> Unit) {
        handler.postAtTime({ block() }, timerToken, SystemClock.uptimeMillis() + delayMs.coerceAtLeast(0))
    }

    private fun cancelTimers() = handler.removeCallbacksAndMessages(timerToken)

    override fun onUnbind(intent: Intent?): Boolean {
        shutdown()
        if (::notifier.isInitialized) {
            notifier.clearStatus(this)
            notifier.serviceProblem()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    companion object {
        /** Resume window after a block */
        private const val RESUME_PASS_MS = 30 * 60_000L

        /** System dialogs over the real app */
        val SYSTEM_OVERLAYS = setOf(
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.intentresolver",
            "com.google.android.gms",
            "com.android.credentialmanager",
        )
    }

    private fun shutdown() {
        if (!connected) return
        // No service, no sleep mode
        if (::filters.isInitialized) runCatching { filters.apply(null) }
        connected = false
        runCatching { unregisterReceiver(screenReceiver) }
        runCatching { unregisterReceiver(packageReceiver) }
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.hide()
        scope.cancel()
        workerExecutor.shutdown()
    }
}
