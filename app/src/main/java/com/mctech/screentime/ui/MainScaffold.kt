package com.mctech.screentime.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.mctech.screentime.R
import com.mctech.screentime.data.AppJson
import com.mctech.screentime.data.SleepConfig
import com.mctech.screentime.ui.components.DiscardDialog
import com.mctech.screentime.ui.home.HomeScreen
import com.mctech.screentime.ui.settings.SettingsScreen
import com.mctech.screentime.ui.sleep.SleepScreen
import com.mctech.screentime.ui.stats.StatsScreen
import kotlinx.serialization.encodeToString

private const val SLEEP_TAB = 1

/** Unsaved sleep changes survive other screens */
private val SleepDraftSaver = Saver<SleepConfig?, String>(
    save = { draft -> draft?.let { AppJson.encodeToString(it) } },
    restore = { AppJson.decodeFromString<SleepConfig>(it) },
)

@Composable
fun MainScaffold(nav: NavController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sleepDraft by rememberSaveable(stateSaver = SleepDraftSaver) { mutableStateOf(null) }
    // Tab to open after discarding
    var leaveTo by remember { mutableStateOf<Int?>(null) }
    fun open(target: Int) {
        if (tab == SLEEP_TAB && target != tab && sleepDraft != null) leaveTo = target else tab = target
    }

    BackHandler(enabled = tab == SLEEP_TAB && sleepDraft != null) { leaveTo = SLEEP_TAB }
    leaveTo?.let { target ->
        DiscardDialog(onDismiss = { leaveTo = null }) {
            leaveTo = null
            sleepDraft = null
            tab = target
        }
    }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { open(0) },
                    icon = { Icon(Icons.Rounded.HourglassBottom, null) },
                    label = { Text(stringResource(R.string.tab_limits)) },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { open(1) },
                    icon = { Icon(Icons.Rounded.Bed, null) },
                    label = { Text(stringResource(R.string.tab_sleep)) },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { open(2) },
                    icon = { Icon(Icons.Rounded.BarChart, null) },
                    label = { Text(stringResource(R.string.tab_stats)) },
                )
                NavigationBarItem(
                    selected = tab == 3, onClick = { open(3) },
                    icon = { Icon(Icons.Rounded.Settings, null) },
                    label = { Text(stringResource(R.string.tab_settings)) },
                )
            }
        },
    ) { pad ->
        val m = Modifier.padding(pad)
        when (tab) {
            0 -> HomeScreen(nav, m)
            SLEEP_TAB -> SleepScreen(nav, sleepDraft, { sleepDraft = it }, m)
            2 -> StatsScreen(nav, m)
            else -> SettingsScreen(nav, m)
        }
    }
}
