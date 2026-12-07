package com.mctech.screentime.service

import android.view.accessibility.AccessibilityNodeInfo
import com.mctech.screentime.core.norm

/**
 * Recognises the system screens that could be used to switch the protection off
 * (app info, uninstall dialogs, accessibility / usage access pages, date & time).
 * Works on text, so it is independent of the OEM's view ids (tested layouts: AOSP, HyperOS).
 */
object ProtectionDetector {
    /** The app label is "Screen Time"; the old spelling is kept for safety. */
    private val LABELS = listOf("screen time", "screentime")
    private fun String.hasLabel() = LABELS.any { contains(it) }

    val SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.miui.securitycenter",
        "com.miui.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.vending",
    )

    private val KEYWORDS = listOf(
        "kaldir", "uninstall", "durmaya zorla", "zorla durdur", "force stop", "devre disi", "disable",
        "deactivate", "verileri temizle", "clear data", "clear storage", "depolama", "storage",
        "izinler", "permissions", "kullanim erisimi", "usage access", "kisayol", "shortcut",
        "pil tasarrufu", "battery saver", "battery",
    )
    private val DATE_TITLES = listOf("tarih ve saat", "tarih & saat", "date & time", "date and time")
    private val DATE_KEYS = listOf("otomatik", "automatic", "saat dilimi", "time zone", "saati ayarla", "set time")
    private val LAUNCHER_KEYS = listOf("kaldir", "uninstall", "sil", "delete", "remove")

    fun isProtectedScreen(root: AccessibilityNodeInfo, pkg: String, launcherMode: Boolean): Boolean {
        val texts = collectTexts(root)
        if (launcherMode) {
            return texts.any { t -> t.hasLabel() && LAUNCHER_KEYS.any { t.contains(it) } }
        }
        val hasLabel = texts.any { it.hasLabel() }
        if (hasLabel && texts.any { t -> KEYWORDS.any { t.contains(it) } }) return true
        if (pkg == "com.android.settings" &&
            texts.any { t -> DATE_TITLES.any { t.contains(it) } } &&
            texts.any { t -> DATE_KEYS.any { t.contains(it) } }
        ) return true
        return false
    }

    private fun collectTexts(root: AccessibilityNodeInfo, limit: Int = 400): List<String> {
        val out = ArrayList<String>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < limit) {
            val n = stack.removeLast()
            visited++
            n.text?.let { if (it.isNotBlank()) out += it.toString().norm() }
            n.contentDescription?.let { if (it.isNotBlank()) out += it.toString().norm() }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
        }
        return out
    }
}
