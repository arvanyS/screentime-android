package com.mctech.screentime

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.room.Room
import com.mctech.screentime.core.AppInfoCache
import com.mctech.screentime.core.TimeUtil
import com.mctech.screentime.data.BackupManager
import com.mctech.screentime.data.GuardRepository
import com.mctech.screentime.data.RuleRepository
import com.mctech.screentime.data.SettingsRepository
import com.mctech.screentime.data.StateStore
import com.mctech.screentime.data.UsageRepository
import com.mctech.screentime.data.db.AppDatabase
import com.mctech.screentime.work.DailyWorker

/** Tiny manual DI container – no reflection, nothing created until first use. */
class AppGraph(private val app: Application) {
    val db: AppDatabase by lazy { Room.databaseBuilder(app, AppDatabase::class.java, "screentime.db").build() }
    val state by lazy { StateStore(app) }
    val settings by lazy { SettingsRepository(app) }
    val rules by lazy { RuleRepository(db, state) }
    val guard by lazy { GuardRepository(db) }
    val usage by lazy { UsageRepository(app, db, state, settings) }
    val appInfo by lazy { AppInfoCache(app) }
    val backup by lazy { BackupManager(app, db, settings, rules) }

    /** Fire-and-forget writes that must outlive a screen; one at a time so they land in order. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val ioScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1),
    )
}

class ScreenTimeApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        if (graph.state.firstRunDay == Int.MIN_VALUE) graph.state.firstRunDay = TimeUtil.today()
        DailyWorker.schedule(this)
    }
}

val Context.graph: AppGraph get() = (applicationContext as ScreenTimeApp).graph

object AppControl {
    fun applyLanguage(tag: String) {
        val locales = if (tag.isBlank()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        if (AppCompatDelegate.getApplicationLocales() != locales) AppCompatDelegate.setApplicationLocales(locales)
    }

    fun setLauncherIconVisible(context: Context, visible: Boolean) {
        val component = ComponentName(context, "com.mctech.screentime.LauncherAlias")
        val state = if (visible) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        context.packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
    }
}
