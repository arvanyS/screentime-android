package com.mctech.screentime.ui.rule

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalFocusManager
import com.mctech.screentime.data.ChallengeConfig
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.AppRule
import com.mctech.screentime.data.MinuteRange
import com.mctech.screentime.data.Ranges
import com.mctech.screentime.domain.RuleEngine
import com.mctech.screentime.graph
import com.mctech.screentime.ui.LocalGuard
import com.mctech.screentime.ui.Routes
import com.mctech.screentime.ui.components.AppIcon
import com.mctech.screentime.ui.components.ChallengeEditor
import com.mctech.screentime.ui.components.CheckRow
import com.mctech.screentime.ui.components.DayChips
import com.mctech.screentime.ui.components.NumberBox
import com.mctech.screentime.ui.components.FoldCard
import com.mctech.screentime.ui.components.challengeSummary
import kotlinx.coroutines.launch

/** Draft rule editor with save button */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleEditorScreen(pkg: String, nav: NavController) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val guard = LocalGuard.current
    val focus = LocalFocusManager.current
    val label = remember(pkg) { g.appInfo.label(pkg) }
    val barcodes by g.guard.barcodes.collectAsStateWithLifecycle(emptyList())

    var baseline by remember { mutableStateOf<AppRule?>(null) }
    var rule by remember { mutableStateOf<AppRule?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var confirmNoChallenge by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var initial by remember { mutableStateOf<AppRule?>(null) }
    LaunchedEffect(pkg) {
        val existing = g.rules.get(pkg)
        baseline = existing
        rule = existing ?: AppRule(packageName = pkg, dailyLimitMin = 60, challenge = ChallengeConfig.NONE)
        initial = rule
        loaded = true
    }
    val r = rule ?: return
    val isNew = baseline == null
    val dirty = r != initial

    fun update(new: AppRule) {
        rule = new
    }

    fun leave() {
        if (dirty) confirmDiscard = true else nav.popBackStack()
    }

    fun store(new: AppRule) {
        g.ioScope.launch { g.rules.save(new) }
        Toast.makeText(ctx, R.string.rule_saved, Toast.LENGTH_SHORT).show()
        nav.popBackStack()
    }

    /** Challenge only when loosening */
    fun saveChecked() {
        val draft = rule ?: return
        val base = baseline
        if (base != null && RuleEngine.isLooser(base, draft) && !base.challenge.isEmpty) {
            guard.challenge(ctx.getString(R.string.challenge_title_loosen, label), base.challenge, { store(draft) }, {})
        } else store(draft)
    }

    fun save() {
        // Commit a half-typed number
        focus.clearFocus()
        val draft = rule ?: return
        if (draft.challenge.isEmpty) confirmNoChallenge = true else saveChecked()
    }

    fun delete() {
        val base = baseline
        val go = {
            g.ioScope.launch { g.rules.delete(pkg) }
            nav.popBackStack()
        }
        when {
            base == null -> nav.popBackStack()
            RuleEngine.isLooser(base, null) && !base.challenge.isEmpty ->
                guard.challenge(ctx.getString(R.string.challenge_title_loosen, label), base.challenge, { go() }, {})
            else -> go()
        }
    }

    BackHandler(enabled = loaded) { leave() }

    if (confirmNoChallenge) {
        AlertDialog(
            onDismissRequest = { confirmNoChallenge = false },
            title = { Text(stringResource(R.string.rule_no_challenge_title)) },
            text = { Text(stringResource(R.string.rule_no_challenge_text)) },
            confirmButton = {
                TextButton(onClick = { confirmNoChallenge = false; saveChecked() }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { confirmNoChallenge = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.rule_discard_title)) },
            text = { Text(stringResource(R.string.rule_discard_text)) },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; nav.popBackStack() }) { Text(stringResource(R.string.rule_discard)) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) stringResource(R.string.rule_new) else stringResource(R.string.rule_edit)) },
                navigationIcon = { IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
                actions = {
                    IconButton(onClick = { nav.navigate(Routes.appStats(pkg)) }) { Icon(Icons.Rounded.BarChart, null) }
                    IconButton(onClick = { delete() }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { save() }, shape = CircleShape) {
                Icon(Icons.Rounded.Check, stringResource(R.string.save))
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = r.enabled, onCheckedChange = { update(r.copy(enabled = it)) })
            }

            Column(Modifier.alpha(if (r.enabled) 1f else 0.6f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                FoldCard(stringResource(R.string.rule_time_limit), Icons.Rounded.Timer, summary = timeSummary(r)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DurationBox(
                            stringResource(R.string.rule_daily_limit), r.dailyLimitMin, defaultMin = 60, maxHours = 23,
                        ) { update(r.copy(dailyLimitMin = it)) }
                        DurationBox(
                            stringResource(R.string.rule_weekly_limit), r.weeklyLimitMin, defaultMin = 7 * 60, maxHours = 167,
                        ) { update(r.copy(weeklyLimitMin = it)) }
                    }
                    Spacer(Modifier.height(2.dp))
                    CheckRow(stringResource(R.string.rule_forbidden), r.blockEnabled, {
                        update(r.copy(blockEnabled = it, blockRanges = if (it && r.blockRanges.isEmpty()) listOf(MinuteRange(23 * 60, 7 * 60)) else r.blockRanges))
                    }, bold = true)
                    if (r.blockEnabled) {
                        ForbiddenClock(
                            r.blockRanges,
                            onAdd = { update(r.copy(blockRanges = Ranges.add(r.blockRanges, it, r.blockDays))) },
                            onRemove = { rm -> update(r.copy(blockRanges = r.blockRanges - rm)) },
                            onResize = { old, new ->
                                val rest = r.blockRanges - old
                                update(r.copy(blockRanges = if (new == null) rest else Ranges.add(rest, new, r.blockDays)))
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                        RangeChips(r.blockRanges) { rm -> update(r.copy(blockRanges = r.blockRanges - rm)) }
                        Text(
                            stringResource(R.string.rule_forbidden_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        DayChips(r.blockDays) { update(r.copy(blockDays = it)) }
                    }
                }

                FoldCard(stringResource(R.string.rule_launch_limit), Icons.Rounded.TouchApp, summary = launchSummary(r)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CountBox(stringResource(R.string.rule_daily_launches), r.dailyLaunches, 10, 999) { update(r.copy(dailyLaunches = it)) }
                        CountBox(stringResource(R.string.rule_weekly_launches), r.weeklyLaunches, 50, 9999) { update(r.copy(weeklyLaunches = it)) }
                    }
                }

                FoldCard(stringResource(R.string.rule_challenges), Icons.Rounded.Extension, summary = challengeSummary(r.challenge)) {
                    Text(stringResource(R.string.rule_challenges_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChallengeEditor(r.challenge, barcodes.size, { update(r.copy(challenge = it)) }) { nav.navigate(Routes.BARCODES) }
                }
            }
            // Room for the save button
            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun timeSummary(r: AppRule): String {
    val ctx = LocalContext.current
    val parts = buildList {
        r.dailyLimitMin?.let { add("${stringResource(R.string.rule_daily_limit)} ${TimeUtil.formatDuration(ctx, it * 60_000L)}") }
        r.weeklyLimitMin?.let { add("${stringResource(R.string.rule_weekly_limit)} ${TimeUtil.formatDuration(ctx, it * 60_000L)}") }
        if (r.scheduleActive) add(stringResource(R.string.rule_forbidden))
    }
    return if (parts.isEmpty()) stringResource(R.string.fold_not_set) else parts.joinToString(" · ")
}

@Composable
private fun launchSummary(r: AppRule): String {
    val parts = buildList {
        r.dailyLaunches?.let { add("${stringResource(R.string.rule_daily_launches)} $it") }
        r.weeklyLaunches?.let { add("${stringResource(R.string.rule_weekly_launches)} $it") }
    }
    return if (parts.isEmpty()) stringResource(R.string.fold_not_set) else parts.joinToString(" · ")
}

@Composable
private fun RowScope.InnerBox(title: String, checked: Boolean, onCheck: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.weight(1f),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CheckRow(title, checked, onCheck)
            content()
        }
    }
}

/** Daily / weekly time limit */
@Composable
private fun RowScope.DurationBox(
    title: String,
    minutes: Int?,
    defaultMin: Int,
    maxHours: Int,
    onChange: (Int?) -> Unit,
) {
    val on = minutes != null
    val v = minutes ?: defaultMin
    InnerBox(title, on, { onChange(if (it) defaultMin else null) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberBox(v / 60, { h -> onChange(h * 60 + v % 60) }, max = maxHours, enabled = on, modifier = Modifier.weight(1f))
            Text(":", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            NumberBox(v % 60, { m -> onChange(v / 60 * 60 + m) }, max = 59, enabled = on, pad2 = true, modifier = Modifier.weight(1f))
        }
    }
}

/** Daily / weekly launch limit */
@Composable
private fun RowScope.CountBox(title: String, value: Int?, default: Int, max: Int, onChange: (Int?) -> Unit) {
    val on = value != null
    InnerBox(title, on, { onChange(if (it) default else null) }) {
        NumberBox(value ?: default, { onChange(it) }, max = max, min = 1, enabled = on, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RangeChips(
    ranges: List<MinuteRange>,
    emptyText: String = stringResource(R.string.rule_forbidden_empty),
    container: Color = MaterialTheme.colorScheme.errorContainer,
    content: Color = MaterialTheme.colorScheme.onErrorContainer,
    onRemove: (MinuteRange) -> Unit,
) {
    if (ranges.isEmpty()) {
        Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ranges.forEach { rg ->
            Surface(
                onClick = { onRemove(rg) },
                shape = RoundedCornerShape(50),
                color = container,
                contentColor = content,
            ) {
                Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${TimeUtil.formatClock(rg.start)} – ${if (rg.end == 0 || rg.end == 1440) "24:00" else TimeUtil.formatClock(rg.end)}",
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                }
            }
        }
    }
}
