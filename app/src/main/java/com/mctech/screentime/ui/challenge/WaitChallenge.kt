package com.mctech.screentime.ui.challenge

import android.os.SystemClock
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mctech.screentime.R
import kotlinx.coroutines.delay

/** Countdown challenge */
@Composable
fun WaitChallenge(minutes: Int, onDone: () -> Unit) {
    val view = LocalView.current
    val totalMs = minutes * 60_000L
    val endAt = remember { SystemClock.elapsedRealtime() + totalMs }
    var left by remember { mutableLongStateOf(totalMs) }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) {
        while (true) {
            left = (endAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            if (left == 0L) break
            delay(250)
        }
        onDone()
    }

    val secs = (left + 999) / 1000
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(stringResource(R.string.wait_title, minutes), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { 1f - left.toFloat() / totalMs },
                modifier = Modifier.size(220.dp),
                strokeWidth = 14.dp,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Text(
                "%d:%02d".format(secs / 60, secs % 60),
                fontSize = 48.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            stringResource(R.string.wait_hint), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}
