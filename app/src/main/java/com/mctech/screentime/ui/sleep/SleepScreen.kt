package com.mctech.screentime.ui.sleep

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.Days
import com.mctech.screentime.data.Ranges
import com.mctech.screentime.data.SleepConfig
import com.mctech.screentime.domain.SleepSchedule
import com.mctech.screentime.graph
import com.mctech.screentime.service.DisplayCaps
import com.mctech.screentime.service.SleepPreview
import com.mctech.screentime.ui.Routes
import com.mctech.screentime.ui.components.DayChips
import com.mctech.screentime.ui.LocalGuard
import com.mctech.screentime.ui.components.ChallengeEditor
import com.mctech.screentime.ui.components.FoldCard
import com.mctech.screentime.ui.components.NoChallengeDialog
import com.mctech.screentime.ui.components.challengeSummary
import com.mctech.screentime.ui.rule.ForbiddenClock
import com.mctech.screentime.ui.rule.RangeChips
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** [draft] null = nothing changed */
@Composable
fun SleepScreen(nav: NavController, draft: SleepConfig?, onDraft: (SleepConfig?) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val guard = LocalGuard.current
    val barcodes by g.guard.barcodes.collectAsStateWithLifecycle(emptyList())
    val s by g.settings.settings.collectAsStateWithLifecycle()
    val saved = s.sleep
    val cfg = draft ?: saved
    val editing by rememberUpdatedState(cfg)
    var secure by remember { mutableStateOf(DisplayCaps.hasSecureSettings(ctx)) }
    var service by remember { mutableStateOf(Permissions.hasAccessibility(ctx)) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        secure = DisplayCaps.hasSecureSettings(ctx)
        service = Permissions.hasAccessibility(ctx)
        tick++
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { SleepPreview.stop() }
    DisposableEffect(Unit) { onDispose { SleepPreview.stop() } }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { delay(30_000); tick++ }
        }
    }

    fun change(transform: (SleepConfig) -> SleepConfig) = onDraft(transform(editing).takeIf { it != saved })

    fun store(new: SleepConfig) {
        g.settings.update { it.copy(sleep = new) }
        onDraft(null)
        Toast.makeText(ctx, R.string.rule_saved, Toast.LENGTH_SHORT).show()
    }

    /** Challenge when loosening, plus a wait when turning off */
    fun saveChecked() {
        val removal = cfg.turnsOff(saved)
        if (removal || (!saved.challenge.isEmpty && cfg.isLooserThan(saved))) {
            val title = if (removal) R.string.sleep_challenge_off_title else R.string.sleep_challenge_title
            guard.challenge(ctx.getString(title), saved.challenge, removal) { store(cfg) }
        } else store(cfg)
    }

    var confirmNoChallenge by remember { mutableStateOf(false) }
    if (confirmNoChallenge) NoChallengeDialog(onDismiss = { confirmNoChallenge = false }) { confirmNoChallenge = false; saveChecked() }

    Box(modifier.fillMaxSize()) {
        SleepSections(nav, cfg, saved, secure, service, tick, barcodes.size, ::change)
        if (draft != null) FloatingActionButton(
            onClick = { if (cfg.active && cfg.challenge.isEmpty) confirmNoChallenge = true else saveChecked() },
            shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Rounded.Check, stringResource(R.string.save)) }
    }
}

