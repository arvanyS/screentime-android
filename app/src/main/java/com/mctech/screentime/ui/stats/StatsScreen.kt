package com.mctech.screentime.ui.stats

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.db.EventType
import com.mctech.screentime.graph
import com.mctech.screentime.ui.Routes
import com.mctech.screentime.ui.components.AppIcon
import com.mctech.screentime.ui.components.SectionCard
import com.mctech.screentime.ui.components.Segmented
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StatsScreen(nav: NavController, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val g = ctx.graph
    var period by rememberSaveable { mutableStateOf(Period.DAY) }
    var anchor by rememberSaveable { mutableIntStateOf(TimeUtil.today()) }
    var data by remember { mutableStateOf<StatsData?>(null) }
    var loading by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(period, anchor) {
        loading = true
        data = StatsLoader.load(g, period, anchor, Permissions.hasUsageAccess(ctx))
        loading = false
    }

    val today = TimeUtil.today()
    fun shift(dir: Int) {
        anchor = when (period) {
            Period.DAY -> anchor + dir
            Period.WEEK -> anchor + 7 * dir
            Period.MONTH -> TimeUtil.date(anchor).plusMonths(dir.toLong()).toEpochDay().toInt()
        }.coerceAtMost(today)
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                stringResource(R.string.tab_stats), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }
        item {
            Segmented(Period.entries, period, {
                stringResource(when (it) { Period.DAY -> R.string.period_day; Period.WEEK -> R.string.period_week; Period.MONTH -> R.string.period_month })
            }) { period = it; anchor = today }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { shift(-1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null) }
                Text(
                    periodTitle(period, anchor), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { shift(1) }, enabled = periodRange(period, anchor).second < today) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        }
        val d = data
        if (d == null || (loading && d.from != periodRange(period, anchor).first)) {
            item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            return@LazyColumn
        }
        item { OverviewCard(d, period) }
        item {
            SectionCard(
                stringResource(if (period == Period.DAY) R.string.stats_by_hour else R.string.stats_by_day),
                Icons.Rounded.Insights,
            ) {
                val weekdays = stringArrayResource(R.array.weekdays_short)
                val labels: List<String?> = when (period) {
                    Period.DAY -> (0 until 24).map { if (it % 6 == 0) "$it" else null }
                    Period.WEEK -> weekdays.toList()
                    Period.MONTH -> (d.from..periodRange(period, anchor).second).map {
                        val dom = TimeUtil.date(it).dayOfMonth
                        if (dom == 1 || dom % 5 == 0) "$dom" else null
                    }
                }
                val hl = when (period) {
                    Period.DAY -> if (anchor == today) TimeUtil.hourOf(System.currentTimeMillis()) else null
                    else -> (today - d.from).takeIf { it in d.bars.indices }
                }
                BarChart(d.bars, labels, hl)
            }
        }
        if (period != Period.DAY && d.total > 0) item {
            SectionCard(stringResource(R.string.stats_heatmap), Icons.Rounded.GridOn) {
                Text(stringResource(R.string.stats_heatmap_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Heatmap(d.heat, stringArrayResource(R.array.weekdays_short).toList())
            }
        }
        item { ChallengeStatsCard(d) }
        if (d.apps.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.stats_apps), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
            items(d.apps.take(40), key = { it.pkg }) { a ->
                AppRow(a, d.total) { nav.navigate(Routes.appStats(a.pkg)) }
            }
        } else item {
            Text(stringResource(R.string.stats_no_data), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
        }
    }
}


@Composable
fun periodTitle(period: Period, anchor: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val today = TimeUtil.today()
    val (from, to) = periodRange(period, anchor)
    val medium = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return when (period) {
        Period.DAY -> when (anchor) {
            today -> stringResource(R.string.today)
            today - 1 -> stringResource(R.string.yesterday)
            else -> TimeUtil.date(anchor).format(medium)
        }
        Period.WEEK -> if (from == TimeUtil.weekStart(today)) stringResource(R.string.this_week)
        else TimeUtil.date(from).format(medium) + " – " + TimeUtil.date(to).format(medium)
        Period.MONTH -> TimeUtil.date(from).format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
            .replaceFirstChar { it.titlecase(locale) }
    }
}

@Composable
private fun OverviewCard(d: StatsData, period: Period) {
    val ctx = LocalContext.current
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.stats_total), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                TimeUtil.formatDuration(ctx, d.total), style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (d.prevTotal > 0) {
                val pct = ((d.total - d.prevTotal) * 100.0 / d.prevTotal).roundToInt()
                val down = pct <= 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (down) Icons.AutoMirrored.Rounded.TrendingDown else Icons.AutoMirrored.Rounded.TrendingUp, null,
                        tint = if (down) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(if (down) R.string.stats_less_than_prev else R.string.stats_more_than_prev, abs(pct)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (period != Period.DAY) MiniStat(stringResource(R.string.stats_daily_avg), TimeUtil.formatDuration(ctx, d.dailyAverage), Modifier.weight(1f))
                MiniStat(stringResource(R.string.stats_unlocks), d.unlocks.toString(), Modifier.weight(1f))
                MiniStat(stringResource(R.string.stats_launches), d.launches.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun ChallengeStatsCard(d: StatsData) {
    SectionCard(stringResource(R.string.stats_discipline), Icons.Rounded.Shield) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.EmojiEvents, null, tint = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.stats_streak, d.streak), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat(stringResource(R.string.stats_blocked), (d.events[EventType.BLOCKED] ?: 0).toString(), Modifier.weight(1f))
            MiniStat(stringResource(R.string.stats_extra), (d.events[EventType.EXTRA_GRANTED] ?: 0).toString(), Modifier.weight(1f))
            MiniStat(stringResource(R.string.stats_unlocked), (d.events[EventType.UNLOCKED_DAY] ?: 0).toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat(stringResource(R.string.stats_solved), (d.events[EventType.CHALLENGE_SOLVED] ?: 0).toString(), Modifier.weight(1f))
            MiniStat(stringResource(R.string.stats_gave_up), (d.events[EventType.CHALLENGE_CANCELLED] ?: 0).toString(), Modifier.weight(1f))
            MiniStat(stringResource(R.string.stats_steps_total), d.allTimeSteps.toString(), Modifier.weight(1f))
        }
        if ((d.events[EventType.PROTECTION] ?: 0) > 0) {
            Text(
                stringResource(R.string.stats_protection_hits, d.events[EventType.PROTECTION] ?: 0),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppRow(a: AppStat, total: Long, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(a.pkg, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(a.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(TimeUtil.formatDuration(ctx, a.ms), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
                LinearProgressIndicator(
                    progress = { if (total > 0 && !a.excluded) a.ms.toFloat() / total else 0f },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Text(
                    stringResource(R.string.stats_app_launches, a.launches) +
                        if (a.excluded) " · " + stringResource(R.string.stats_not_counted) else "",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
