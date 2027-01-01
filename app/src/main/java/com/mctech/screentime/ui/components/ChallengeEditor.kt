package com.mctech.screentime.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mctech.screentime.R
import com.mctech.screentime.data.ChallengeConfig
import com.mctech.screentime.data.Difficulty
import com.mctech.screentime.data.TextLength

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    icon: ((T) -> ImageVector)? = null,
    onSelect: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            SegmentedButton(
                selected = o == selected,
                onClick = { onSelect(o) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = { if (icon != null) Icon(icon(o), null, Modifier.size(18.dp)) else SegmentedButtonDefaults.Icon(o == selected) },
            ) { Text(label(o)) }
        }
    }
}

@Composable
private fun ToggleHeader(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
    )
}

@Composable
fun difficultyLabel(d: Difficulty) = stringResource(
    when (d) { Difficulty.EASY -> R.string.easy; Difficulty.MEDIUM -> R.string.medium; Difficulty.HARD -> R.string.hard }
)

@Composable
fun lengthLabel(l: TextLength) = stringResource(
    when (l) { TextLength.SHORT -> R.string.short_; TextLength.MEDIUM -> R.string.medium; TextLength.LONG -> R.string.long_ }
)

/** Chosen challenges in one line */
@Composable
fun challengeSummary(config: ChallengeConfig, hasBarcodes: Boolean): String {
    val names = buildList {
        if (config.waitEnabled) add(stringResource(R.string.ch_wait))
        if (config.textEnabled) add(stringResource(R.string.ch_text))
        if (config.mathEnabled) add(stringResource(R.string.ch_math))
        if (config.stepsEnabled) add(stringResource(R.string.ch_walk))
        if (config.usable(hasBarcodes).barcodeEnabled) add(stringResource(R.string.ch_barcode))
    }
    return if (names.isEmpty()) stringResource(R.string.ch_none_short) else names.joinToString(", ")
}

@Composable
fun ChallengeEditor(
    config: ChallengeConfig,
    barcodeCount: Int,
    onChange: (ChallengeConfig) -> Unit,
    emptyNote: String = stringResource(R.string.ch_none_warning),
    emptyIsWarning: Boolean = true,
    onManageBarcodes: () -> Unit,
) {
    val hasBarcodes = barcodeCount > 0
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ToggleHeader(Icons.Rounded.HourglassTop, stringResource(R.string.ch_wait), null, config.waitEnabled) {
            onChange(config.copy(waitEnabled = it, waitMinutes = config.waitMinutes.coerceAtLeast(ChallengeConfig.MIN_WAIT_MINUTES)))
        }
        if (config.waitEnabled) {
            val waitFmt = stringResource(R.string.ch_wait_value)
            LabeledStepper(
                stringResource(R.string.ch_wait_minutes), config.waitMinutes.coerceAtLeast(ChallengeConfig.MIN_WAIT_MINUTES),
                { onChange(config.copy(waitMinutes = it)) }, ChallengeConfig.MIN_WAIT_MINUTES, 120,
                format = { waitFmt.format(it) },
            )
        }
        HorizontalDivider()
        ToggleHeader(Icons.Rounded.Keyboard, stringResource(R.string.ch_text), null, config.textEnabled) {
            onChange(config.copy(textEnabled = it))
        }
        if (config.textEnabled) {
            Segmented(TextLength.entries, config.textLength, { lengthLabel(it) }) { onChange(config.copy(textLength = it)) }
            LabeledStepper(stringResource(R.string.ch_text_count), config.textCount, { onChange(config.copy(textCount = it)) }, 1, 10)
        }
        HorizontalDivider()
        ToggleHeader(Icons.Rounded.Calculate, stringResource(R.string.ch_math), null, config.mathEnabled) {
            onChange(config.copy(mathEnabled = it))
        }
        if (config.mathEnabled) {
            Segmented(Difficulty.entries, config.mathDifficulty, { difficultyLabel(it) }) { onChange(config.copy(mathDifficulty = it)) }
            LabeledStepper(stringResource(R.string.ch_question_count), config.mathCount, { onChange(config.copy(mathCount = it)) }, 1, 20)
        }
        HorizontalDivider()
        ToggleHeader(Icons.AutoMirrored.Rounded.DirectionsWalk, stringResource(R.string.ch_walk), null, config.stepsEnabled) {
            onChange(config.copy(stepsEnabled = it))
        }
        if (config.stepsEnabled) {
            LabeledStepper(stringResource(R.string.ch_steps), config.steps, { onChange(config.copy(steps = it)) }, 10, 5000, 10)
        }
        HorizontalDivider()
        // Needs a registered barcode
        ToggleHeader(
            Icons.Rounded.QrCodeScanner, stringResource(R.string.ch_barcode),
            if (hasBarcodes) stringResource(R.string.ch_barcode_count, barcodeCount) else stringResource(R.string.ch_barcode_none),
            config.usable(hasBarcodes).barcodeEnabled, enabled = hasBarcodes,
        ) { onChange(config.copy(barcodeEnabled = it)) }
        TextButton(onClick = onManageBarcodes) { Text(stringResource(R.string.manage_barcodes)) }
        if (config.usable(hasBarcodes).isEmpty) {
            Text(
                emptyNote, style = MaterialTheme.typography.bodySmall,
                color = if (emptyIsWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