@Composable
private fun SleepSections(
    nav: NavController,
    cfg: SleepConfig,
    saved: SleepConfig,
    secure: Boolean,
    service: Boolean,
    tick: Int,
    barcodeCount: Int,
    change: ((SleepConfig) -> SleepConfig) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        // Room for the save button
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                stringResource(R.string.sleep_title), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }

        if (!service) item { ServiceWarning { nav.navigate(Routes.PERMISSIONS) } }

        item { StatusCard(cfg, saved, secure, tick) { on -> change { it.copy(enabled = on) } } }

        item {
            FoldCard(stringResource(R.string.sleep_effects), Icons.Rounded.Contrast, summary = effectsSummary(cfg, secure)) {
                EffectRow(
                    Icons.Rounded.FilterBAndW, stringResource(R.string.sleep_grayscale), cfg.grayscale,
                    { v -> change { it.copy(grayscale = v) } },
                    subtitle = stringResource(if (secure) R.string.sleep_grayscale_hint else R.string.sleep_needs_adb),
                    enabled = secure || cfg.grayscale,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                EffectRow(Icons.Rounded.BrightnessLow, stringResource(R.string.sleep_dim), cfg.dimEnabled, { v -> change { it.copy(dimEnabled = v) } })
                GradientSlider(
                    cfg.dimLevel, SleepConfig.MIN_DIM, SleepConfig.MAX_DIM, DIM_COLORS, DIM_DOT, cfg.dimEnabled,
                    onMove = { SleepPreview.hold(cfg.copy(dimLevel = it)) },
                ) { v ->
                    SleepPreview.release(cfg.copy(dimLevel = v))
                    change { it.copy(dimLevel = v) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                EffectRow(Icons.Rounded.Thermostat, stringResource(R.string.sleep_warm), cfg.warmEnabled, { v -> change { it.copy(warmEnabled = v) } })
                GradientSlider(
                    cfg.warmLevel, 0, SleepConfig.MAX_WARM, WARM_COLORS, WARM_DOT, cfg.warmEnabled,
                    onMove = { SleepPreview.hold(cfg.copy(warmLevel = it)) },
                ) { v ->
                    SleepPreview.release(cfg.copy(warmLevel = v))
                    change { it.copy(warmLevel = v) }
                }
                Spacer(Modifier.height(4.dp))
                PreviewButton(cfg, enabled = service && effective(cfg, secure))
            }
        }

        item {
            FoldCard(
                stringResource(R.string.sleep_hours), Icons.Rounded.Schedule,
                initiallyOpen = false, summary = hoursSummary(cfg),
            ) { HoursContent(cfg, change) }
        }

        item {
            FoldCard(stringResource(R.string.rule_challenges), Icons.Rounded.Extension, summary = challengeSummary(cfg.challenge, barcodeCount > 0)) {
                Text(
                    stringResource(R.string.sleep_challenges_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChallengeEditor(
                    cfg.challenge, barcodeCount, { c -> change { it.copy(challenge = c) } },
                    emptyNote = stringResource(R.string.sleep_challenges_none), emptyIsWarning = false,
                ) { nav.navigate(Routes.BARCODES) }
            }
        }
    }
}

/** Has a visible effect */
private fun effective(cfg: SleepConfig, secure: Boolean) = (cfg.grayscale && secure) || cfg.dimEnabled || cfg.warmEnabled

@Composable
private fun StatusCard(cfg: SleepConfig, saved: SleepConfig, secure: Boolean, tick: Int, onToggle: (Boolean) -> Unit) {
    val days = stringArrayResource(R.array.weekdays_short)
    val (title, detail) = remember(saved, tick) {
        val now = System.currentTimeMillis()
        val on = SleepSchedule.isOn(saved, now)
        val next = SleepSchedule.nextChange(saved, now)
        val at = next?.let {
            val clock = TimeUtil.formatClock(TimeUtil.minuteOfDay(it))
            if (it - now < 24 * 3_600_000L) clock else "${days[TimeUtil.weekdayIndex(TimeUtil.dayOf(it))]} $clock"
        }
        when {
            !saved.enabled -> R.string.sleep_state_off to null
            on -> R.string.sleep_state_on to at?.let { R.string.sleep_ends to it }
            else -> R.string.sleep_state_waiting to at?.let { R.string.sleep_starts to it }
        }
    }
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = cs.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.sleep_status_label), style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer)
                    Text(
                        stringResource(title), style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer,
                    )
                    detail?.let { (res, at) ->
                        Text(stringResource(res, at), style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = cfg.enabled, onCheckedChange = onToggle)
            }
            val hint = when {
                cfg != saved -> R.string.sleep_unsaved
                !cfg.enabled -> R.string.sleep_disabled_hint
                !effective(cfg, secure) -> R.string.sleep_no_effect
                else -> null
            }
            hint?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = cs.onPrimaryContainer) }
        }
    }
}

private val DIM_COLORS = listOf(0f to Color(0xFFF5F5F5), 0.55f to Color(0xFF9A9AA0), 1f to Color(0xFF2C2C30))
private val DIM_DOT = Color(0xFF9A9AA0)
private val WARM_COLORS = listOf(0f to Color(0xFFEEF1FF), 0.35f to Color(0xFFFFE6C4), 0.7f to Color(0xFFFFB872), 1f to Color(0xFFFF8A3D))
private val WARM_DOT = Color(0xFFFFB872)

