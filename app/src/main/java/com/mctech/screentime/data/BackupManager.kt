package com.mctech.screentime.data

import android.content.Context
import android.net.Uri
import com.mctech.screentime.data.db.AppDatabase
import com.mctech.screentime.data.db.BarcodeEntity
import com.mctech.screentime.data.db.DailyMetaEntity
import com.mctech.screentime.data.db.DailyUsageEntity
import com.mctech.screentime.data.db.EventEntity
import com.mctech.screentime.data.db.HourlyUsageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
data class BarcodeBackup(val label: String, val hash: String, val createdAt: Long)

@Serializable
data class StatsBackup(
    val daily: List<DailyUsageEntity>,
    val hourly: List<HourlyUsageEntity>,
    val meta: List<DailyMetaEntity>,
    val events: List<EventEntity>,
)

@Serializable
data class Backup(
    val version: Int = 1,
    val app: String = "com.mctech.screentime",
    val exportedAt: Long,
    val settings: AppSettings,
    val rules: List<AppRule>,
    val barcodes: List<BarcodeBackup>,
    val stats: StatsBackup? = null,
)

class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val rules: RuleRepository,
) {
    suspend fun export(uri: Uri, includeStats: Boolean) = withContext(Dispatchers.IO) {
        val backup = Backup(
            exportedAt = System.currentTimeMillis(),
            settings = settings.current,
            rules = rules.all(),
            barcodes = db.barcodes().all().map { BarcodeBackup(it.label, it.hash, it.createdAt) },
            stats = if (includeStats) StatsBackup(
                daily = db.usage().allDaily(),
                hourly = db.usage().allHourly(),
                meta = db.usage().allMeta(),
                events = db.events().all(),
            ) else null,
        )
        context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use {
            it.write(AppJson.encodeToString(backup))
        }
    }

    /** Returns the number of imported rules. Throws on an invalid file. */
    suspend fun import(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        val backup = AppJson.decodeFromString<Backup>(text)
        require(backup.app == "com.mctech.screentime")
        rules.replaceAll(backup.rules)
        db.barcodes().clear()
        backup.barcodes.forEach { db.barcodes().insert(BarcodeEntity(label = it.label, hash = it.hash, createdAt = it.createdAt)) }
        val cur = settings.current
        // Device specific flags are kept from the current install.
        settings.replace(backup.settings.copy(onboardingDone = cur.onboardingDone, hideIcon = cur.hideIcon))
        backup.stats?.let { s ->
            db.usage().upsertDaily(s.daily)
            db.usage().upsertHourly(s.hourly)
            db.usage().upsertMetas(s.meta)
            db.events().insertAll(s.events.map { it.copy(id = 0) })
        }
        backup.rules.size
    }
}
