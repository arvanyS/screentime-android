package com.mctech.screentime.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.core.InstalledApp
import com.mctech.screentime.core.norm
import com.mctech.screentime.graph
import com.mctech.screentime.ui.Routes
import com.mctech.screentime.ui.components.AppIcon
import com.mctech.screentime.ui.components.Pill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerScreen(nav: NavController) {
    val g = LocalContext.current.graph
    val apps by produceState<List<InstalledApp>?>(null) { value = g.appInfo.launchableApps() }
    val rules by g.rules.rules.collectAsStateWithLifecycle(emptyMap())
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.norm().trim()
        apps.orEmpty().filter { q.isEmpty() || it.label.norm().contains(q) || it.packageName.contains(q) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.picker_title)) },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(stringResource(R.string.search)) },
                shape = MaterialTheme.shapes.large,
            )
            if (apps == null) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp))
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        ListItem(
                            modifier = Modifier.clickable {
                                nav.navigate(Routes.rule(app.packageName)) { popUpTo(Routes.PICKER) { inclusive = true } }
                            },
                            leadingContent = { AppIcon(app.packageName, 40.dp) },
                            headlineContent = { Text(app.label) },
                            trailingContent = if (app.packageName in rules) {
                                {
                                    Pill(
                                        stringResource(R.string.picker_limited),
                                        MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            } else null,
                        )
                    }
                }
            }
        }
    }
}
