package com.mctech.screentime.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey val packageName: String,
    val json: String,
    val updatedAt: Long,
)

@Serializable
@Entity(tableName = "daily_usage", primaryKeys = ["day", "pkg"])
data class DailyUsageEntity(val day: Int, val pkg: String, val ms: Long, val launches: Int)

@Serializable
@Entity(tableName = "hourly_usage", primaryKeys = ["day", "hour"])
data class HourlyUsageEntity(val day: Int, val hour: Int, val ms: Long)

@Serializable
@Entity(tableName = "daily_meta")
data class DailyMetaEntity(@PrimaryKey val day: Int, val unlocks: Int)

@Serializable
@Entity(tableName = "events", indices = [Index("day"), Index(value = ["pkg", "day"])])
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val day: Int,
    val type: Int,
    val pkg: String?,
    val value: Long = 0,
)

@Entity(tableName = "overrides", primaryKeys = ["day", "pkg"])
data class OverrideEntity(
    val day: Int,
    val pkg: String,
    val extraMs: Long = 0,
    val extraLaunches: Int = 0,
    val scheduleExtraUntil: Long = 0,
    val grants: Int = 0,
)

/** Usage of limited apps, survives reinstalls */
@Entity(tableName = "limited_usage", primaryKeys = ["day", "pkg"])
data class LimitedUsageEntity(
    val day: Int,
    val pkg: String,
    val installedAt: Long,
    /** Used before the last reinstall */
    val baseMs: Long,
    val totalMs: Long,
)

@Entity(tableName = "barcodes")
data class BarcodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val hash: String,
    val createdAt: Long,
)

object EventType {
    const val BLOCKED = 1          // value = BlockReason ordinal
    const val EXTRA_GRANTED = 2    // value = minutes, 0 = launch
    const val UNLOCKED_DAY = 3     // history only, before 1.3.1
    const val CHALLENGE_SOLVED = 4
    const val CHALLENGE_CANCELLED = 5
    const val STEPS = 6            // value = steps walked
    const val PROTECTION = 7       // protected screen intercepted
    const val LAUNCH = 8           // counted launch
}

data class PkgSum(val pkg: String, val ms: Long, val launches: Int)
data class DaySum(val day: Int, val ms: Long)
data class TypeCount(val type: Int, val count: Int, val total: Long)

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules")
    suspend fun all(): List<RuleEntity>

    @Query("SELECT * FROM rules WHERE packageName = :pkg")
    suspend fun get(pkg: String): RuleEntity?

    @Upsert
    suspend fun upsert(rule: RuleEntity)

    @Query("DELETE FROM rules WHERE packageName = :pkg")
    suspend fun delete(pkg: String)

    @Query("DELETE FROM rules")
    suspend fun clear()
}

@Dao
interface UsageDao {
    @Upsert
    suspend fun upsertDaily(rows: List<DailyUsageEntity>)

    @Upsert
    suspend fun upsertHourly(rows: List<HourlyUsageEntity>)

    @Upsert
    suspend fun upsertMeta(row: DailyMetaEntity)

    @Upsert
    suspend fun upsertMetas(rows: List<DailyMetaEntity>)

    @Query("SELECT COALESCE(SUM(ms),0) FROM daily_usage WHERE pkg = :pkg AND day BETWEEN :from AND :to")
    suspend fun pkgMs(pkg: String, from: Int, to: Int): Long

    @Query("SELECT pkg, SUM(ms) AS ms, SUM(launches) AS launches FROM daily_usage WHERE day BETWEEN :from AND :to GROUP BY pkg")
    suspend fun perApp(from: Int, to: Int): List<PkgSum>

    /** Daily totals minus [except] */
    @Query("SELECT day, SUM(ms) AS ms FROM daily_usage WHERE day BETWEEN :from AND :to AND pkg NOT IN (:except) GROUP BY day")
    suspend fun perDay(from: Int, to: Int, except: List<String>): List<DaySum>

    @Query("SELECT * FROM daily_usage WHERE pkg = :pkg AND day BETWEEN :from AND :to")
    suspend fun rowsForPkg(pkg: String, from: Int, to: Int): List<DailyUsageEntity>

    @Query("SELECT * FROM hourly_usage WHERE day BETWEEN :from AND :to")
    suspend fun hourly(from: Int, to: Int): List<HourlyUsageEntity>

    @Query("SELECT * FROM daily_meta WHERE day BETWEEN :from AND :to")
    suspend fun metas(from: Int, to: Int): List<DailyMetaEntity>

    @Query("SELECT * FROM daily_usage")
    suspend fun allDaily(): List<DailyUsageEntity>

    @Query("SELECT * FROM hourly_usage")
    suspend fun allHourly(): List<HourlyUsageEntity>

    @Query("SELECT * FROM daily_meta")
    suspend fun allMeta(): List<DailyMetaEntity>
}

