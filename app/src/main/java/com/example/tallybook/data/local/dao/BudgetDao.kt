package com.example.tallybook.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.tallybook.data.local.entity.CategoryBudgetEntity
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.local.model.CategoryExpenseSum
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    @Query(
        """
        SELECT * FROM category_budget
        WHERE ownerUsername = :ownerUsername AND periodType = :periodType
        ORDER BY categoryId ASC
        """
    )
    fun observeCategoryBudgets(ownerUsername: String, periodType: Int): Flow<List<CategoryBudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategoryBudget(row: CategoryBudgetEntity)

    @Query("DELETE FROM category_budget WHERE ownerUsername = :ownerUsername AND periodType = :periodType")
    suspend fun clearCategoryBudgetsForPeriod(ownerUsername: String, periodType: Int)

    @Query(
        """
        SELECT categoryId, SUM(amountFen) AS totalUsed FROM expense_records
        WHERE ownerUsername = :ownerUsername
          AND timeMillis >= :startMillis AND timeMillis < :endMillis
        GROUP BY categoryId
        """
    )
    fun observeCategoryExpenseSums(
        ownerUsername: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<List<CategoryExpenseSum>>

    @Query(
        """
        SELECT COALESCE(SUM(amountFen), 0) FROM expense_records
        WHERE ownerUsername = :ownerUsername
          AND timeMillis >= :startMillis AND timeMillis < :endMillis
        """
    )
    fun observeTotalExpense(ownerUsername: String, startMillis: Long, endMillis: Long): Flow<Long>

    @Query("SELECT COUNT(*) FROM category_budget WHERE ownerUsername != ''")
    suspend fun getOwnedCategoryBudgetRowCount(): Long

    @Query("UPDATE category_budget SET ownerUsername = :ownerUsername WHERE ownerUsername = ''")
    suspend fun adoptLegacyCategoryBudgets(ownerUsername: String): Int

    @Insert
    suspend fun insertExpense(record: ExpenseRecord): Long
}
