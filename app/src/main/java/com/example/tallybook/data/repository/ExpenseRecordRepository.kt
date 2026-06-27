package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.ExpenseRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/**
 * 收支账单（expense_records）的数据访问层。
 *
 * 所有查询均按 [ownerUsername] 隔离，保证多账号本地数据互不干扰。
 * 写操作在 IO 调度器执行，避免阻塞主线程。
 */
class ExpenseRecordRepository(private val db: AppDatabase) {

    fun getAllExpenseRecords(ownerUsername: String): Flow<List<ExpenseRecord>> =
        db.expenseRecordDao().getAllExpenseRecords(ownerUsername)

    /** @param startTime/endTime 毫秒时间戳，闭区间 [startTime, endTime] */
    fun getExpenseRecordsByTimeRange(ownerUsername: String, startTime: Long, endTime: Long): Flow<List<ExpenseRecord>> =
        db.expenseRecordDao().getExpenseRecordsByTimeRange(ownerUsername, startTime, endTime)

    /** @param type 0=收入，1=支出（与 AutoBookRuleEntity.type 一致） */
    fun getExpenseRecordsByType(ownerUsername: String, type: Int): Flow<List<ExpenseRecord>> =
        db.expenseRecordDao().getExpenseRecordsByType(ownerUsername, type)

    fun getExpenseRecordsByTypeAndTimeRange(
        ownerUsername: String,
        type: Int,
        startTime: Long,
        endTime: Long
    ): Flow<List<ExpenseRecord>> =
        db.expenseRecordDao().getExpenseRecordsByTypeAndTimeRange(ownerUsername, type, startTime, endTime)

    suspend fun insertExpenseRecord(record: ExpenseRecord): Long =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().insertExpenseRecord(record)
        }

    suspend fun updateExpenseRecord(record: ExpenseRecord) =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().updateExpenseRecord(record)
        }

    /** 统计指定类型、时间范围内的金额合计（单位：分）。无记录时返回 null。 */
    suspend fun getTotalAmountByTypeAndTimeRange(ownerUsername: String, type: Int, startTime: Long, endTime: Long): Long? =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().getTotalAmountByTypeAndTimeRange(ownerUsername, type, startTime, endTime)
        }

    suspend fun deleteExpenseRecord(id: Long) =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().deleteExpenseRecord(id)
        }

    /** 清空本地全部账单（调试或账号切换场景，慎用）。 */
    suspend fun deleteAllExpenseRecords() =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().deleteAllExpenseRecords()
        }

    /**
     * 数据库升级后，旧版无 ownerUsername 的账单在首次登录时一次性归属当前账号。
     * 仅当库中尚无任何「已归属」记录时执行，避免误覆盖其他用户数据。
     */
    suspend fun adoptLegacyRecordsIfNeeded(ownerUsername: String) =
        withContext(Dispatchers.IO) {
            val ownedCount = db.expenseRecordDao().getOwnedRecordCount()
            if (ownedCount == 0L) {
                db.expenseRecordDao().adoptLegacyRecords(ownerUsername)
            }
        }

    /** 拉取尚未成功上传到 Supabase 的本地记录，供云同步 Worker 使用。 */
    suspend fun getUnsyncedRecords(ownerUsername: String): List<ExpenseRecord> =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().getUnsyncedRecords(ownerUsername)
        }

    /** 按云端 id 查找本地记录，用于增量拉取时的去重与合并。 */
    suspend fun findByCloudId(ownerUsername: String, cloudId: String): ExpenseRecord? =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().findByCloudId(ownerUsername, cloudId)
        }
}
