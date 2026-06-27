package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.local.entity.CategoryBudgetEntity
import com.example.tallybook.data.local.entity.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/**
 * 分类预算与支出统计的数据访问层。
 *
 * 聚合 budgetDao（预算配置、按分类/总额统计）与 categoryDao（支出分类列表），
 * 供预算页、今日看板等模块统一取数。
 */
class BudgetRepository(private val db: AppDatabase) {

    private val budgetDao get() = db.budgetDao()
    private val categoryDao get() = db.categoryDao()

    /** @param periodType 见 [com.example.tallybook.data.local.BudgetPeriodTypes]（日/周/月） */
    fun observeCategoryBudgets(ownerUsername: String, periodType: Int): Flow<List<CategoryBudgetEntity>> =
        budgetDao.observeCategoryBudgets(ownerUsername, periodType)

    fun observeExpenseCategoriesFlow(): Flow<List<Category>> =
        categoryDao.getAllCategoriesByType(CategoryTypes.EXPENSE)

    /** 按分类汇总指定时间范围内的支出金额（分），用于预算进度条。 */
    fun observeCategoryExpenseSums(ownerUsername: String, startMillis: Long, endMillis: Long) =
        budgetDao.observeCategoryExpenseSums(ownerUsername, startMillis, endMillis)

    fun observeTotalExpense(ownerUsername: String, startMillis: Long, endMillis: Long) =
        budgetDao.observeTotalExpense(ownerUsername, startMillis, endMillis)

    /** 插入或更新某分类在指定周期的预算上限（分）。 */
    suspend fun upsertCategoryBudget(ownerUsername: String, categoryId: Int, periodType: Int, amountFen: Long) =
        withContext(Dispatchers.IO) {
            budgetDao.upsertCategoryBudget(
                CategoryBudgetEntity(ownerUsername, categoryId, periodType, amountFen)
            )
        }

    /** 清除当前用户在某一周期下的全部分类预算。 */
    suspend fun resetAllCategoryBudgets(ownerUsername: String, periodType: Int) =
        withContext(Dispatchers.IO) {
            budgetDao.clearCategoryBudgetsForPeriod(ownerUsername, periodType)
        }

    /**
     * 与账单 adopt 策略一致：库中尚无任何「已归属」预算行时，把无主行划给当前用户。
     * 用于数据库迁移后兼容旧数据。
     */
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

    /** 仅返回 visible=1 的支出分类，供记账表单下拉展示。 */
    suspend fun getVisibleExpenseCategories(): List<Category> =
        withContext(Dispatchers.IO) {
            categoryDao.getVisibleCategoriesByTypeSync(CategoryTypes.EXPENSE)
        }
}
