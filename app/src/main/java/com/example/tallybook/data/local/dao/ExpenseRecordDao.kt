package com.example.tallybook.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.tallybook.data.local.entity.ExpenseRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseRecordDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenseRecord(record: ExpenseRecord): Long

    @Update
    suspend fun updateExpenseRecord(record: ExpenseRecord)

    @Query("SELECT * FROM expense_records WHERE ownerUsername = :ownerUsername ORDER BY timeMillis DESC")
    fun getAllExpenseRecords(ownerUsername: String): Flow<List<ExpenseRecord>>

    @Query(
        "SELECT * FROM expense_records WHERE ownerUsername = :ownerUsername AND timeMillis BETWEEN :startTime AND :endTime ORDER BY timeMillis DESC"
    )
    fun getExpenseRecordsByTimeRange(ownerUsername: String, startTime: Long, endTime: Long): Flow<List<ExpenseRecord>>

    @Query("""
        SELECT * FROM expense_records WHERE ownerUsername = :ownerUsername AND categoryId IN (
            SELECT id FROM categories WHERE type = :type
        ) ORDER BY timeMillis DESC
    """)
    fun getExpenseRecordsByType(ownerUsername: String, type: Int): Flow<List<ExpenseRecord>>

    @Query("""
        SELECT * FROM expense_records WHERE ownerUsername = :ownerUsername AND categoryId IN (
            SELECT id FROM categories WHERE type = :type
        ) AND timeMillis BETWEEN :startTime AND :endTime ORDER BY timeMillis DESC
    """)
    fun getExpenseRecordsByTypeAndTimeRange(
        ownerUsername: String,
        type: Int,
        startTime: Long,
        endTime: Long
    ): Flow<List<ExpenseRecord>>

    @Query("""
        SELECT SUM(amountFen) FROM expense_records WHERE ownerUsername = :ownerUsername AND categoryId IN (
            SELECT id FROM categories WHERE type = :type
        ) AND timeMillis BETWEEN :startTime AND :endTime
    """)
    suspend fun getTotalAmountByTypeAndTimeRange(ownerUsername: String, type: Int, startTime: Long, endTime: Long): Long?

    @Query("SELECT COUNT(*) FROM expense_records WHERE ownerUsername != ''")
    suspend fun getOwnedRecordCount(): Long

    @Query("UPDATE expense_records SET ownerUsername = :ownerUsername WHERE ownerUsername = ''")
    suspend fun adoptLegacyRecords(ownerUsername: String): Int

    @Query("SELECT * FROM expense_records WHERE ownerUsername = :ownerUsername AND cloudId IS NULL ORDER BY id ASC")
    suspend fun getUnsyncedRecords(ownerUsername: String): List<ExpenseRecord>

    @Query("SELECT * FROM expense_records WHERE ownerUsername = :ownerUsername AND cloudId = :cloudId LIMIT 1")
    suspend fun findByCloudId(ownerUsername: String, cloudId: String): ExpenseRecord?

    @Query("DELETE FROM expense_records WHERE id = :id")
    suspend fun deleteExpenseRecord(id: Long)

    @Query("DELETE FROM expense_records")
    suspend fun deleteAllExpenseRecords()
}
