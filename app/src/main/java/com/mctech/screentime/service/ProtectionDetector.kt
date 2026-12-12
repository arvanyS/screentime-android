package com.mctech.screentime.service

import android.view.accessibility.AccessibilityNodeInfo
import com.mctech.screentime.core.norm

/** Detects app info and uninstall screens */
object ProtectionDetector {
    /** App label, old spelling too */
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

    /** App info and uninstall words */
    private val KEYWORDS = listOf(
        "kaldir", "uninstall", "durmaya zorla", "zorla durdur", "force stop",
    )
    private val LAUNCHER_KEYS = listOf("kaldir", "uninstall", "sil", "delete")

    fun isProtectedScreen(root: AccessibilityNodeInfo, launcherMode: Boolean): Boolean {
        val texts = collectTexts(root)
        if (launcherMode) {
            return texts.any { t -> t.hasLabel() && LAUNCHER_KEYS.any { t.contains(it) } }
        }
        return texts.any { it.hasLabel() } && texts.any { t -> KEYWORDS.any { t.contains(it) } }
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
