package com.mctech.screentime.ui.challenge

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mctech.screentime.BuildConfig
import com.mctech.screentime.R
import com.mctech.screentime.data.ChallengeConfig
import com.mctech.screentime.data.Difficulty
import com.mctech.screentime.data.TextLength
import kotlinx.coroutines.delay

sealed interface ChallengeStep {
    data class MathStep(val difficulty: Difficulty, val count: Int) : ChallengeStep
    data class TextStep(val length: TextLength, val count: Int) : ChallengeStep
    data class WalkStep(val steps: Int) : ChallengeStep
    data object BarcodeStep : ChallengeStep
    data class WaitStep(val minutes: Int) : ChallengeStep
    data object ConfirmStep : ChallengeStep
}

/** [removal] adds the final wait */
fun buildSteps(config: ChallengeConfig, hasBarcodes: Boolean, removal: Boolean = false): List<ChallengeStep> {
    val steps = buildList {
        if (config.waitEnabled) add(ChallengeStep.WaitStep(config.waitMinutes.coerceAtLeast(ChallengeConfig.MIN_WAIT_MINUTES)))
        if (config.textEnabled) add(ChallengeStep.TextStep(config.textLength, config.textCount))
        if (config.mathEnabled) add(ChallengeStep.MathStep(config.mathDifficulty, config.mathCount))
        if (config.stepsEnabled) add(ChallengeStep.WalkStep(config.steps))
        if (config.barcodeEnabled && hasBarcodes) add(ChallengeStep.BarcodeStep)
        // Barcode lost: never a free pass
        val barcodeLost = isEmpty() && config.barcodeEnabled
        if (removal || barcodeLost) add(ChallengeStep.WaitStep(ChallengeConfig.REMOVAL_WAIT_MINUTES))
    }
    return steps.ifEmpty { listOf(ChallengeStep.ConfirmStep) }
}

/** Runs challenge steps in order */
@Composable
fun ChallengeFlow(
    title: String,
    steps: List<ChallengeStep>,
    onSolved: () -> Unit,
    onCancel: () -> Unit,
    onStepsWalked: (Int) -> Unit = {},
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps.getOrNull(index)
    LaunchedEffect(step) { if (step == null) onSolved() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.challenge_progress, (index + 1).coerceAtMost(steps.size), steps.size),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel)) }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { index.toFloat() / steps.size },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            Column(Modifier.weight(1f)) {
                AnimatedContent(targetState = index, label = "step") { i ->
                    val next = { index = i + 1 }
                    when (val s = steps.getOrNull(i)) {
                        is ChallengeStep.MathStep -> MathChallenge(s.difficulty, s.count, next)
                        is ChallengeStep.TextStep -> TextChallenge(s.length, s.count, next)
                        is ChallengeStep.WalkStep -> WalkChallenge(s.steps) { onStepsWalked(s.steps); next() }
                        ChallengeStep.BarcodeStep -> BarcodeChallenge(next)
                        is ChallengeStep.WaitStep -> WaitChallenge(s.minutes, next)
                        ChallengeStep.ConfirmStep -> ConfirmChallenge(next)
                        null -> Unit
                    }
                }
            }
            if (BuildConfig.DEBUG) {
                TextButton(onClick = { index++ }, modifier = Modifier.align(Alignment.End)) { Text("Skip (debug)") }
            }
        }
    }
}

@Composable
private fun ConfirmChallenge(onDone: () -> Unit) {
    var left by remember { mutableIntStateOf(10) }
    LaunchedEffect(Unit) {
        while (left > 0) { delay(1000); left-- }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.challenge_confirm_text), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onDone, enabled = left == 0, modifier = Modifier.fillMaxWidth()) {
            Text(if (left > 0) stringResource(R.string.challenge_wait, left) else stringResource(R.string.challenge_confirm))
        }
    }
}
