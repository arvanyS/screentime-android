package com.mctech.screentime.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.db.EventType
import com.mctech.screentime.graph
import com.mctech.screentime.ui.Routes
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mctech.screentime.ui.components.AppIcon
import com.mctech.screentime.ui.components.CheckRow
import com.mctech.screentime.ui.components.SectionCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class AppDetail(
    val days: List<Long>,
    val launchesByDay: List<Int>,
    val total30: Long,
    val total7: Long,
    val launches30: Int,
    val events: Map<Int, Int>,
    val hasRule: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppStatsScreen(pkg: String, nav: NavController) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val label = g.appInfo.label(pkg)
    val detail by produceState<AppDetail?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            val today = TimeUtil.today()
            val from = today - 29
            if (Permissions.hasUsageAccess(ctx)) g.usage.ensureHistory()
            val rows = g.db.usage().rowsForPkg(pkg, from, today - 1).associateBy { it.day }
            val live = if (Permissions.hasUsageAccess(ctx)) g.usage.computeDay(today).apps[pkg] else null
            val ms = (from..today).map { d -> if (d == today) live?.ms ?: 0L else rows[d]?.ms ?: 0L }
            val launches = (from..today).map { d -> if (d == today) live?.launches ?: 0 else rows[d]?.launches ?: 0 }
            AppDetail(
                days = ms, launchesByDay = launches,
                total30 = ms.sum(), total7 = ms.takeLast(7).sum(), launches30 = launches.sum(),
                events = g.db.events().countsByTypeForPkg(pkg, from, today).associate { it.type to it.count },
                hasRule = g.rules.get(pkg) != null,
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(label) },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
                actions = {
                    IconButton(onClick = { nav.navigate(Routes.rule(pkg)) }) { Icon(Icons.Rounded.Edit, null) }
                },
            )
        },
    ) { pad ->
        val d = detail
        if (d == null) {
            Column(Modifier.padding(pad).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.padding(40.dp))
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(if (d.hasRule) R.string.app_stats_limited else R.string.app_stats_not_limited),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(stringResource(R.string.app_stats_7d), TimeUtil.formatDuration(ctx, d.total7), Modifier.weight(1f))
                Tile(stringResource(R.string.app_stats_avg), TimeUtil.formatDuration(ctx, d.total30 / 30), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(stringResource(R.string.app_stats_launches30), d.launches30.toString(), Modifier.weight(1f))
                Tile(
                    stringResource(R.string.app_stats_session),
                    if (d.launches30 > 0) TimeUtil.formatDuration(ctx, d.total30 / d.launches30) else "–",
                    Modifier.weight(1f),
                )
            }
            SectionCard(stringResource(R.string.app_stats_last14), Icons.Rounded.Insights) {
                val last = d.days.takeLast(14)
                val today = TimeUtil.today()
                val labels = (today - 13..today).map { day -> TimeUtil.date(day).dayOfMonth.let { if ((today - day) % 2 == 0) "$it" else null } }
                BarChart(last, labels, highlight = last.lastIndex)
            }
            SectionCard(stringResource(R.string.stats_discipline), Icons.Rounded.Shield) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(stringResource(R.string.stats_blocked), (d.events[EventType.BLOCKED] ?: 0).toString(), Modifier.weight(1f))
                    Tile(stringResource(R.string.stats_extra), (d.events[EventType.EXTRA_GRANTED] ?: 0).toString(), Modifier.weight(1f))
                    Tile(stringResource(R.string.stats_unlocked), (d.events[EventType.UNLOCKED_DAY] ?: 0).toString(), Modifier.weight(1f))
                }
                Text(stringResource(R.string.app_stats_30d_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val settings by g.settings.settings.collectAsStateWithLifecycle()
            val notCounted = pkg in settings.statsExcluded
            SectionCard {
                CheckRow(stringResource(R.string.app_stats_exclude), notCounted, { v ->
                    g.settings.update { it.copy(statsExcluded = if (v) it.statsExcluded + pkg else it.statsExcluded - pkg) }
                })
                Text(stringResource(R.string.app_stats_exclude_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
