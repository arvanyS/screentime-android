package com.mctech.screentime.ui.rule

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.mctech.screentime.R
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.MinuteRange
import com.mctech.screentime.data.Ranges
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SNAP = 30 // minutes
private const val DAY = 1440

/** Minute of day at a point */
private fun minuteAt(v: Offset): Float {
    var deg = Math.toDegrees(atan2(v.x.toDouble(), -v.y.toDouble())).toFloat()
    if (deg < 0) deg += 360f
    return deg / 360f * DAY
}

private fun snap(m: Float) = ((m / SNAP).roundToInt() * SNAP).mod(DAY)

private const val HANDLE = 25 // minutes

private fun gap(a: Float, b: Int): Float {
    val d = abs(a - b).mod(DAY.toFloat())
    return min(d, DAY - d)
}

/** Range end near [m]: (range, isEnd) */
private fun handleAt(ranges: List<MinuteRange>, m: Float): Pair<MinuteRange, Boolean>? =
    ranges.flatMap { listOf(it to false, it to true) }
        .map { (rg, end) -> Triple(rg, end, gap(m, if (end) rg.end else rg.start)) }
        .filter { it.third <= HANDLE }
        .minByOrNull { it.third }
        ?.let { it.first to it.second }

/** 24-hour dial for forbidden ranges */
@Composable
fun ForbiddenClock(
    ranges: List<MinuteRange>,
    onAdd: (MinuteRange) -> Unit,
    onRemove: (MinuteRange) -> Unit,
    onResize: (old: MinuteRange, new: MinuteRange?) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.error,
    totalLabel: String = stringResource(R.string.rule_forbidden_total),
) {
    val ctx = LocalContext.current
    val red = color
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val tick = MaterialTheme.colorScheme.outlineVariant
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val hourLabels = remember(labelStyle) { (0 until 24).map { measurer.measure(it.toString(), labelStyle) } }

    val latestRanges by rememberUpdatedState(ranges)
    val add by rememberUpdatedState(onAdd)
    val remove by rememberUpdatedState(onRemove)
    val resize by rememberUpdatedState(onResize)
    var dragStart by remember { mutableStateOf<Int?>(null) }
    var sweep by remember { mutableIntStateOf(0) }
    var resizing by remember { mutableStateOf<Pair<MinuteRange, Boolean>?>(null) }
    val nowMinute = remember { TimeUtil.minuteOfDay(System.currentTimeMillis()) }

    val preview: MinuteRange? = resizing?.let { (rg, end) -> Ranges.resize(rg, end, sweep) } ?: dragStart?.let { s ->
        when {
            sweep > 0 -> MinuteRange(s, (s + sweep).mod(DAY))
            sweep < 0 -> MinuteRange((s + sweep).mod(DAY), s)
            else -> null
        }
    }

    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val radius = min(size.width, size.height) / 2f
                    // Inner area scrolls the page
                    if ((down.position - c).getDistance() < radius * 0.55f) return@awaitEachGesture
                    // Tangential draws, radial scrolls
                    val slop = viewConfiguration.touchSlop
                    var tapped = true
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if (!ch.pressed) break
                        if (ch.isConsumed) return@awaitEachGesture
                        val move = ch.position - down.position
                        if (move.getDistance() > slop) {
                            val radial = (down.position - c).let { it / it.getDistance() }
                            val along = abs(move.x * radial.x + move.y * radial.y)
                            if (along > move.getDistance() * 0.7f) return@awaitEachGesture
                            tapped = false
                            ch.consume()
                            break
                        }
                    }
                    val startExact = minuteAt(down.position - c)
                    if (tapped) {
                        val minute = startExact.toInt().coerceIn(0, DAY - 1)
                        latestRanges.firstOrNull { it.contains(minute) }?.let(remove)
                        return@awaitEachGesture
                    }
                    // Drag from a range end resizes it
                    val handle = handleAt(latestRanges, startExact)
                    val start = snap(startExact)
                    var last = startExact
                    var acc = 0f
                    var moved = false
                    if (handle != null) resizing = handle else dragStart = start
                    sweep = 0
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val m = minuteAt(ch.position - c)
                        var delta = m - last
                        if (delta > DAY / 2) delta -= DAY
                        if (delta < -DAY / 2) delta += DAY
                        acc = (acc + delta).coerceIn(-DAY.toFloat(), DAY.toFloat())
                        last = m
                        if (abs(acc) >= SNAP / 2f) moved = true
                        sweep = (acc / SNAP).roundToInt() * SNAP
                        ch.consume()
                    }
                    val s = sweep
                    dragStart = null
                    resizing = null
                    sweep = 0
                    if (handle != null) {
                        if (moved && s != 0) resize(handle.first, Ranges.resize(handle.first, handle.second, s))
                    } else if (moved && s != 0) {
                        add(if (s > 0) MinuteRange(start, (start + s).mod(DAY)) else MinuteRange((start + s).mod(DAY), start))
                    }
                }
            },
        ) {
            val c = center
            val radius = size.minDimension / 2f
            val ringW = radius * 0.17f
            val ringR = radius - ringW / 2f - 2.dp.toPx()

            drawCircle(track, ringR, c, style = Stroke(ringW))
            val resized = resizing?.first
            ranges.forEach { if (it != resized) drawRange(it, red, c, ringR, ringW) }
            preview?.let { drawRange(it, red.copy(alpha = 0.55f), c, ringR, ringW) }
            // Range end handles
            if (resized == null) ranges.filter { it.length < DAY }.forEach { rg ->
                listOf(rg.start, rg.end).forEach { m ->
                    val a = Math.toRadians(m / 4.0)
                    drawCircle(surface, ringW * 0.2f, c + Offset(sin(a).toFloat(), -cos(a).toFloat()) * ringR)
                }
            }

            // Hour ticks and numbers
            val tickOuter = ringR - ringW / 2f - 3.dp.toPx()
            val labelR = tickOuter - 18.dp.toPx()
            for (h in 0 until 24) {
                val a = Math.toRadians(h * 15.0)
                val dir = Offset(sin(a).toFloat(), -cos(a).toFloat())
                val long = h % 6 == 0
                val len = if (long) 7.dp.toPx() else 4.dp.toPx()
                drawLine(tick, c + dir * tickOuter, c + dir * (tickOuter - len), if (long) 2.dp.toPx() else 1.dp.toPx(), StrokeCap.Round)
                val lbl = hourLabels[h]
                val p = c + dir * labelR
                drawText(lbl, topLeft = Offset(p.x - lbl.size.width / 2f, p.y - lbl.size.height / 2f))
            }

            // Current time marker
            val na = Math.toRadians(nowMinute / 4.0)
            val np = c + Offset(sin(na).toFloat(), -cos(na).toFloat()) * ringR
            drawCircle(surface, ringW * 0.32f, np)
            drawCircle(primary, ringW * 0.22f, np)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val shown = preview
            if (shown != null) {
                Text(
                    "${TimeUtil.formatClock(shown.start)} – ${if (shown.end == 0 || shown.end == DAY) "24:00" else TimeUtil.formatClock(shown.end)}",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = red,
                )
            } else {
                val total = Ranges.toMask(ranges).count { it }
                Text(
                    TimeUtil.formatDuration(ctx, total * 60_000L),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = if (total > 0) red else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(totalLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun DrawScope.drawRange(r: MinuteRange, color: Color, c: Offset, ringR: Float, ringW: Float) {
    drawArc(
        color = color,
        startAngle = r.start / 4f - 90f,
        sweepAngle = r.length / 4f,
        useCenter = false,
        topLeft = Offset(c.x - ringR, c.y - ringR),
        size = Size(ringR * 2, ringR * 2),
        style = Stroke(ringW, cap = StrokeCap.Butt),
    )
}
