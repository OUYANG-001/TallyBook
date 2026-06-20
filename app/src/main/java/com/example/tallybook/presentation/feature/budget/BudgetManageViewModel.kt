package com.example.tallybook.presentation.feature.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.BudgetPeriodTypes
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.CategoryBudgetEntity
import com.example.tallybook.data.local.model.CategoryExpenseSum
import com.example.tallybook.data.repository.BudgetRepository
import com.example.tallybook.utils.BudgetPeriodUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

data class CategoryBudgetRowUi(
    val categoryId: Int,
    val icon: String,
    val name: String,
    val budgetFen: Long,
    val usedFen: Long,
    val progress: Int
)

data class BudgetUiState(
    val periodType: Int,
    val budgetLabel: String,
    val expenseLabel: String,
    val remainingLabel: String,
    val totalBudgetYuan: String,
    val expenseYuan: String,
    val remainingYuan: String,
    val ringPercentText: String,
    val remainingFraction: Pair<Long, Long>,
    val rows: List<CategoryBudgetRowUi>
) {
    companion object {
        fun empty(periodType: Int = BudgetPeriodTypes.MONTH) = BudgetUiState(
            periodType = periodType,
            budgetLabel = "本月预算",
            expenseLabel = "本月支出",
            remainingLabel = "剩余预算",
            totalBudgetYuan = "0.00",
            expenseYuan = "0.00",
            remainingYuan = "0.00",
            ringPercentText = "—",
            remainingFraction = 0L to 0L,
            rows = emptyList()
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetManageViewModel(
    private val repository: BudgetRepository,
    private val ownerUsername: String
) : ViewModel() {

    private val periodType = MutableStateFlow(BudgetPeriodTypes.MONTH)

    val uiState: StateFlow<BudgetUiState> = periodType
        .flatMapLatest { period ->
            val range = BudgetPeriodUtils.rangeMillisFor(period)
            combine(
                repository.observeCategoryBudgets(ownerUsername, period),
                repository.observeTotalExpense(ownerUsername, range.first, range.second),
                repository.observeCategoryExpenseSums(ownerUsername, range.first, range.second),
                repository.observeExpenseCategoriesFlow()
            ) { budgets, totalExpense, sums, categories ->
                mapToUi(period, budgets, totalExpense, sums, categories)
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            BudgetUiState.empty()
        )

    fun setPeriodType(type: Int) {
        periodType.value = type
    }

    fun resetBudgetsForCurrentPeriod() {
        val p = periodType.value
        viewModelScope.launch {
            repository.resetAllCategoryBudgets(ownerUsername, p)
        }
    }

    fun addOrUpdateCategoryBudget(categoryId: Int, yuanText: String) {
        viewModelScope.launch {
            val fen = parseYuanToFen(yuanText) ?: return@launch
            if (fen < 0) return@launch
            repository.upsertCategoryBudget(ownerUsername, categoryId, periodType.value, fen)
        }
    }

    suspend fun getExpenseCategoriesSync(): List<Category> =
        repository.getExpenseCategories()

    suspend fun getVisibleExpenseCategoriesSync(): List<Category> =
        repository.getVisibleExpenseCategories()

    private fun mapToUi(
        period: Int,
        budgets: List<CategoryBudgetEntity>,
        totalExpense: Long,
        sums: List<CategoryExpenseSum>,
        categories: List<Category>
    ): BudgetUiState {
        val sumMap = sums.associate { it.categoryId to it.totalUsed }
        val catMap = categories.associateBy { it.id }

        val totalBudgetFen = budgets.sumOf { it.amountFen }
        val remainingFen = totalBudgetFen - totalExpense

        val (budgetLbl, expLbl, remLbl) = when (period) {
            BudgetPeriodTypes.WEEK -> Triple("本周预算", "本周支出", "剩余预算")
            else -> Triple("本月预算", "本月支出", "剩余预算")
        }

        val ringPercentText = if (totalBudgetFen <= 0) {
            "—"
        } else {
            val pct = (remainingFen * 100f / totalBudgetFen.toFloat()).coerceIn(0f, 100f)
            String.format(Locale.CHINA, "%.0f%%", pct)
        }

        val rows = budgets.mapNotNull { b ->
            val c = catMap[b.categoryId] ?: return@mapNotNull null
            if (c.type != CategoryTypes.EXPENSE) return@mapNotNull null
            val used = sumMap[b.categoryId] ?: 0L
            val progress = when {
                b.amountFen <= 0 -> 0
                else -> ((used * 100L) / b.amountFen).toInt().coerceIn(0, 100)
            }
            CategoryBudgetRowUi(
                categoryId = b.categoryId,
                icon = c.icon,
                name = c.name,
                budgetFen = b.amountFen,
                usedFen = used,
                progress = progress
            )
        }.sortedBy { it.name }

        return BudgetUiState(
            periodType = period,
            budgetLabel = budgetLbl,
            expenseLabel = expLbl,
            remainingLabel = remLbl,
            totalBudgetYuan = fenToYuanString(totalBudgetFen),
            expenseYuan = fenToYuanString(totalExpense),
            remainingYuan = fenToYuanString(remainingFen),
            ringPercentText = ringPercentText,
            remainingFraction = remainingFen.coerceAtLeast(0) to totalBudgetFen.coerceAtLeast(0),
            rows = rows
        )
    }

    private fun fenToYuanString(fen: Long): String =
        String.format(Locale.CHINA, "%.2f", fen / 100.0)

    private fun parseYuanToFen(text: String): Long? {
        val t = text.trim()
        if (t.isEmpty()) return null
        return try {
            BigDecimal(t).multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }
}

class BudgetManageViewModelFactory(
    private val repository: BudgetRepository,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BudgetManageViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BudgetManageViewModel(repository, ownerUsername) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
