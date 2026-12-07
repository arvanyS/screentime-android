package com.mctech.screentime.ui.challenge

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.mctech.screentime.R

@Composable
fun WalkChallenge(target: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var steps by remember { mutableIntStateOf(0) }
    LaunchedEffect(steps) { if (steps >= target) onDone() }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    DisposableEffect(Unit) {
        val stop = startStepTracking(ctx) { steps++ }
        onDispose { stop() }
    }

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(stringResource(R.string.walk_title, target), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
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

private fun startStepTracking(ctx: Context, onStep: () -> Unit): () -> Unit {
    val sm = ctx.getSystemService(SensorManager::class.java) ?: return {}
    val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return {}
    val detector = WalkDetector(onStep)
    val listener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) = detector.feed(e.values[0], e.values[1], e.values[2], e.timestamp / 1_000_000L)
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }
    sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
    return { sm.unregisterListener(listener) }
}