@Dao
interface EventDao {
    @Insert
    suspend fun insert(e: EventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(e: List<EventEntity>)

    @Query("SELECT COUNT(*) FROM events WHERE type = :type AND pkg = :pkg AND day BETWEEN :from AND :to")
    suspend fun count(type: Int, pkg: String, from: Int, to: Int): Int

    @Query("SELECT type, COUNT(*) AS count, COALESCE(SUM(value),0) AS total FROM events WHERE day BETWEEN :from AND :to GROUP BY type")
    suspend fun countsByType(from: Int, to: Int): List<TypeCount>

    @Query("SELECT type, COUNT(*) AS count, COALESCE(SUM(value),0) AS total FROM events WHERE pkg = :pkg AND day BETWEEN :from AND :to GROUP BY type")
    suspend fun countsByTypeForPkg(pkg: String, from: Int, to: Int): List<TypeCount>

    @Query("SELECT DISTINCT day FROM events WHERE type IN (:types) AND day >= :from")
    suspend fun daysWith(types: List<Int>, from: Int): List<Int>

    @Query("SELECT COALESCE(SUM(value),0) FROM events WHERE type = :type")
    suspend fun sumAll(type: Int): Long

    @Query("SELECT * FROM events")
    suspend fun all(): List<EventEntity>

    @Query("DELETE FROM events WHERE day < :before")
    suspend fun prune(before: Int)
}

@Dao
interface OverrideDao {
    @Query("SELECT * FROM overrides WHERE pkg = :pkg AND day = :day")
    suspend fun get(pkg: String, day: Int): OverrideEntity?

    @Query("SELECT * FROM overrides WHERE pkg = :pkg AND day BETWEEN :from AND :to")
    suspend fun range(pkg: String, from: Int, to: Int): List<OverrideEntity>

    @Upsert
    suspend fun upsert(o: OverrideEntity)

    @Query("DELETE FROM overrides WHERE day < :before")
    suspend fun prune(before: Int)
}

@Dao
interface LimitedUsageDao {
    @Query("SELECT * FROM limited_usage WHERE pkg = :pkg AND day = :day")
    suspend fun get(pkg: String, day: Int): LimitedUsageEntity?

    @Query("SELECT * FROM limited_usage WHERE day = :day")
    suspend fun forDay(day: Int): List<LimitedUsageEntity>

    @Upsert
    suspend fun upsert(row: LimitedUsageEntity)

    @Query("UPDATE limited_usage SET totalMs = MAX(totalMs, :ms) WHERE pkg = :pkg AND day = :day")
    suspend fun raise(pkg: String, day: Int, ms: Long)

    @Query("DELETE FROM limited_usage WHERE day < :before")
    suspend fun prune(before: Int)
}

@Dao
interface BarcodeDao {
    @Query("SELECT * FROM barcodes ORDER BY createdAt")
    fun observeAll(): Flow<List<BarcodeEntity>>

    @Query("SELECT * FROM barcodes")
    suspend fun all(): List<BarcodeEntity>

    @Query("SELECT COUNT(*) FROM barcodes WHERE hash = :hash")
    suspend fun countHash(hash: String): Int

    @Insert
    suspend fun insert(b: BarcodeEntity)

    @Query("UPDATE barcodes SET label = :label WHERE id = :id")
    suspend fun rename(id: Long, label: String)

    @Query("DELETE FROM barcodes WHERE id = :id AND (SELECT COUNT(*) FROM barcodes) > 1")
    suspend fun deleteUnlessLast(id: Long)

    @Query("DELETE FROM barcodes")
    suspend fun clear()
}

@Database(
    entities = [
        RuleEntity::class, DailyUsageEntity::class, HourlyUsageEntity::class, DailyMetaEntity::class,
        EventEntity::class, OverrideEntity::class, LimitedUsageEntity::class, BarcodeEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun rules(): RuleDao
    abstract fun usage(): UsageDao
    abstract fun events(): EventDao
    abstract fun overrides(): OverrideDao
    abstract fun limitedUsage(): LimitedUsageDao
    abstract fun barcodes(): BarcodeDao

    companion object {
        /** Adds limited_usage, drops overrides.unlocked */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE limited_usage (day INTEGER NOT NULL, pkg TEXT NOT NULL, installedAt INTEGER NOT NULL, " +
                        "baseMs INTEGER NOT NULL, totalMs INTEGER NOT NULL, PRIMARY KEY(day, pkg))",
                )
                db.execSQL(
                    "CREATE TABLE overrides_new (day INTEGER NOT NULL, pkg TEXT NOT NULL, extraMs INTEGER NOT NULL, " +
                        "extraLaunches INTEGER NOT NULL, scheduleExtraUntil INTEGER NOT NULL, grants INTEGER NOT NULL, PRIMARY KEY(day, pkg))",
                )
                db.execSQL(
                    "INSERT INTO overrides_new SELECT day, pkg, extraMs, extraLaunches, scheduleExtraUntil, grants FROM overrides",
                )
                db.execSQL("DROP TABLE overrides")
                db.execSQL("ALTER TABLE overrides_new RENAME TO overrides")
            }
        }
    }
}
