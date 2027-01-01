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
import com.mctech.screentime.domain.RuleEngine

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

    /** Reads and validates a backup */
    suspend fun read(uri: Uri): Backup = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        AppJson.decodeFromString<Backup>(text).also { require(it.app == "com.mctech.screentime") }
    }

    /** Imported settings, device flags kept */
    fun importedSettings(backup: Backup): AppSettings {
        val cur = settings.current
        return backup.settings.migrated().copy(onboardingDone = cur.onboardingDone, hideIcon = cur.hideIcon)
    }

    /** Would importing loosen anything? */
    suspend fun loosens(backup: Backup): Boolean = withContext(Dispatchers.IO) {
        if (RuleEngine.isLooser(settings.current, importedSettings(backup))) return@withContext true
        val incoming = backup.rules.associateBy { it.packageName }
        if (rules.all().any { RuleEngine.isLooser(it, incoming[it.packageName]) }) return@withContext true
        if (backup.barcodes.isEmpty()) return@withContext false
        val hashes = backup.barcodes.map { it.hash }.toSet()
        db.barcodes().all().any { it.hash !in hashes }
    }

    /** Would importing remove a limit or sleep mode? */
    suspend fun removes(backup: Backup): Boolean = withContext(Dispatchers.IO) {
        val incoming = backup.rules.associateBy { it.packageName }
        importedSettings(backup).sleep.turnsOff(settings.current.sleep) ||
            rules.all().any { RuleEngine.removes(it, incoming[it.packageName]) }
    }

    /** Replaces rules, barcodes, settings */
    suspend fun apply(backup: Backup): Int = withContext(Dispatchers.IO) {
        rules.replaceAll(backup.rules)
        // Never leave the list empty
        if (backup.barcodes.isNotEmpty()) {
            db.barcodes().clear()
            backup.barcodes.forEach { db.barcodes().insert(BarcodeEntity(label = it.label, hash = it.hash, createdAt = it.createdAt)) }
        }
        settings.replace(importedSettings(backup))
        backup.stats?.let { s ->
            db.usage().upsertDaily(s.daily)
            db.usage().upsertHourly(s.hourly)
            db.usage().upsertMetas(s.meta)
            // Skip already imported events
            val existing = db.events().all().mapTo(HashSet()) { listOf(it.time, it.type, it.pkg, it.value) }
            val fresh = s.events.filter { listOf(it.time, it.type, it.pkg, it.value) !in existing }
                .distinctBy { listOf(it.time, it.type, it.pkg, it.value) }
            db.events().insertAll(fresh.map { it.copy(id = 0) })
        }
        backup.rules.size
    }
}
