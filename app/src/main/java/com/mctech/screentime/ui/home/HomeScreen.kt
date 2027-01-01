package com.mctech.screentime.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.AppRule
import com.mctech.screentime.data.OverrideState
import com.mctech.screentime.domain.Evaluation
import com.mctech.screentime.domain.RuleEngine
import com.mctech.screentime.domain.UsageInput
import com.mctech.screentime.graph
import com.mctech.screentime.ui.Routes
import com.mctech.screentime.ui.block.reasonShort
import com.mctech.screentime.ui.components.AppIcon
import com.mctech.screentime.ui.components.Pill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class RuleStatus(
    val rule: AppRule,
    val label: String,
    val todayMs: Long,
    val launchesToday: Int,
    val evaluation: Evaluation,
    val override: OverrideState,
)

@Composable
fun HomeScreen(nav: NavController, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val rules by g.rules.rules.collectAsStateWithLifecycle(null)
    val settings by g.settings.settings.collectAsStateWithLifecycle()
    var ready by remember { mutableStateOf(Permissions.coreReady(ctx)) }
    var installed by remember { mutableStateOf<List<AppRule>?>(null) }
    var statuses by remember { mutableStateOf<List<RuleStatus>>(emptyList()) }
    var totalToday by remember { mutableStateOf(0L) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        ready = Permissions.coreReady(ctx)
        tick++
    }

    // Refresh every minute while visible
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { delay(60_000); tick++ }
        }
    }

    LaunchedEffect(rules, tick) {
        val r = rules ?: return@LaunchedEffect
        val shown = withContext(Dispatchers.Default) { g.rules.installed(r.values) }
        installed = shown
        if (!Permissions.hasUsageAccess(ctx)) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val today = g.usage.today()
            val excluded = g.usage.excluded() + g.settings.current.statsExcluded
            totalToday = today.apps.filterKeys { it !in excluded }.values.sumOf { it.ms }
            val now = System.currentTimeMillis()
            statuses = shown.map { rule ->
                val pkg = rule.packageName
                val todayMs = g.usage.limitedMs(pkg, today.ms(pkg))
                val weekMs = if (rule.weeklyLimitMin != null) g.usage.weekMs(pkg, todayMs) else 0
                val lt = g.guard.launchesToday(pkg)
                val lw = if (rule.weeklyLaunches != null) g.guard.launchesWeek(pkg) else 0
                val ov = g.guard.overrideState(pkg)
                val ev = RuleEngine.evaluate(rule, now, UsageInput(todayMs, weekMs, lt, lw, isNewLaunch = true), ov)
                RuleStatus(rule, g.appInfo.label(pkg), todayMs, lt, ev, ov)
            }.sortedBy { it.label.lowercase() }
        }
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
            item {
                if (!ready) WarningCard { nav.navigate(Routes.PERMISSIONS) }
                else SummaryCard(totalToday, installed?.count { it.active } ?: 0, settings.strictMode)
            }
            val list = statuses
            if (installed?.isEmpty() == true) {
                item { EmptyState { nav.navigate(Routes.PICKER) } }
            } else {
                items(list, key = { it.rule.packageName }) { s ->
                    RuleCard(s) { nav.navigate(Routes.rule(s.rule.packageName)) }
                }
            }
        }
        FloatingActionButton(
            onClick = { nav.navigate(Routes.PICKER) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Rounded.Add, stringResource(R.string.add_app)) }
    }
}

@Composable
private fun WarningCard(onFix: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_not_ready_title), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                Text(stringResource(R.string.home_not_ready_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
            }
            Button(onClick = onFix) { Text(stringResource(R.string.fix)) }
        }
    }
}

@Composable
private fun SummaryCard(totalToday: Long, activeRules: Int, strict: Boolean) {
    val ctx = LocalContext.current
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(stringResource(R.string.home_today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                TimeUtil.formatDuration(ctx, totalToday), style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(
                    stringResource(R.string.status_active_rules, activeRules),
                    MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary,
                )
                if (strict) Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(
                        "🛡 " + stringResource(R.string.status_strict),
                        MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.HourglassEmpty, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.home_empty_text), textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onAdd) { Text(stringResource(R.string.add_app)) }
    }
}

@Composable
private fun RuleCard(s: RuleStatus, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val rule = s.rule
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(rule.packageName, 44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(R.string.home_used_today, TimeUtil.formatDuration(ctx, s.todayMs)) +
                            if (rule.dailyLaunches != null || rule.weeklyLaunches != null) " · " + stringResource(R.string.home_launches, s.launchesToday) else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(s)
            }
            if (rule.enabled) rule.dailyLimitMin?.let { limit ->
                val total = limit * 60_000L + s.override.extraMsToday
                LinearProgressIndicator(
                    progress = { (s.todayMs.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (s.todayMs >= total) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
    }
}

@Composable
private fun StatusPill(s: RuleStatus) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    when {
        !s.rule.enabled -> Pill(stringResource(R.string.status_paused), cs.surfaceContainerHighest, cs.onSurfaceVariant)
        s.evaluation is Evaluation.Blocked -> Pill(reasonShort((s.evaluation as Evaluation.Blocked).reason), cs.errorContainer, cs.onErrorContainer)
        else -> {
            val rem = (s.evaluation as Evaluation.Allowed).remainingMs
            if (rem != null && rem < 24 * 3_600_000L) {
                Pill(stringResource(R.string.status_left, TimeUtil.formatDuration(ctx, rem)), cs.secondaryContainer, cs.onSecondaryContainer)
            } else Pill(stringResource(R.string.status_ok), cs.secondaryContainer, cs.onSecondaryContainer)
        }
    }
}

