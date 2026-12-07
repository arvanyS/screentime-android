package com.mctech.screentime.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

/**
 * Settings live in memory as a StateFlow (instant synchronous reads for the service)
 * and are persisted as one JSON string.
 */
class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings
    val current: AppSettings get() = _settings.value

    private fun load(): AppSettings = prefs.getString(KEY, null)?.let {
        runCatching { AppJson.decodeFromString<AppSettings>(it) }.getOrNull()
    } ?: AppSettings()

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit().putString(KEY, AppJson.encodeToString(next)).apply()
    }

    fun replace(next: AppSettings) = update { next }

    private companion object { const val KEY = "settings_json" }
}

/** Small internal flags that are never exported. */
class StateStore(context: Context) {
    private val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)

    var tileAdded: Boolean
        get() = prefs.getBoolean("tile_added", false)
        set(v) = prefs.edit().putBoolean("tile_added", v).apply()

    var lastSnapshotDay: Int
        get() = prefs.getInt("last_snapshot_day", Int.MIN_VALUE)
        set(v) = prefs.edit().putInt("last_snapshot_day", v).apply()

    var firstRunDay: Int
        get() = prefs.getInt("first_run_day", Int.MIN_VALUE)
        set(v) = prefs.edit().putInt("first_run_day", v).apply()

    var lastWeeklySummaryDay: Int
        get() = prefs.getInt("last_weekly_summary", Int.MIN_VALUE)
        set(v) = prefs.edit().putInt("last_weekly_summary", v).apply()

    var xiaomiAutostartDone: Boolean
        get() = prefs.getBoolean("xiaomi_autostart", false)
        set(v) = prefs.edit().putBoolean("xiaomi_autostart", v).apply()

    var xiaomiPopupDone: Boolean
        get() = prefs.getBoolean("xiaomi_popup", false)
        set(v) = prefs.edit().putBoolean("xiaomi_popup", v).apply()

    var activeRuleCount: Int
        get() = prefs.getInt("active_rules", 0)
        set(v) = prefs.edit().putInt("active_rules", v).apply()
}
