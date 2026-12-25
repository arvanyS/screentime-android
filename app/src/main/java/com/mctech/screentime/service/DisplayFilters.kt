package com.mctech.screentime.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.mctech.screentime.core.Permissions
import com.mctech.screentime.data.SleepConfig
import kotlin.math.roundToInt

/** Device display capabilities */
object DisplayCaps {
    /** Granted once over ADB */
    fun hasSecureSettings(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** System Extra Dim, Android 12+ */
    val extraDim: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && systemBool("config_reduceBrightColorsAvailable", true)

    /** System Night Light */
    val nightLight: Boolean get() = systemBool("config_nightDisplayAvailable", true)

    /** Xiaomi uses reading mode */
    val xiaomi: Boolean get() = Permissions.isXiaomi

    @SuppressLint("DiscouragedApi")
    private fun systemBool(name: String, default: Boolean): Boolean = runCatching {
        val r = Resources.getSystem()
        val id = r.getIdentifier(name, "bool", "android")
        if (id == 0) default else r.getBoolean(id)
    }.getOrDefault(default)

    @SuppressLint("DiscouragedApi")
    fun systemInt(name: String, default: Int): Int = runCatching {
        val r = Resources.getSystem()
        val id = r.getIdentifier(name, "integer", "android")
        if (id == 0) default else r.getInteger(id)
    }.getOrDefault(default)
}

/** Sleep mode screen effects */
class DisplayFilters(private val context: Context) {
    private val cr = context.contentResolver
    private val prefs = context.getSharedPreferences("display_filters", Context.MODE_PRIVATE)
    private val overlay = FilterOverlay(context)

    /** A secure or system setting */
    private class Key(val name: String, val system: Boolean = false)

    private class Group(val id: String, val switches: List<Key>, val values: List<Key>) {
        val keys get() = switches + values
    }

    /** System effects currently on */
    val systemApplied: Boolean get() = GROUP_IDS.any { prefs.getBoolean(on(it), false) }

    /** Null config turns all off */
    fun apply(cfg: SleepConfig?, allowSystem: Boolean = true) {
        val secure = allowSystem && DisplayCaps.hasSecureSettings(context)
        val gray = cfg != null && cfg.grayscale && secure
        val dim = cfg?.takeIf { it.dimEnabled }?.dimLevel
        val warm = cfg?.takeIf { it.warmEnabled }?.warmLevel
        val dimSystem = dim != null && secure && DisplayCaps.extraDim
        val warmSystem = warm != null && secure && (DisplayCaps.xiaomi || DisplayCaps.nightLight)

        // Restore off groups, reapply on ones
        set(GRAY, gray) { mapOf(DALTONIZER to "0", DALTONIZER_ENABLED to "1") }
        set(DIM, dimSystem) { mapOf(RBC_LEVEL to dim.toString(), RBC_ACTIVATED to "1") }
        set(warmGroup, warmSystem) {
            val share = SleepConfig.warmSystemShare(warm ?: 0)
            if (DisplayCaps.xiaomi) {
                mapOf(NIGHT_AUTO to "0", PAPER_LEVEL to paperLevel(share).toString(), NIGHT_ACTIVATED to "1")
            } else {
                mapOf(NIGHT_AUTO to "0", NIGHT_TEMP to kelvin(share).toString(), NIGHT_ACTIVATED to "1")
            }
        }
        overlay.show(
            dimAlpha = if (dim == null || dimSystem) 0f else dim / 100f,
            warmAlpha = when {
                warm == null -> 0f
                warmSystem -> MAX_WARM_ALPHA * SleepConfig.warmOverlayShare(warm)
                else -> 0.06f + (MAX_WARM_ALPHA - 0.06f) * warm / 100f
            },
        )
    }

    /** Keeps the tint over the block screen */
    fun raiseOverlay() = overlay.raise()

    private val warmGroup get() = if (DisplayCaps.xiaomi) WARM_XIAOMI else WARM

    private fun set(group: Group, wanted: Boolean, values: () -> Map<Key, String>) {
        val isOn = prefs.getBoolean(on(group.id), false)
        if (wanted) {
            if (!isOn) save(group)
            // Switches last
            values().entries.sortedBy { it.key in group.switches }.forEach { (k, v) -> put(k, v) }
        } else if (isOn) restore(group)
    }

    /** Sync write, survives crashes */
    @SuppressLint("ApplySharedPref")
    private fun save(group: Group) {
        val e = prefs.edit()
        for (k in group.keys) {
            val v = get(k)
            if (v != null) e.putString(saved(k), v) else e.remove(saved(k))
        }
        e.putBoolean(on(group.id), true).commit()
    }

    @SuppressLint("ApplySharedPref")
    private fun restore(group: Group) {
        var ok = true
        // Switches first, then values
        for (k in group.switches + group.values) {
            val v = prefs.getString(saved(k), null) ?: if (k in group.switches) "0" else null
            ok = put(k, v) && ok
        }
        if (!ok && !DisplayCaps.hasSecureSettings(context)) return // grant lost, keep backup
        val e = prefs.edit()
        group.keys.forEach { e.remove(saved(it)) }
        e.putBoolean(on(group.id), false).commit()
    }

    private fun get(k: Key): String? = runCatching {
        if (k.system) Settings.System.getString(cr, k.name) else Settings.Secure.getString(cr, k.name)
    }.getOrNull()

    private fun put(k: Key, value: String?): Boolean =
        runCatching {
            if (k.system) Settings.System.putString(cr, k.name, value) else Settings.Secure.putString(cr, k.name, value)
        }
            .onFailure { Log.w("ScreenTime", "setting ${k.name}", it) }
            .getOrDefault(false)

    private fun on(id: String) = "on_$id"
    private fun saved(k: Key) = "saved_${k.name}"

    /** Night Light temperature */
    private fun kelvin(share: Float): Int {
        val min = DisplayCaps.systemInt("config_nightDisplayColorTemperatureMin", 2596)
        val max = DisplayCaps.systemInt("config_nightDisplayColorTemperatureMax", 4082)
        return (max - (max - min) * share).roundToInt()
    }

    /** Xiaomi reading mode strength */
    private fun paperLevel(share: Float) = (PAPER_MIN + (PAPER_MAX - PAPER_MIN) * share).roundToInt()

    private companion object {
        const val MAX_WARM_ALPHA = 0.36f
        /** Ends of the reading mode slider */
        const val PAPER_MIN = 58
        const val PAPER_MAX = 255

        val DALTONIZER_ENABLED = Key("accessibility_display_daltonizer_enabled")
        val DALTONIZER = Key("accessibility_display_daltonizer")
        val RBC_ACTIVATED = Key("reduce_bright_colors_activated")
        val RBC_LEVEL = Key("reduce_bright_colors_level")
        val NIGHT_ACTIVATED = Key("night_display_activated")
        val NIGHT_AUTO = Key("night_display_auto_mode")
        val NIGHT_TEMP = Key("night_display_color_temperature")
        val PAPER_LEVEL = Key("screen_paper_mode_level", system = true)

        val GRAY = Group("gray", listOf(DALTONIZER_ENABLED), listOf(DALTONIZER))
        val DIM = Group("dim", listOf(RBC_ACTIVATED), listOf(RBC_LEVEL))
        val WARM = Group("warm", listOf(NIGHT_ACTIVATED), listOf(NIGHT_AUTO, NIGHT_TEMP))
        val WARM_XIAOMI = Group("warm", listOf(NIGHT_ACTIVATED), listOf(NIGHT_AUTO, PAPER_LEVEL))
        val GROUP_IDS = listOf("gray", "dim", "warm")
    }
}