@Composable
private fun EffectRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        }
        if (subtitle != null) Text(
            subtitle, Modifier.padding(start = 32.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Gradient slider, step 5 */
@Composable
private fun GradientSlider(
    value: Int,
    min: Int,
    max: Int,
    colors: List<Pair<Float, Color>>,
    dot: Color,
    enabled: Boolean,
    onMove: (Int) -> Unit,
    onCommit: (Int) -> Unit,
) {
    var v by remember(value) { mutableIntStateOf(value) }
    val move by rememberUpdatedState(onMove)
    val commit by rememberUpdatedState(onCommit)
    val fade by animateFloatAsState(if (enabled) 1f else 0.35f, label = "fade")
    val track = 26.dp
    val knob = 30.dp
    val radiusPx = with(LocalDensity.current) { (track / 2).toPx() }
    fun valueAt(x: Float, width: Int): Int {
        val f = ((x - radiusPx) / (width - 2 * radiusPx)).coerceIn(0f, 1f)
        return (((min + f * (max - min)) / 5f).roundToInt() * 5).coerceIn(min, max)
    }
    val input = if (!enabled) Modifier else Modifier
        .pointerInput(min, max, value) { detectTapGestures { v = valueAt(it.x, size.width); commit(v) } }
        .pointerInput(min, max, value) {
            detectHorizontalDragGestures(
                onDragStart = { v = valueAt(it.x, size.width); move(v) },
                onDragEnd = { commit(v) },
                onDragCancel = { commit(v) },
            ) { change, _ ->
                change.consume()
                val next = valueAt(change.position.x, size.width)
                if (next != v) { v = next; move(next) }
            }
        }
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(knob).padding(horizontal = 2.dp).alpha(fade)
            .semantics { stateDescription = "$v%" }.then(input),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth.toFloat()
        Box(
            Modifier.fillMaxWidth().height(track).clip(CircleShape)
                .background(Brush.horizontalGradient(*colors.toTypedArray())),
        )
        val f = (v - min) / (max - min).toFloat()
        val centerPx = radiusPx + (widthPx - 2 * radiusPx) * f
        val knobPx = with(density) { knob.toPx() }
        Box(
            Modifier.offset { IntOffset((centerPx - knobPx / 2).roundToInt(), 0) }
                .size(knob).shadow(2.dp, CircleShape).background(Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(10.dp).background(dot, CircleShape))
        }
    }
}

/** Sleep hours card body */
@Composable
private fun HoursContent(cfg: SleepConfig, change: ((SleepConfig) -> SleepConfig) -> Unit) {
    val cs = MaterialTheme.colorScheme
    ForbiddenClock(
        cfg.ranges,
        onAdd = { r -> change { it.copy(ranges = Ranges.add(it.ranges, r, it.days)) } },
        onRemove = { rm -> change { it.copy(ranges = it.ranges - rm) } },
        onResize = { old, new ->
            change {
                val rest = it.ranges - old
                it.copy(ranges = if (new == null) rest else Ranges.add(rest, new, it.days))
            }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        color = cs.primary,
        totalLabel = stringResource(R.string.sleep_total),
    )
    RangeChips(
        cfg.ranges,
        emptyText = stringResource(R.string.sleep_hours_empty),
        container = cs.primaryContainer,
        content = cs.onPrimaryContainer,
    ) { rm -> change { it.copy(ranges = it.ranges - rm) } }
    Text(stringResource(R.string.sleep_hours_hint), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    DayChips(cfg.days) { d -> change { it.copy(days = d) } }
}

@Composable
private fun effectsSummary(cfg: SleepConfig, secure: Boolean): String {
    val names = buildList {
        if (cfg.grayscale && secure) add(stringResource(R.string.sleep_grayscale))
        if (cfg.dimEnabled) add(stringResource(R.string.sleep_dim))
        if (cfg.warmEnabled) add(stringResource(R.string.sleep_warm))
    }
    return if (names.isEmpty()) stringResource(R.string.sleep_effects_none) else names.joinToString(", ")
}

@Composable
private fun hoursSummary(cfg: SleepConfig): String {
    val names = stringArrayResource(R.array.weekdays_short)
    if (cfg.ranges.isEmpty()) return stringResource(R.string.sleep_hours_empty)
    val times = cfg.ranges.joinToString(", ") {
        "${TimeUtil.formatClock(it.start)} – ${if (it.end == 0 || it.end == Ranges.DAY) "24:00" else TimeUtil.formatClock(it.end)}"
    }
    val days = when (cfg.days and Days.ALL) {
        Days.ALL -> stringResource(R.string.sleep_every_day)
        0 -> stringResource(R.string.sleep_no_days)
        else -> names.indices.filter { Days.has(cfg.days, it) }.joinToString(", ") { names[it] }
    }
    return "$times · $days"
}

@Composable
private fun PreviewButton(cfg: SleepConfig, enabled: Boolean) {
    val preview by SleepPreview.state.collectAsStateWithLifecycle()
    var left by remember { mutableIntStateOf(0) }
    LaunchedEffect(preview) {
        val until = preview?.takeIf { it.countdown }?.until ?: 0L
        while (true) {
            left = ((until - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
            if (left == 0) break
            delay(250)
        }
    }
    if (left > 0) {
        Button(onClick = { SleepPreview.stop() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sleep_previewing, left))
        }
    } else {
        FilledTonalButton(onClick = { SleepPreview.start(cfg) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.sleep_preview, SleepPreview.SECONDS))
        }
    }
}

@Composable
private fun ServiceWarning(onFix: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = cs.errorContainer) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null, tint = cs.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.sleep_service_off_title), fontWeight = FontWeight.SemiBold, color = cs.onErrorContainer)
                Text(stringResource(R.string.sleep_service_off_text), style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer)
            }
            Button(onClick = onFix) { Text(stringResource(R.string.fix)) }
        }
    }
}
