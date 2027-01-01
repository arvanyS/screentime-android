package com.mctech.screentime.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

data class InstalledApp(val packageName: String, val label: String)

/** Cached app labels and icons */
class AppInfoCache(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val labels = ConcurrentHashMap<String, String>()
    private val icons = object : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Missing apps are not cached */
    fun label(pkg: String): String = labels[pkg]
        ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()?.also { labels[pkg] = it }
        ?: pkg

    fun isInstalled(pkg: String): Boolean = runCatching { pm.getApplicationInfo(pkg, 0) }.isSuccess

    /** Changes with every reinstall */
    fun installedAt(pkg: String): Long = runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(0L)

    fun cachedIcon(pkg: String, sizePx: Int): ImageBitmap? = icons.get("$pkg@$sizePx")

    suspend fun icon(pkg: String, sizePx: Int): ImageBitmap? {
        val key = "$pkg@$sizePx"
        icons.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { pm.getApplicationIcon(pkg).toBitmap(sizePx, sizePx).asImageBitmap() }
                .getOrNull()?.also { icons.put(key, it) }
        }
    }

    suspend fun launchableApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val collator = Collator.getInstance()
        pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { InstalledApp(it, label(it)) }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}
