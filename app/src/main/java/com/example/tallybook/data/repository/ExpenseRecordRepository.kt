package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.ExpenseRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

class ExpenseRecordRepository(private val db: AppDatabase) {

    fun getAllExpenseRecords(ownerUsername: String): Flow<List<ExpenseRecord>> =
        db.expenseRecordDao().getAllExpenseRecords(ownerUsername)

    fun getExpenseRecordsByTimeRange(ownerUsername: String, startTime: Long, endTime: Long): Flow<List<ExpenseRecord>> =
        db.expenseRecordDao().getExpenseRecordsByTimeRange(ownerUsername, startTime, endTime)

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

    suspend fun getTotalAmountByTypeAndTimeRange(ownerUsername: String, type: Int, startTime: Long, endTime: Long): Long? =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().getTotalAmountByTypeAndTimeRange(ownerUsername, type, startTime, endTime)
        }

    suspend fun deleteExpenseRecord(id: Long) =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().deleteExpenseRecord(id)
        }

    suspend fun deleteAllExpenseRecords() =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().deleteAllExpenseRecords()
        }

    /** 旧版无 owner 字段的记录，在首次登录后归属当前账号。 */
    suspend fun adoptLegacyRecordsIfNeeded(ownerUsername: String) =
        withContext(Dispatchers.IO) {
            val ownedCount = db.expenseRecordDao().getOwnedRecordCount()
            if (ownedCount == 0L) {
                db.expenseRecordDao().adoptLegacyRecords(ownerUsername)
            }
        }

    suspend fun getUnsyncedRecords(ownerUsername: String): List<ExpenseRecord> =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().getUnsyncedRecords(ownerUsername)
        }

    suspend fun findByCloudId(ownerUsername: String, cloudId: String): ExpenseRecord? =
        withContext(Dispatchers.IO) {
            db.expenseRecordDao().findByCloudId(ownerUsername, cloudId)
        }
}
