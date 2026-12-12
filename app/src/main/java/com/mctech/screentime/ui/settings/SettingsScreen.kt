package com.mctech.screentime.ui.settings

import android.app.StatusBarManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.mctech.screentime.ui.components.CheckRow
import com.mctech.screentime.ui.components.NumberRow
import kotlinx.coroutines.delay
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mctech.screentime.AppControl
import com.mctech.screentime.BuildConfig
import com.mctech.screentime.R
import com.mctech.screentime.data.AppSettings
import com.mctech.screentime.data.ThemeMode
import com.mctech.screentime.domain.RuleEngine
import com.mctech.screentime.graph
import com.mctech.screentime.service.QuickTileService
import com.mctech.screentime.ui.LocalGuard
import com.mctech.screentime.ui.Routes
import com.mctech.screentime.ui.components.SectionCard
import com.mctech.screentime.ui.components.SwitchRow
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(nav: NavController, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val guard = LocalGuard.current
    val scope = rememberCoroutineScope()
    val s by g.settings.settings.collectAsStateWithLifecycle()
    var tileAdded by remember { mutableStateOf(g.state.tileAdded) }
    var confirmStrict by remember { mutableStateOf(false) }
    var includeStats by remember { mutableStateOf(true) }
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tileAdded = g.state.tileAdded }

    var rev by remember { mutableIntStateOf(0) }
    // Compare with settings at open
    var baseline by remember { mutableStateOf(g.settings.current) }
    fun change(transform: (AppSettings) -> AppSettings) {
        val old = g.settings.current
        val new = transform(old)
        if (new == old) return
        val loosens = RuleEngine.isLooser(baseline, new)
        guard.run(loosens, onCancel = { rev++ }) {
            g.settings.replace(new)
            if (loosens) baseline = new
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching { g.backup.export(uri, includeStats) }.isSuccess
            Toast.makeText(ctx, if (ok) R.string.backup_exported else R.string.backup_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmImport = uri
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                stringResource(R.string.tab_settings), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }

        item {
            SectionCard(stringResource(R.string.set_appearance), Icons.Rounded.Palette) {
                ChoiceRow(stringResource(R.string.set_theme)) {
                    ChoiceButton(s.theme == ThemeMode.SYSTEM, stringResource(R.string.theme_system), { change { it.copy(theme = ThemeMode.SYSTEM) } }) {
                        Icon(Icons.Rounded.BrightnessAuto, null)
                    }
                    ChoiceButton(s.theme == ThemeMode.LIGHT, stringResource(R.string.light), { change { it.copy(theme = ThemeMode.LIGHT) } }) {
                        Icon(Icons.Rounded.LightMode, null)
                    }
                    ChoiceButton(s.theme == ThemeMode.DARK, stringResource(R.string.dark), { change { it.copy(theme = ThemeMode.DARK) } }) {
                        Icon(Icons.Rounded.DarkMode, null)
                    }
                }
                ChoiceRow(stringResource(R.string.set_language)) {
                    listOf("" to null, "tr" to "\uD83C\uDDF9\uD83C\uDDF7", "en" to "\uD83C\uDDEC\uD83C\uDDE7").forEach { (tag, flag) ->
                        val desc = when (tag) { "tr" -> "Türkçe"; "en" -> "English"; else -> stringResource(R.string.lang_system) }
                        ChoiceButton(s.language == tag, desc, {
                            change { it.copy(language = tag) }
                            AppControl.applyLanguage(tag)
                        }) {
                            if (flag == null) Icon(Icons.Rounded.Language, null)
                            else Text(flag, fontSize = 22.sp)
                        }
                    }
                }
            }
        }

        item {
            SectionCard(stringResource(R.string.set_notifications), Icons.Rounded.Notifications) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.set_warn_before), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.set_warn_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(12.dp))
                    ThresholdsBox(s.warningThresholds, rev) { v -> change { it.copy(warningThresholds = v) } }
                }
                SwitchRow(stringResource(R.string.set_live_countdown), s.liveCountdown, { v -> change { it.copy(liveCountdown = v) } },
                    subtitle = stringResource(R.string.set_live_countdown_hint))
                SwitchRow(stringResource(R.string.set_launch_warning), s.launchWarning, { v -> change { it.copy(launchWarning = v) } })
            }
        }

        item {
            SectionCard(stringResource(R.string.set_extra_time), Icons.Rounded.AddCircle) {
                SwitchRow(stringResource(R.string.set_extra_enabled), s.extraTimeEnabled, { v -> change { it.copy(extraTimeEnabled = v) } },
                    subtitle = stringResource(if (s.extraTimeEnabled) R.string.set_extra_on_hint else R.string.set_extra_off_hint))
                if (s.extraTimeEnabled) {
                    NumberRow(stringResource(R.string.set_extra_amount), s.extraTimeMinutes, { v -> change { it.copy(extraTimeMinutes = v) } },
                        max = 240, min = 1, unit = stringResource(R.string.unit_min), syncKey = rev)
                    NumberRow(stringResource(R.string.set_extra_max), s.extraTimeDailyMax, { v -> change { it.copy(extraTimeDailyMax = v) } },
                        max = 50, min = 1, syncKey = rev)
                    SwitchRow(stringResource(R.string.set_extra_escalate), s.extraTimeEscalate, { v -> change { it.copy(extraTimeEscalate = v) } },
                        subtitle = stringResource(R.string.set_extra_escalate_hint))
                }
                NumberRow(stringResource(R.string.set_launch_grace), s.launchGraceSec, { v -> change { it.copy(launchGraceSec = v) } },
                    max = 3600, unit = stringResource(R.string.unit_sec), hint = stringResource(R.string.set_launch_grace_hint), syncKey = rev)
            }
        }

        item {
            SectionCard(stringResource(R.string.set_protection), Icons.Rounded.Shield) {
                SwitchRow(
                    stringResource(R.string.set_strict), s.strictMode,
                    { v -> if (v) confirmStrict = true else change { it.copy(strictMode = false) } },
                    subtitle = stringResource(R.string.set_strict_hint),
                )
                SettingsLink(Icons.Rounded.Security, stringResource(R.string.set_protection_challenge)) { nav.navigate(Routes.PROTECTION_CHALLENGE) }
            }
        }

        item {
            SectionCard(stringResource(R.string.set_privacy), Icons.Rounded.VisibilityOff) {
                val canRequestTile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                SwitchRow(
                    stringResource(R.string.set_hide_icon), s.hideIcon,
                    { v ->
                        fun applyHide() {
                            change { it.copy(hideIcon = v) }
                            AppControl.setLauncherIconVisible(ctx, !v)
                        }
                        if (!v || tileAdded) applyHide()
                        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            // Tile first: the way back in
                            requestTile(ctx) { added ->
                                if (added) {
                                    g.state.tileAdded = true
                                    tileAdded = true
                                    applyHide()
                                }
                            }
                        }
                    },
                    subtitle = stringResource(if (tileAdded) R.string.set_hide_icon_hint else R.string.set_hide_icon_need_tile),
                    enabled = tileAdded || s.hideIcon || canRequestTile,
                )
                if (!tileAdded && !canRequestTile) {
                    Text(stringResource(R.string.set_tile_manual), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            SectionCard(stringResource(R.string.set_barcodes), Icons.Rounded.QrCodeScanner) {
                SettingsLink(Icons.Rounded.QrCodeScanner, stringResource(R.string.manage_barcodes)) { nav.navigate(Routes.BARCODES) }
            }
        }

        item {
            SectionCard(stringResource(R.string.set_backup), Icons.Rounded.Backup) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = { exportLauncher.launch("screentime-backup-${LocalDate.now()}.json") }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.set_export), maxLines = 1)
                    }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.set_import), maxLines = 1)
                    }
                }
                CheckRow(stringResource(R.string.set_include_stats), includeStats, { includeStats = it })
            }
        }

        item {
            SectionCard(stringResource(R.string.set_permissions), Icons.Rounded.VerifiedUser) {
                SettingsLink(Icons.Rounded.VerifiedUser, stringResource(R.string.set_permissions_open)) { nav.navigate(Routes.PERMISSIONS) }
            }
        }

        item {
            Text(
                stringResource(R.string.set_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
    }

    if (confirmStrict) {
        AlertDialog(
            onDismissRequest = { confirmStrict = false },
            icon = { Icon(Icons.Rounded.Shield, null) },
            title = { Text(stringResource(R.string.strict_dialog_title)) },
            text = { Text(stringResource(R.string.strict_dialog_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmStrict = false
                    change { it.copy(strictMode = true) }
                }) { Text(stringResource(R.string.enable)) }
            },
            dismissButton = { TextButton(onClick = { confirmStrict = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    confirmImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmImport = null },
            title = { Text(stringResource(R.string.import_dialog_title)) },
            text = { Text(stringResource(R.string.import_dialog_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = null
                    scope.launch {
                        val backup = runCatching { g.backup.read(uri) }.getOrNull()
                        if (backup == null) {
                            Toast.makeText(ctx, R.string.backup_invalid, Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        // Loosening import needs the challenge
                        val loosens = runCatching { g.backup.loosens(backup) }.getOrDefault(true)
                        guard.run(loosens) {
                            scope.launch {
                                val result = runCatching { g.backup.apply(backup) }
                                result.getOrNull()?.let { AppControl.applyLanguage(g.settings.current.language) }
                                Toast.makeText(
                                    ctx,
                                    result.fold({ ctx.getString(R.string.backup_imported, it) }, { ctx.getString(R.string.backup_invalid) }),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    }
                }) { Text(stringResource(R.string.set_import)) }
            },
            dismissButton = { TextButton(onClick = { confirmImport = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SettingsLink(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    )
}

@Composable
private fun ChoiceRow(title: String, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun ChoiceButton(selected: Boolean, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.size(46.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** Warning thresholds input */
@Composable
private fun ThresholdsBox(values: List<Int>, syncKey: Any, onCommit: (List<Int>) -> Unit) {
    fun fmt(v: List<Int>) = v.joinToString(", ")
    fun parse(t: String) = t.split(',', ' ', ';').mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 1..240 }.distinct().sortedDescending().take(6)
    var text by remember { mutableStateOf(fmt(values)) }
    LaunchedEffect(values, syncKey) { text = fmt(values) }
    val commitNow by rememberUpdatedState(onCommit)
    val focus = LocalFocusManager.current
    fun commit() {
        val v = parse(text)
        if (v != values) commitNow(v) else text = fmt(v)
    }
    LaunchedEffect(text) {
        if (parse(text) != values) {
            delay(1_200)
            commit()
        }
    }
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.width(96.dp)) {
        BasicTextField(
            value = text,
            onValueChange = { t -> text = t.filter { it.isDigit() || it == ',' || it == ' ' }.take(24) },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit(); focus.clearFocus() }),
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp).onFocusChanged { if (!it.isFocused) commit() },
        )
    }
}

/** Requests the Quick Settings tile */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun requestTile(ctx: android.content.Context, onResult: (Boolean) -> Unit) {
    val sbm = ctx.getSystemService(StatusBarManager::class.java)
    runCatching {
        sbm.requestAddTileService(
            ComponentName(ctx, QuickTileService::class.java),
            ctx.getString(R.string.app_name),
            Icon.createWithResource(ctx, R.drawable.ic_tile),
            ctx.mainExecutor,
        ) { result ->
            onResult(
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            )
        }
    }.onFailure { onResult(false) }
}
