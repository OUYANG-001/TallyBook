package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.AutoBookRuleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * 自动记账规则的数据访问层。
 *
 * 规则包括「通知监听自动记账」与「定时记账」两类，统一持久化在 Room 的 auto_book_rules 表。
 * ViewModel / AlarmScheduler 通过本类读写规则，不直接访问 DAO。
 */
class AutoBookRuleRepository(private val db: AppDatabase) {

    /** 订阅全部规则；规则增删改后 Flow 自动推送最新列表。 */
    fun observeAllRules(): Flow<List<AutoBookRuleEntity>> = db.autoBookRuleDao().observeAllRules()

    suspend fun insertRule(rule: AutoBookRuleEntity): Long = withContext(Dispatchers.IO) {
        db.autoBookRuleDao().insertRule(rule)
    }

    suspend fun getRuleById(id: Long): AutoBookRuleEntity? = withContext(Dispatchers.IO) {
        db.autoBookRuleDao().getRuleById(id)
    }

    /** 一次性拉取全部规则，供闹钟重排（BootReceiver / Application 启动）等无 UI 场景使用。 */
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
