package com.mctech.screentime.ui.setup

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Adb
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.graph
import com.mctech.screentime.service.DisplayCaps

@Composable
fun PermissionsScreen(onboarding: Boolean, onBack: () -> Unit, onAdbGuide: () -> Unit = {}) {
    val ctx = LocalContext.current
    val g = ctx.graph
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    // Re-read on return
    val usage = remember(refresh) { Permissions.hasUsageAccess(ctx) }
    val access = remember(refresh) { Permissions.hasAccessibility(ctx) }
    val notif = remember(refresh) { Permissions.hasNotifications(ctx) }
    val battery = remember(refresh) { Permissions.ignoresBatteryOptimizations(ctx) }
    val secure = remember(refresh) { DisplayCaps.hasSecureSettings(ctx) }
    val autostart = remember(refresh) { g.state.xiaomiAutostartDone }
    val popup = remember(refresh) { g.state.xiaomiPopupDone }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            if (onboarding) {
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.RocketLaunch, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.setup_welcome), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.setup_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                Text(stringResource(R.string.set_permissions), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            PermissionCard(
                Icons.Rounded.DataUsage, stringResource(R.string.perm_usage), stringResource(R.string.perm_usage_desc),
                done = usage, required = true,
            ) { Permissions.open(ctx, Permissions.usageAccessIntent(ctx), android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }
        item {
            PermissionCard(
                Icons.Rounded.Accessibility, stringResource(R.string.perm_access), stringResource(R.string.perm_access_desc),
                done = access, required = true,
                extra = if (!access && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    {
                        Text(stringResource(R.string.perm_restricted_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { Permissions.open(ctx, Permissions.appDetailsIntent(ctx)) }) {
                            Text(stringResource(R.string.perm_open_app_info))
                        }
                    }
                } else null,
            ) { Permissions.open(ctx, Permissions.accessibilityIntent()) }
        }
        item {
            PermissionCard(
                Icons.Rounded.Notifications, stringResource(R.string.perm_notif), stringResource(R.string.perm_notif_desc),
                done = notif, required = false,
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else Permissions.open(ctx, Permissions.notificationSettingsIntent(ctx))
            }
        }
        item {
            PermissionCard(
                Icons.Rounded.BatteryChargingFull, stringResource(R.string.perm_battery), stringResource(R.string.perm_battery_desc),
                done = battery, required = false,
            ) { Permissions.open(ctx, Permissions.batteryIntent(ctx)) }
        }
        if (!onboarding) item {
            PermissionCard(
                Icons.Rounded.Adb, stringResource(R.string.sleep_adb_title),
                stringResource(if (secure) R.string.sleep_adb_granted else R.string.sleep_adb_missing),
                done = secure, required = false, action = stringResource(R.string.sleep_adb_open_guide), onOpen = onAdbGuide,
            )
        }
        if (Permissions.isXiaomi) {
            item {
                Text(
                    stringResource(R.string.perm_xiaomi_title), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
            item {
                PermissionCard(
                    Icons.Rounded.PlayCircle, stringResource(R.string.perm_autostart), stringResource(R.string.perm_autostart_desc),
                    done = autostart, required = false, manual = true,
                    onMarkDone = { g.state.xiaomiAutostartDone = !autostart; refresh++ },
                ) { Permissions.open(ctx, Permissions.xiaomiAutostartIntent()) }
            }
            item {
                PermissionCard(
                    Icons.Rounded.Dashboard, stringResource(R.string.perm_popup), stringResource(R.string.perm_popup_desc),
                    done = popup, required = false, manual = true,
                    onMarkDone = { g.state.xiaomiPopupDone = !popup; refresh++ },
                ) { Permissions.open(ctx, Permissions.xiaomiOtherPermissionsIntent(ctx)) }
            }
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.perm_lock_recents), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (onboarding) item {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { g.settings.update { it.copy(onboardingDone = true) } },
                    enabled = usage && access,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.setup_finish)) }
                if (!(usage && access)) Text(
                    stringResource(R.string.setup_required_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    desc: String,
    done: Boolean,
    required: Boolean,
    manual: Boolean = false,
    action: String = stringResource(R.string.open_settings),
    onMarkDone: (() -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
    onOpen: () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(if (required) R.string.required else R.string.recommended),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (required) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (done) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(28.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onTertiary)
                    }
                }
            }
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            extra?.invoke()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!done || manual) FilledTonalButton(onClick = onOpen) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(action)
                }
                if (manual && onMarkDone != null) OutlinedButton(onClick = onMarkDone) {
                    Text(stringResource(if (done) R.string.mark_undone else R.string.mark_done))
                }
            }
        }
    }
}
