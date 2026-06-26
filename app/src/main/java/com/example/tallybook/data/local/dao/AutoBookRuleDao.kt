package com.example.tallybook.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.tallybook.data.local.entity.AutoBookRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AutoBookRuleDao {
    @Query("SELECT * FROM auto_book_rules ORDER BY createdAtMillis DESC")
    fun observeAllRules(): Flow<List<AutoBookRuleEntity>>

    @Query("SELECT * FROM auto_book_rules WHERE id = :id LIMIT 1")
    suspend fun getRuleById(id: Long): AutoBookRuleEntity?

    @Query("SELECT * FROM auto_book_rules ORDER BY createdAtMillis DESC")
    suspend fun getAllRulesSync(): List<AutoBookRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: AutoBookRuleEntity): Long

    @Update
    suspend fun updateRule(rule: AutoBookRuleEntity)

    @Query("DELETE FROM auto_book_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)
}
