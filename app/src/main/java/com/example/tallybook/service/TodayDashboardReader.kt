package com.example.tallybook.service

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.BudgetPeriodTypes
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.repository.BudgetRepository
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.BudgetPeriodUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import java.util.Locale

data class TodayDashboardSnapshot(
    val incomeYuan: String,
    val expenseYuan: String,
    val remainingBudgetYuan: String,
    val summaryLine: String
) {
    companion object {
        fun empty() = TodayDashboardSnapshot(
            incomeYuan = "0.00",
            expenseYuan = "0.00",
            remainingBudgetYuan = "0.00",
            summaryLine = "今日收入 ¥0.00 · 今日支出 ¥0.00 · 剩余预算 ¥0.00"
        )

        fun notLoggedIn() = TodayDashboardSnapshot(
            incomeYuan = "--",
            expenseYuan = "--",
            remainingBudgetYuan = "--",
            summaryLine = "请先登录后查看今日收支"
        )
    }
}

object TodayDashboardReader {

    fun observeSnapshot(
        db: AppDatabase,
        ownerUsername: String,
        categoryMap: Map<Int, Category>
    ): Flow<TodayDashboardSnapshot> {
        if (ownerUsername.isBlank()) {
            return flow { emit(TodayDashboardSnapshot.notLoggedIn()) }
        }

        val expenseRecordRepository = ExpenseRecordRepository(db)
        val budgetRepository = BudgetRepository(db)
        val (todayStart, todayEnd) = BudgetPeriodUtils.todayRangeMillis()
        val (monthStart, monthEnd) = BudgetPeriodUtils.currentMonthRangeMillis()

        return combine(
            expenseRecordRepository.getExpenseRecordsByTimeRange(ownerUsername, todayStart, todayEnd),
            expenseRecordRepository.getExpenseRecordsByTimeRange(ownerUsername, monthStart, monthEnd),
            budgetRepository.observeCategoryBudgets(ownerUsername, BudgetPeriodTypes.MONTH)
        ) { todayRecords, monthRecords, budgets ->
            mapSnapshot(todayRecords, monthRecords, budgets, categoryMap)
        }
    }

    suspend fun loadCategoryMap(db: AppDatabase): Map<Int, Category> {
        val categoryRepository = CategoryRepository(db)
        val income = categoryRepository.getCategoriesSync(CategoryTypes.INCOME)
        val expense = categoryRepository.getCategoriesSync(CategoryTypes.EXPENSE)
        return (income + expense).associateBy { it.id }
    }

    private fun mapSnapshot(
        todayRecords: List<ExpenseRecord>,
        monthRecords: List<ExpenseRecord>,
        budgets: List<com.example.tallybook.data.local.entity.CategoryBudgetEntity>,
        categoryMap: Map<Int, Category>
    ): TodayDashboardSnapshot {
        val todayIncomeFen = sumByType(todayRecords, categoryMap, CategoryTypes.INCOME)
        val todayExpenseFen = sumByType(todayRecords, categoryMap, CategoryTypes.EXPENSE)
        val monthExpenseFen = sumByType(monthRecords, categoryMap, CategoryTypes.EXPENSE)
        val totalBudgetFen = budgets.sumOf { it.amountFen }
        val remainingFen = totalBudgetFen - monthExpenseFen

        val incomeYuan = fenToYuanString(todayIncomeFen)
        val expenseYuan = fenToYuanString(todayExpenseFen)
        val remainingYuan = fenToYuanString(remainingFen)

        return TodayDashboardSnapshot(
            incomeYuan = incomeYuan,
            expenseYuan = expenseYuan,
            remainingBudgetYuan = remainingYuan,
            summaryLine = "今日收入 ¥$incomeYuan · 今日支出 ¥$expenseYuan · 剩余预算 ¥$remainingYuan"
        )
    }

    private fun sumByType(
        records: List<ExpenseRecord>,
        categoryMap: Map<Int, Category>,
        type: Int
    ): Long = records
        .filter { categoryMap[it.categoryId]?.type == type }
        .sumOf { it.amountFen }

    private fun fenToYuanString(fen: Long): String =
        String.format(Locale.getDefault(), "%.2f", fen / 100.0)
}
