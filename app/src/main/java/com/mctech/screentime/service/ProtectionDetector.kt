package com.mctech.screentime.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.mctech.screentime.core.norm

/** Detects app info and uninstall screens */
class ProtectionDetector(context: Context, launchers: Set<String>) {
    private val pm = context.packageManager

    /** Button names in the phone's language */
    private val keywords = FALLBACK_WORDS + systemWords(SETTINGS_PACKAGES + launchers)
    private val launcherWords = keywords + "delete" + listOfNotNull(Resources.getSystem().text("delete", "android"))

    private val activeAppsTitles = setOf("active apps") + systemWords(setOf(SYSTEM_UI), listOf("fgs_manager_dialog_title"))

    /** Its Stop button ends the guard */
    fun isActiveAppsPanel(windows: List<AccessibilityWindowInfo>) =
        windows.any { it.title?.toString()?.norm()?.trim() in activeAppsTitles }

    fun isProtectedScreen(root: AccessibilityNodeInfo, windowClass: String?, launcherMode: Boolean): Boolean {
        val texts = collectTexts(root)
        if (launcherMode) {
            return texts.any { it.hasLabel() && it.hasAny(launcherWords) }
        }
        if (texts.none { it.hasLabel() }) return false
        return DETAIL_SCREENS.any { windowClass?.contains(it) == true } || texts.any { it.hasAny(keywords) }
    }

    private fun systemWords(packages: Set<String>, names: List<String> = WORD_RESOURCES): Set<String> = packages.flatMapTo(HashSet()) { pkg ->
        val res = runCatching { pm.getResourcesForApplication(pkg) }.getOrNull() ?: return@flatMapTo emptyList()
        names.mapNotNull { res.text(it, pkg) }
    }

    @SuppressLint("DiscouragedApi")
    private fun Resources.text(name: String, pkg: String): String? = runCatching {
        val id = getIdentifier(name, "string", pkg)
        if (id == 0) null else getString(id).norm().trim().takeIf { it.isNotEmpty() && '%' !in it }
    }.getOrNull()

    private fun String.hasLabel() = replace('\u00A0', ' ').let { t -> LABELS.any { it in t } }

    private fun String.hasAny(words: Set<String>) = norm().let { t -> words.any { it in t } }

    private fun collectTexts(root: AccessibilityNodeInfo, limit: Int = 400): List<String> {
        val out = ArrayList<String>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < limit) {
            val n = stack.removeLast()
            visited++
            n.text?.let { if (it.isNotBlank()) out += it.toString() }
            n.contentDescription?.let { if (it.isNotBlank()) out += it.toString() }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
        }
        return out
    }

    companion object {
        /** Case matters: Android has a "Screen time" row */
        private val LABELS = listOf("Screen Time", "SCREEN TIME", "ScreenTime")

        const val SYSTEM_UI = "com.android.systemui"

        val SETTINGS_PACKAGES = setOf(
            "com.android.settings",
            "com.miui.securitycenter",
            "com.miui.packageinstaller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.vending",
        )

        /** Works without system names */
        private val FALLBACK_WORDS = setOf("uninstall", "force stop")

        /** System names of those buttons */
        private val WORD_RESOURCES = listOf(
            "force_stop", "uninstall_text", "uninstall_application_title", "uninstall_application_text", "uninstall_drop_target_label",
        )

        /** App info and uninstall activities */
        private val DETAIL_SCREENS = listOf(
            "InstalledAppDetails", "AppInfoDashboard", "ApplicationsDetailsActivity", "UninstallerActivity",
        )
    }
}
