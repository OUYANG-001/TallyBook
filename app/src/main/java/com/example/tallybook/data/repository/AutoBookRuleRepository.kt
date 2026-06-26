package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.AutoBookRuleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class AutoBookRuleRepository(private val db: AppDatabase) {
    fun observeAllRules(): Flow<List<AutoBookRuleEntity>> = db.autoBookRuleDao().observeAllRules()

    suspend fun insertRule(rule: AutoBookRuleEntity): Long = withContext(Dispatchers.IO) {
        db.autoBookRuleDao().insertRule(rule)
    }

    suspend fun getRuleById(id: Long): AutoBookRuleEntity? = withContext(Dispatchers.IO) {
        db.autoBookRuleDao().getRuleById(id)
    }

    suspend fun getAllRulesSync(): List<AutoBookRuleEntity> = withContext(Dispatchers.IO) {
        db.autoBookRuleDao().getAllRulesSync()
    }

    suspend fun updateRule(rule: AutoBookRuleEntity) = withContext(Dispatchers.IO) {
        db.autoBookRuleDao().updateRule(rule)
    }

    suspend fun deleteRule(id: Long) = withContext(Dispatchers.IO) {
        db.autoBookRuleDao().deleteRule(id)
    }
}
