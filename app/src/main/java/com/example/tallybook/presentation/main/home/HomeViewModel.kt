package com.example.tallybook.presentation.main.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.BudgetPeriodTypes
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.remote.SupabaseCloudRecordService
import com.example.tallybook.data.repository.BudgetRepository
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.Event
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class HomeStatsUi(
    val incomeText: String = "¥0.00",
    val expenseText: String = "¥0.00",
    val balanceText: String = "¥0.00",
    val ringPercentText: String = "--",
    val ringRemaining: Long = 0L,
    val ringBudget: Long = 0L
)

data class HomeUiState(
    val monthOrDayLabel: String = "",
    val stats: HomeStatsUi = HomeStatsUi(),
    val groupedBills: Map<Long, List<ExpenseRecord>> = emptyMap(),
    val categoryMap: Map<Int, Category> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val cloudRecordService: SupabaseCloudRecordService,
    private val ownerUsername: String
) : ViewModel() {

    private val monthFormat = SimpleDateFormat("yyyy年MM月", Locale.getDefault())
    private val dayFormat = SimpleDateFormat("yyyy年MM月dd日", Locale.getDefault())

    private val currentDate = MutableStateFlow(Calendar.getInstance())
    private val selectedDayMillis = MutableStateFlow<Long?>(null)

    private val _requestCloudSync = MutableStateFlow<Event<Unit>?>(null)
    val requestCloudSync: StateFlow<Event<Unit>?> = _requestCloudSync

    private val categoryMap = MutableStateFlow<Map<Int, Category>>(emptyMap())

    init {
        viewModelScope.launch {
            val income = categoryRepository.getCategoriesSync(0)
            val expense = categoryRepository.getCategoriesSync(1)
            categoryMap.value = (income + expense).associateBy { it.id }
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        currentDate,
        selectedDayMillis,
        observeRecordsFlow(),
        budgetRepository.observeCategoryBudgets(ownerUsername, BudgetPeriodTypes.MONTH),
        categoryMap
    ) { dateCal, dayMillis, records, budgets, categories ->
        val income = records.filter { categories[it.categoryId]?.type == 0 }.sumOf { it.amountFen }
        val expense = records.filter { categories[it.categoryId]?.type == 1 }.sumOf { it.amountFen }
        val budget = budgets.sumOf { it.amountFen }
        val balance = budget - expense
        val ringPercent = if (budget <= 0L) {
            "--"
        } else {
            "${((balance.toDouble() / budget.toDouble()) * 100).toInt().coerceIn(0, 100)}%"
        }
        val label = dayMillis?.let { dayFormat.format(Date(it)) }
            ?: monthFormat.format(dateCal.time)
        HomeUiState(
            monthOrDayLabel = label,
            stats = HomeStatsUi(
                incomeText = "¥${formatYuan(income)}",
                expenseText = "¥${formatYuan(expense)}",
                balanceText = "¥${formatYuan(balance)}",
                ringPercentText = ringPercent,
                ringRemaining = balance,
                ringBudget = budget
            ),
            groupedBills = groupBillsByDay(records),
            categoryMap = categories
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        HomeUiState()
    )

    fun onPrevMonth() {
        currentDate.value = (currentDate.value.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }
        selectedDayMillis.value = null
    }

    fun onNextMonth() {
        currentDate.value = (currentDate.value.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
        }
        selectedDayMillis.value = null
    }

    fun onDatePicked(year: Int, month: Int, dayOfMonth: Int) {
        val picked = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        currentDate.value = picked
        selectedDayMillis.value = picked.timeInMillis
    }

    fun pickerInitCalendar(): Calendar {
        val day = selectedDayMillis.value
        return if (day != null) {
            Calendar.getInstance().apply { timeInMillis = day }
        } else {
            currentDate.value.clone() as Calendar
        }
    }

    fun deleteBill(bill: ExpenseRecord) {
        viewModelScope.launch {
            val cloudId = bill.cloudId.orEmpty()
            if (ownerUsername.isNotBlank() && cloudId.isNotBlank()) {
                cloudRecordService.softDeleteRecordByCloudId(ownerUsername, cloudId)
            }
            expenseRecordRepository.deleteExpenseRecord(bill.id)
            _requestCloudSync.value = Event(Unit)
        }
    }

    fun updateBill(bill: ExpenseRecord, amountYuan: Double, note: String) {
        if (amountYuan <= 0) return
        viewModelScope.launch {
            val updated = bill.copy(
                amountFen = (amountYuan * 100).toLong(),
                note = note
            )
            val cloudId = bill.cloudId.orEmpty()
            if (ownerUsername.isNotBlank() && cloudId.isNotBlank()) {
                cloudRecordService.updateRecordByCloudId(
                    ownerUsername = ownerUsername,
                    cloudId = cloudId,
                    categoryId = updated.categoryId,
                    amountFen = updated.amountFen,
                    timeMillis = updated.timeMillis,
                    note = updated.note
                )
            }
            expenseRecordRepository.updateExpenseRecord(updated)
            _requestCloudSync.value = Event(Unit)
        }
    }

    fun refreshStatistics() {
        // StateFlow 组合流会自动刷新；保留供 Fragment 在同步回调后显式触发
        currentDate.value = currentDate.value.clone() as Calendar
    }

    private fun observeRecordsFlow() = combine(currentDate, selectedDayMillis) { dateCal, dayMillis ->
        queryRange(dateCal, dayMillis)
    }.flatMapLatest { (start, end) ->
        if (ownerUsername.isBlank()) {
            flow { emit(emptyList()) }
        } else {
            expenseRecordRepository.getExpenseRecordsByTimeRange(ownerUsername, start, end)
        }
    }

    private fun queryRange(dateCal: Calendar, dayMillis: Long?): Pair<Long, Long> {
        if (dayMillis != null) {
            val startOfDay = Calendar.getInstance().apply {
                timeInMillis = dayMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endOfDay = Calendar.getInstance().apply {
                timeInMillis = startOfDay.timeInMillis
                add(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MILLISECOND, -1)
            }
            return startOfDay.timeInMillis to endOfDay.timeInMillis
        }
        val startOfMonth = Calendar.getInstance().apply {
            time = dateCal.time
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endOfMonth = Calendar.getInstance().apply {
            timeInMillis = startOfMonth.timeInMillis
            add(Calendar.MONTH, 1)
            add(Calendar.MILLISECOND, -1)
        }
        return startOfMonth.timeInMillis to endOfMonth.timeInMillis
    }

    private fun groupBillsByDay(records: List<ExpenseRecord>): Map<Long, List<ExpenseRecord>> =
        records.groupBy { record ->
            Calendar.getInstance().apply {
                timeInMillis = record.timeMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

    private fun formatYuan(fen: Long): String =
        String.format(Locale.getDefault(), "%.2f", fen / 100.0)
}

class HomeViewModelFactory(
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val cloudRecordService: SupabaseCloudRecordService,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HomeViewModel(
                expenseRecordRepository,
                categoryRepository,
                budgetRepository,
                cloudRecordService,
                ownerUsername
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
