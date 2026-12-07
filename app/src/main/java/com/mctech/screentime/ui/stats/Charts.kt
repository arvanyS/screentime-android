package com.mctech.screentime.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mctech.screentime.core.TimeUtil

/** Lightweight Canvas bar chart (no chart library needed). */
@Composable
fun BarChart(
    values: List<Long>,
    labels: List<String?>,
    highlight: Int? = null,
    height: Dp = 170.dp,
) {
    val ctx = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(60_000L)
    val avg = if (values.isNotEmpty()) values.sum() / values.count { it > 0 }.coerceAtLeast(1) else 0L
    Column {
        Row(verticalAlignment = Alignment.Top) {
            Canvas(Modifier.weight(1f).height(height)) {
                val n = values.size.coerceAtLeast(1)
                val slot = size.width / n
                val barW = (slot * 0.62f).coerceAtMost(28.dp.toPx())
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                drawLine(grid, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx(), pathEffect = dash)
                drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx(), pathEffect = dash)
                drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                values.forEachIndexed { i, v ->
                    if (v <= 0) return@forEachIndexed
                    val h = (v.toFloat() / max * size.height).coerceAtLeast(3.dp.toPx())
                    val x = i * slot + (slot - barW) / 2
                    drawRoundRect(
                        color = if (highlight == null || highlight == i) primary else muted,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 3, barW / 3),
                    )
                }
                if (avg > 0 && values.size > 1) {
                    val y = size.height - avg.toFloat() / max * size.height
                    drawLine(primary.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = dash)
                }
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.height(height), verticalArrangement = Arrangement.SpaceBetween) {
                Text(TimeUtil.formatDuration(ctx, max), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(TimeUtil.formatDuration(ctx, max / 2), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 46.dp)) {
            labels.forEach { l ->
                // Slots can be narrower than the label (24 hourly bars): let the text overflow, centred on its bar.
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        l ?: "", Modifier.wrapContentWidth(unbounded = true), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}

/** 7 (weekday) × 24 (hour) intensity grid. */
@Composable
fun Heatmap(grid: Array<LongArray>, rowLabels: List<String>) {
    val color = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val max = grid.maxOf { row -> row.maxOrNull() ?: 0L }.coerceAtLeast(1L)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        grid.forEachIndexed { r, row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(rowLabels[r], Modifier.width(28.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Canvas(Modifier.weight(1f).height(14.dp)) {
                    val cell = size.width / 24
                    row.forEachIndexed { h, v ->
                        val a = if (v <= 0) 0f else 0.15f + 0.85f * (v.toFloat() / max)
                        drawRoundRect(
                            color = if (v <= 0) empty else color.copy(alpha = a),
                            topLeft = Offset(h * cell + 1f, 0f),
                            size = Size(cell - 2f, size.height),
                            cornerRadius = CornerRadius(3.dp.toPx()),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 28.dp)) {
            listOf("0", "6", "12", "18", "24").forEachIndexed { i, s ->
                Text(
                    s, Modifier.weight(if (i == 4) 0.5f else 1f),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
