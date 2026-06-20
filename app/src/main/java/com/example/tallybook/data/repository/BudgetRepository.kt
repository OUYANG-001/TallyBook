package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.local.entity.CategoryBudgetEntity
import com.example.tallybook.data.local.entity.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

class BudgetRepository(private val db: AppDatabase) {

    private val budgetDao get() = db.budgetDao()
    private val categoryDao get() = db.categoryDao()

    fun observeCategoryBudgets(ownerUsername: String, periodType: Int): Flow<List<CategoryBudgetEntity>> =
        budgetDao.observeCategoryBudgets(ownerUsername, periodType)

    fun observeExpenseCategoriesFlow(): Flow<List<Category>> =
        categoryDao.getAllCategoriesByType(CategoryTypes.EXPENSE)

    fun observeCategoryExpenseSums(ownerUsername: String, startMillis: Long, endMillis: Long) =
        budgetDao.observeCategoryExpenseSums(ownerUsername, startMillis, endMillis)

    fun observeTotalExpense(ownerUsername: String, startMillis: Long, endMillis: Long) =
        budgetDao.observeTotalExpense(ownerUsername, startMillis, endMillis)

    suspend fun upsertCategoryBudget(ownerUsername: String, categoryId: Int, periodType: Int, amountFen: Long) =
        withContext(Dispatchers.IO) {
            budgetDao.upsertCategoryBudget(
                CategoryBudgetEntity(ownerUsername, categoryId, periodType, amountFen)
            )
        }

    suspend fun resetAllCategoryBudgets(ownerUsername: String, periodType: Int) =
        withContext(Dispatchers.IO) {
            budgetDao.clearCategoryBudgetsForPeriod(ownerUsername, periodType)
        }

    /** 与账单 adopt 策略一致：库中尚无任何「已归属」预算行时，把无主行划给当前用户 */
    suspend fun adoptLegacyCategoryBudgetsIfNeeded(ownerUsername: String) =
        withContext(Dispatchers.IO) {
            val ownedRows = budgetDao.getOwnedCategoryBudgetRowCount()
            if (ownedRows == 0L) {
                budgetDao.adoptLegacyCategoryBudgets(ownerUsername)
            }
        }

    suspend fun getExpenseCategories(): List<Category> =
        withContext(Dispatchers.IO) {
            categoryDao.getCategoriesByTypeSync(CategoryTypes.EXPENSE)
        }

    suspend fun getVisibleExpenseCategories(): List<Category> =
        withContext(Dispatchers.IO) {
            categoryDao.getVisibleCategoriesByTypeSync(CategoryTypes.EXPENSE)
        }
}
