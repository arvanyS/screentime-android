package com.mctech.screentime.ui.block

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mctech.screentime.R
import com.mctech.screentime.data.BlockReason

data class BlockModel(
    val label: String,
    val reason: BlockReason,
    val extraEnabled: Boolean,
    val extraMinutes: Int,
    val extraLeft: Int,
)

@Composable
fun reasonText(reason: BlockReason): String = stringResource(
    when (reason) {
        BlockReason.SCHEDULE -> R.string.reason_schedule
        BlockReason.DAILY_TIME -> R.string.reason_daily_time
        BlockReason.WEEKLY_TIME -> R.string.reason_weekly_time
        BlockReason.DAILY_LAUNCHES -> R.string.reason_daily_launches
        BlockReason.WEEKLY_LAUNCHES -> R.string.reason_weekly_launches
    }
)

@Composable
private fun OverlayScaffold(icon: ImageVector, title: String, message: String, buttons: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(96.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            buttons()
        }
    }
}

@Composable
fun BlockScreen(model: BlockModel, onHome: () -> Unit, onUnlock: () -> Unit) {
    val isLaunch = model.reason == BlockReason.DAILY_LAUNCHES || model.reason == BlockReason.WEEKLY_LAUNCHES
    OverlayScaffold(
        icon = Icons.Rounded.HourglassBottom,
        title = stringResource(R.string.block_title, model.label),
        message = reasonText(model.reason),
    ) {
        Button(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.block_home)) }
        when {
            !model.extraEnabled -> FilledTonalButton(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.block_unlock_today))
            }
            model.extraLeft > 0 -> FilledTonalButton(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (isLaunch) stringResource(R.string.block_extra_launch, model.extraLeft)
                    else stringResource(R.string.block_extra_time, model.extraMinutes, model.extraLeft)
                )
            }
            else -> Text(
                stringResource(R.string.block_extra_none), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun ProtectionScreen(onBack: () -> Unit, onSolve: () -> Unit) {
    OverlayScaffold(
        icon = Icons.Rounded.Shield,
        title = stringResource(R.string.protect_title),
        message = stringResource(R.string.protect_message),
    ) {
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.protect_back)) }
        FilledTonalButton(onClick = onSolve, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.protect_solve)) }
    }
}

@Composable
fun reasonShort(reason: BlockReason): String = stringResource(
    when (reason) {
        BlockReason.SCHEDULE -> R.string.short_schedule
        BlockReason.DAILY_TIME, BlockReason.WEEKLY_TIME -> R.string.short_time
        BlockReason.DAILY_LAUNCHES, BlockReason.WEEKLY_LAUNCHES -> R.string.short_launches
    }
)
