package com.mctech.screentime.data

import com.mctech.screentime.data.db.AppDatabase
import com.mctech.screentime.data.db.RuleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

class RuleRepository(
    private val db: AppDatabase,
    private val state: StateStore,
    private val isInstalled: (String) -> Boolean,
) {

    val rules: Flow<Map<String, AppRule>> = db.rules().observeAll().map { list ->
        list.mapNotNull { decode(it) }.associateBy { it.packageName }.also { countActive(it.values) }
    }

    /** Rules of removed apps are kept but hidden */
    fun installed(rules: Collection<AppRule>): List<AppRule> = rules.filter { isInstalled(it.packageName) }

    fun countActive(rules: Collection<AppRule>): Int =
        installed(rules).count { it.active }.also { state.activeRuleCount = it }

    suspend fun get(pkg: String): AppRule? = db.rules().get(pkg)?.let { decode(it) }
    suspend fun all(): List<AppRule> = db.rules().all().mapNotNull { decode(it) }

    suspend fun save(rule: AppRule) {
        db.rules().upsert(RuleEntity(rule.packageName, AppJson.encodeToString(rule), System.currentTimeMillis()))
    }

    suspend fun delete(pkg: String) = db.rules().delete(pkg)

    suspend fun replaceAll(rules: List<AppRule>) {
        db.rules().clear()
        rules.forEach { save(it) }
    }

    private fun decode(e: RuleEntity): AppRule? =
        runCatching { AppJson.decodeFromString<AppRule>(e.json) }.getOrNull()
}
