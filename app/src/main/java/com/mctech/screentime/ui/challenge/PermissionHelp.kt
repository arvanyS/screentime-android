package com.mctech.screentime.ui.challenge

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mctech.screentime.R
import com.mctech.screentime.core.Permissions

/** Settings path for denied permissions */
@Composable
fun PermissionDeniedHelp(pathRes: Int) {
    val ctx = LocalContext.current
    Text(stringResource(R.string.perm_denied_help, stringResource(pathRes)), style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = {
        val privacy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.ACTION_PRIVACY_SETTINGS) else Intent(Settings.ACTION_SETTINGS)
        Permissions.open(ctx, privacy, Intent(Settings.ACTION_SETTINGS))
    }) { Text(stringResource(R.string.perm_open_privacy)) }
}
