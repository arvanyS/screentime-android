package com.mctech.screentime.ui.challenge

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mctech.screentime.R

@Composable
fun WalkChallenge(target: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var steps by remember { mutableIntStateOf(0) }
    LaunchedEffect(steps) { if (steps >= target) onDone() }

    // Needed on Android 10+
    var granted by remember { mutableStateOf(hasActivityPermission(ctx)) }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; denied = !it }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasActivityPermission(ctx) }
    LaunchedEffect(Unit) {
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var available by remember { mutableStateOf(true) }
    if (granted) {
        DisposableEffect(Unit) {
            val stop = startStepTracking(ctx) { steps++ }
            available = stop != null
            onDispose { stop?.invoke() }
        }
    }

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(stringResource(R.string.walk_title, target), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (!granted) {
            Text(stringResource(R.string.walk_permission_needed), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Button(onClick = { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }) {
                Text(stringResource(R.string.grant))
            }
            if (denied) PermissionDeniedHelp(R.string.perm_path_activity)
            return@Column
        }
        if (!available) {
            Text(stringResource(R.string.walk_no_sensor), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            return@Column
        }
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { (steps.toFloat() / target).coerceIn(0f, 1f) },
                modifier = Modifier.size(220.dp),
                strokeWidth = 14.dp,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$steps", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("/ $target", style = MaterialTheme.typography.titleMedium)
            }
        }
        Text(
            stringResource(R.string.walk_hint), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}

private fun hasActivityPermission(ctx: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

/** Hardware step sensor, accelerometer fallback */
private fun startStepTracking(ctx: Context, onStep: () -> Unit): (() -> Unit)? {
    val sm = ctx.getSystemService(SensorManager::class.java) ?: return null
    val detector = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    val listener: SensorEventListener
    val sensor: Sensor
    when {
        detector != null -> {
            sensor = detector
            listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) = repeat(e.values[0].toInt().coerceAtLeast(1)) { onStep() }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
        }
        counter != null -> {
            sensor = counter
            listener = object : SensorEventListener {
                private var base = -1f
                private var credited = 0
                override fun onSensorChanged(e: SensorEvent) {
                    val total = e.values[0]
                    if (base < 0f) { base = total; return }
                    val walked = (total - base).toInt()
                    repeat((walked - credited).coerceAtLeast(0)) { onStep() }
                    credited = maxOf(credited, walked)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
        }
        else -> {
            sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return null
            val walk = WalkDetector(onStep)
            listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) = walk.feed(e.values[0], e.values[1], e.values[2], e.timestamp / 1_000_000L)
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
        }
    }
    val delay = if (sensor.type == Sensor.TYPE_ACCELEROMETER) SensorManager.SENSOR_DELAY_GAME else SensorManager.SENSOR_DELAY_FASTEST
    sm.registerListener(listener, sensor, delay)
    return { sm.unregisterListener(listener) }
}
