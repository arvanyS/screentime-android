package com.mctech.screentime.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.data.db.BarcodeEntity
import com.mctech.screentime.graph
import com.mctech.screentime.ui.LocalGuard
import com.mctech.screentime.ui.challenge.BarcodeScanner
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarcodesScreen(nav: NavController) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val guard = LocalGuard.current
    val scope = rememberCoroutineScope()
    val list by g.guard.barcodes.collectAsStateWithLifecycle(emptyList())
    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<BarcodeEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.set_barcodes)) },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
            )
        },
        floatingActionButton = {
            if (!scanning) ExtendedFloatingActionButton(
                onClick = { scanning = true },
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(stringResource(R.string.barcode_add)) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(stringResource(R.string.barcode_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (scanning) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BarcodeScanner(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) { raw ->
                        if (scanned == null) {
                            scanned = raw
                            scanning = false
                        }
                    }
                    TextButton(onClick = { scanning = false }) { Text(stringResource(R.string.cancel)) }
                }
            }
            if (list.isEmpty() && !scanning) item {
                Text(stringResource(R.string.barcode_empty), modifier = Modifier.padding(vertical = 24.dp))
            }
            if (list.size == 1) item {
                Text(stringResource(R.string.barcode_last_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(list, key = { it.id }) { b ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.QrCode2, null) },
                        headlineContent = { Text(b.label) },
                        supportingContent = { Text(DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.ENGLISH).format(Date(b.createdAt))) },
                        trailingContent = {
                            androidx.compose.foundation.layout.Row {
                                IconButton(onClick = { renaming = b }) { Icon(Icons.Rounded.Edit, null) }
                                IconButton(enabled = list.size > 1, onClick = {
                                    guard.run(true) { scope.launch { g.guard.deleteBarcode(b.id) } }
                                }) { Icon(Icons.Rounded.Delete, null) }
                            }
                        },
                    )
                }
            }
        }
    }

    scanned?.let { raw ->
        val default = stringResource(R.string.barcode_default_name, list.size + 1)
        NameDialog(
            title = stringResource(R.string.barcode_scanned),
            initial = default,
            onDismiss = { scanned = null },
            onConfirm = { name ->
                scanned = null
                scope.launch {
                    val added = g.guard.addBarcode(raw, name.ifBlank { default })
                    Toast.makeText(ctx, if (added) R.string.barcode_saved else R.string.barcode_exists, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    renaming?.let { b ->
        NameDialog(
            title = stringResource(R.string.rename),
            initial = b.label,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                renaming = null
                scope.launch { g.guard.renameBarcode(b.id, name.ifBlank { b.label }) }
            },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                label = { Text(stringResource(R.string.barcode_name)) },
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name.trim()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
