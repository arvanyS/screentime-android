package com.mctech.screentime.ui.sleep

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.service.DisplayCaps
import com.mctech.screentime.ui.components.SectionCard

private const val PLATFORM_TOOLS = "https://developer.android.com/tools/releases/platform-tools"

/** Step-by-step ADB grant */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdbGuideScreen(nav: NavController) {
    val ctx = LocalContext.current
    val command = remember { "adb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS" }
    var granted by remember { mutableStateOf(DisplayCaps.hasSecureSettings(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = DisplayCaps.hasSecureSettings(ctx) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.guide_title)) },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val cs = MaterialTheme.colorScheme
            Surface(shape = MaterialTheme.shapes.large, color = if (granted) cs.primaryContainer else cs.errorContainer) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    val fg = if (granted) cs.onPrimaryContainer else cs.onErrorContainer
                    Icon(if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, tint = fg)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(if (granted) R.string.guide_status_ok else R.string.guide_status_missing),
                        fontWeight = FontWeight.SemiBold, color = fg,
                    )
                }
            }
            Text(stringResource(R.string.guide_intro), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)

            Step(1, R.string.guide_step1_title, R.string.guide_step1_text) {
                OutlinedButton(onClick = {
                    Permissions.open(ctx, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                }) { Text(stringResource(R.string.guide_step1_button)) }
            }
            Step(2, R.string.guide_step2_title, R.string.guide_step2_text) {
                OutlinedButton(onClick = {
                    Permissions.open(ctx, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                }) { Text(stringResource(R.string.guide_step2_button)) }
            }
            Step(3, R.string.guide_step3_title, R.string.guide_step3_text) {
                OutlinedButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PLATFORM_TOOLS))) }
                }) { Text(stringResource(R.string.guide_step3_button)) }
            }
            Step(4, R.string.guide_step4_title, R.string.guide_step4_text)
            Step(5, R.string.guide_step5_title, R.string.guide_step5_text) {
                Surface(shape = MaterialTheme.shapes.small, color = cs.surfaceContainerHighest) {
                    SelectionContainer {
                        Text(
                            command, Modifier.fillMaxWidth().padding(12.dp),
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = {
                        ctx.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("adb", command))
                        // Android 13+ shows its own notice
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Toast.makeText(ctx, R.string.guide_copied, Toast.LENGTH_SHORT).show()
                        }
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.guide_copy))
                    }
                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, command)
                        runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.guide_share))
                    }
                }
                Text(stringResource(R.string.guide_step5_ps), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Step(6, R.string.guide_step6_title, R.string.guide_step6_text)
        }
    }
}

@Composable
private fun Step(n: Int, title: Int, text: Int, extra: @Composable () -> Unit = {}) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(n.toString(), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
        extra()
    }
}
