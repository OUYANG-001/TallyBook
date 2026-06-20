package com.example.tallybook.presentation.main.bill

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

enum class BillRecordType { EXPENSE, INCOME }

enum class BillPeriod { WEEK, MONTH }

data class BillRankRow(
    val categoryName: String,
    val amountFen: Long
)

data class BillExpenseSummaryUi(
    val label: String = "",
    val totalText: String = "¥0.00",
    val avgPerDayText: String = "¥0.00"
)

data class BillChartUi(
    val labels: List<String> = emptyList(),
    val valuesYuan: List<Float> = emptyList()
)

data class BillPieSliceUi(
    val label: String,
    val valueFen: Long,
    val colorIndex: Int
)

data class BillPieUi(
    val slices: List<BillPieSliceUi> = emptyList(),
    val hintText: String = "",
    val isEmpty: Boolean = true
)

data class BillMonthBarItemUi(
    val label: String,
    val incomeYuan: Float,
    val expenseYuan: Float
)

data class BillMonthCompareUi(
    val items: List<BillMonthBarItemUi> = emptyList(),
    val hintText: String = ""
)

data class BillUiState(
    val selectedType: BillRecordType = BillRecordType.EXPENSE,
    val selectedPeriod: BillPeriod = BillPeriod.MONTH,
    val showMonthPicker: Boolean = true,
    val selectedMonthLabel: String = "",
    val nextMonthEnabled: Boolean = true,
    val chartTitle: String = "",
    val pieTitle: String = "",
    val expenseSummary: BillExpenseSummaryUi = BillExpenseSummaryUi(),
    val activeChart: BillChartUi = BillChartUi(),
    val activePie: BillPieUi = BillPieUi(),
    val expenseRankRows: List<BillRankRow> = emptyList(),
    val incomeRankRows: List<BillRankRow> = emptyList(),
    val monthCompare: BillMonthCompareUi = BillMonthCompareUi()
)

private data class BillRawData(
    val expenseInRange: List<ExpenseRecord>,
    val incomeInRange: List<ExpenseRecord>,
    val allExpense: List<ExpenseRecord>,
    val allIncome: List<ExpenseRecord>
)

@OptIn(ExperimentalCoroutinesApi::class)
class BillViewModel(
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val categoryRepository: CategoryRepository,
    private val ownerUsername: String
) : ViewModel() {

    private val monthTitleFormat = SimpleDateFormat("yyyy年M月", Locale.getDefault())

    private val selectedType = MutableStateFlow(BillRecordType.EXPENSE)
    private val selectedPeriod = MutableStateFlow(BillPeriod.MONTH)
    private val selectedMonthMillis = MutableStateFlow(normalizeMonthStart(System.currentTimeMillis()))

    private val categoryMap = MutableStateFlow<Map<Int, Category>>(emptyMap())

    init {
        viewModelScope.launch {
            val expense = categoryRepository.getCategoriesSync(1)
            val income = categoryRepository.getCategoriesSync(0)
            categoryMap.value = (expense + income).associateBy { it.id }
        }
    }

    private val recordsFlow = combine(selectedPeriod, selectedMonthMillis) { period, monthMillis ->
        computeRangeMillis(period, monthMillis)
    }.flatMapLatest { (start, end) ->
        if (ownerUsername.isBlank()) {
            flowOf(BillRawData(emptyList(), emptyList(), emptyList(), emptyList()))
        } else {
            combine(
                expenseRecordRepository.getExpenseRecordsByTypeAndTimeRange(
                    ownerUsername, 1, start, end
                ),
                expenseRecordRepository.getExpenseRecordsByTypeAndTimeRange(
                    ownerUsername, 0, start, end
                ),
                expenseRecordRepository.getExpenseRecordsByType(ownerUsername, 1),
                expenseRecordRepository.getExpenseRecordsByType(ownerUsername, 0)
            ) { expenseInRange, incomeInRange, allExpense, allIncome ->
                BillRawData(expenseInRange, incomeInRange, allExpense, allIncome)
            }
        }
    }

    val uiState: StateFlow<BillUiState> = combine(
        selectedType,
        selectedPeriod,
        selectedMonthMillis,
        recordsFlow,
        categoryMap
    ) { type, period, monthMillis, raw, categories ->
        mapToUiState(type, period, monthMillis, raw, categories)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        BillUiState()
    )

    fun onSelectType(type: BillRecordType) {
        selectedType.value = type
    }

    fun onSelectPeriod(period: BillPeriod) {
        selectedPeriod.value = period
    }

    fun onPrevMonth() {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedMonthMillis.value }
        cal.add(Calendar.MONTH, -1)
        selectedMonthMillis.value = normalizeMonthStart(cal.timeInMillis)
    }

    fun onNextMonth() {
        if (isSelectedCurrentMonth(selectedMonthMillis.value)) return
        val cal = Calendar.getInstance().apply { timeInMillis = selectedMonthMillis.value }
        cal.add(Calendar.MONTH, 1)
        selectedMonthMillis.value = normalizeMonthStart(cal.timeInMillis)
    }

    fun onMonthPicked(year: Int, month: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            normalizeToMonthStart(this)
        }
        var millis = cal.timeInMillis
        if (isSelectedFutureMonth(millis)) {
            millis = normalizeMonthStart(System.currentTimeMillis())
        }
        selectedMonthMillis.value = millis
    }

    fun pickerYearMonth(): Pair<Int, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedMonthMillis.value }
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun restoreState(monthMillis: Long, period: BillPeriod) {
        selectedMonthMillis.value = normalizeMonthStart(monthMillis)
        selectedPeriod.value = period
    }

    fun selectedMonthMillisForSave(): Long = selectedMonthMillis.value

    fun selectedPeriodForSave(): BillPeriod = selectedPeriod.value

    fun pieSelectionHint(type: BillRecordType, label: String, percent: Float, amountYuan: Float): String {
        val typeText = if (type == BillRecordType.EXPENSE) "支出" else "收入"
        return "已选：$label（${"%.1f".format(percent)}%） ${typeText}¥${"%.2f".format(amountYuan)}"
    }

    private fun mapToUiState(
        type: BillRecordType,
        period: BillPeriod,
        monthMillis: Long,
        raw: BillRawData,
        categories: Map<Int, Category>
    ): BillUiState {
        val monthCal = Calendar.getInstance().apply { timeInMillis = monthMillis }
        val periodLabel = periodLabel(period, monthMillis)
        val typeText = if (type == BillRecordType.EXPENSE) "支出" else "收入"
        val activeList = if (type == BillRecordType.EXPENSE) raw.expenseInRange else raw.incomeInRange

        return BillUiState(
            selectedType = type,
            selectedPeriod = period,
            showMonthPicker = period == BillPeriod.MONTH,
            selectedMonthLabel = monthTitleFormat.format(monthCal.time),
            nextMonthEnabled = !isSelectedCurrentMonth(monthMillis),
            chartTitle = "${periodLabel}${typeText}趋势",
            pieTitle = "${periodLabel}${typeText}分类占比",
            expenseSummary = buildExpenseSummary(raw.expenseInRange, period, monthCal),
            activeChart = buildChartData(activeList, period, monthCal),
            activePie = buildPieData(activeList, type, categories),
            expenseRankRows = buildRankRows(raw.expenseInRange, categories),
            incomeRankRows = buildRankRows(raw.incomeInRange, categories),
            monthCompare = buildMonthCompare(raw.allExpense, raw.allIncome)
        )
    }

    private fun buildExpenseSummary(
        expenseList: List<ExpenseRecord>,
        period: BillPeriod,
        monthCal: Calendar
    ): BillExpenseSummaryUi {
        val periodDays = if (period == BillPeriod.WEEK) {
            7
        } else {
            monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        val totalFen = expenseList.sumOf { it.amountFen }
        val avgFen = if (periodDays <= 0) 0L else totalFen / periodDays
        val label = when {
            period == BillPeriod.WEEK -> "本周总支出"
            isSelectedCurrentMonth(monthCal.timeInMillis) -> "本月总支出"
            else -> "${monthTitleFormat.format(monthCal.time)}总支出"
        }
        return BillExpenseSummaryUi(
            label = label,
            totalText = "¥${formatYuan(totalFen)}",
            avgPerDayText = "¥${formatYuan(avgFen)}"
        )
    }

    private fun buildChartData(
        records: List<ExpenseRecord>,
        period: BillPeriod,
        monthCal: Calendar
    ): BillChartUi {
        if (period == BillPeriod.WEEK) {
            val startWeek = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
            startWeek.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            startWeek.set(Calendar.HOUR_OF_DAY, 0)
            startWeek.set(Calendar.MINUTE, 0)
            startWeek.set(Calendar.SECOND, 0)
            startWeek.set(Calendar.MILLISECOND, 0)
            val buckets = MutableList(7) { 0L }
            records.forEach { record ->
                val day = Calendar.getInstance().apply { timeInMillis = record.timeMillis }
                val diff = ((day.timeInMillis - startWeek.timeInMillis) / (24L * 60 * 60 * 1000)).toInt()
                if (diff in 0..6) buckets[diff] += record.amountFen
            }
            return BillChartUi(
                labels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日"),
                valuesYuan = buckets.map { it.toFloat() / 100f }
            )
        }
        val targetYear = monthCal.get(Calendar.YEAR)
        val targetMonth = monthCal.get(Calendar.MONTH)
        val days = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val buckets = MutableList(days) { 0L }
        records.forEach { record ->
            val day = Calendar.getInstance().apply { timeInMillis = record.timeMillis }
            if (day.get(Calendar.YEAR) == targetYear && day.get(Calendar.MONTH) == targetMonth) {
                val idx = day.get(Calendar.DAY_OF_MONTH) - 1
                if (idx in buckets.indices) buckets[idx] += record.amountFen
            }
        }
        return BillChartUi(
            labels = (1..days).map { "${it}日" },
            valuesYuan = buckets.map { it.toFloat() / 100f }
        )
    }

    private fun buildPieData(
        records: List<ExpenseRecord>,
        type: BillRecordType,
        categories: Map<Int, Category>
    ): BillPieUi {
        if (records.isEmpty()) {
            val typeText = if (type == BillRecordType.EXPENSE) "支出" else "收入"
            return BillPieUi(
                slices = emptyList(),
                hintText = "暂无${typeText}数据",
                isEmpty = true
            )
        }
        val categoryTotals = records
            .groupBy { it.categoryId }
            .map { (categoryId, rows) ->
                val totalFen = rows.sumOf { it.amountFen }
                val name = categories[categoryId]?.name ?: "未知分类"
                name to totalFen
            }
            .sortedByDescending { it.second }

        val slices = categoryTotals.mapIndexed { index, (name, totalFen) ->
            BillPieSliceUi(label = name, valueFen = totalFen, colorIndex = index)
        }
        val allFen = categoryTotals.sumOf { it.second }.toFloat().coerceAtLeast(1f)
        val top = categoryTotals.take(3).joinToString("  ") { (name, totalFen) ->
            val ratio = (totalFen / allFen * 100f).roundToInt()
            "$name $ratio%"
        }
        return BillPieUi(
            slices = slices,
            hintText = "点击饼图查看分类占比｜TOP分类：$top",
            isEmpty = false
        )
    }

    private fun buildMonthCompare(
        allExpense: List<ExpenseRecord>,
        allIncome: List<ExpenseRecord>
    ): BillMonthCompareUi {
        val months = buildRecentMonths(6)
        val expenseByMonth = allExpense.groupBy { monthKey(it.timeMillis) }
            .mapValues { (_, rows) -> rows.sumOf { it.amountFen } }
        val incomeByMonth = allIncome.groupBy { monthKey(it.timeMillis) }
            .mapValues { (_, rows) -> rows.sumOf { it.amountFen } }
        val items = months.map { (key, label) ->
            BillMonthBarItemUi(
                label = label,
                incomeYuan = (incomeByMonth[key] ?: 0L).toFloat() / 100f,
                expenseYuan = (expenseByMonth[key] ?: 0L).toFloat() / 100f
            )
        }
        val totalIncomeFen = items.sumOf { (it.incomeYuan * 100).roundToInt() }
        val totalExpenseFen = items.sumOf { (it.expenseYuan * 100).roundToInt() }
        return BillMonthCompareUi(
            items = items,
            hintText = "近6个月 收入¥${"%.2f".format(totalIncomeFen / 100.0)} / 支出¥${"%.2f".format(totalExpenseFen / 100.0)}"
        )
    }

    private fun buildRankRows(
        records: List<ExpenseRecord>,
        categories: Map<Int, Category>
    ): List<BillRankRow> =
        records
            .groupBy { it.categoryId }
            .map { (categoryId, categoryRecords) ->
                BillRankRow(
                    categoryName = categories[categoryId]?.name ?: "未知分类",
                    amountFen = categoryRecords.sumOf { it.amountFen }
                )
            }
            .sortedByDescending { it.amountFen }
            .take(5)

    private fun periodLabel(period: BillPeriod, monthMillis: Long): String {
        if (period == BillPeriod.WEEK) return "本周"
        return if (isSelectedCurrentMonth(monthMillis)) {
            "本月"
        } else {
            monthTitleFormat.format(Calendar.getInstance().apply { timeInMillis = monthMillis }.time)
        }
    }

    private fun computeRangeMillis(period: BillPeriod, monthMillis: Long): Pair<Long, Long> {
        val start = Calendar.getInstance()
        val end = Calendar.getInstance()
        if (period == BillPeriod.WEEK) {
            val calendar = Calendar.getInstance()
            start.timeInMillis = calendar.timeInMillis
            start.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            start.set(Calendar.HOUR_OF_DAY, 0)
            start.set(Calendar.MINUTE, 0)
            start.set(Calendar.SECOND, 0)
            start.set(Calendar.MILLISECOND, 0)
            end.timeInMillis = start.timeInMillis
            end.add(Calendar.DAY_OF_MONTH, 7)
            end.add(Calendar.MILLISECOND, -1)
        } else {
            start.timeInMillis = monthMillis
            normalizeToMonthStart(start)
            end.timeInMillis = start.timeInMillis
            end.add(Calendar.MONTH, 1)
            end.add(Calendar.MILLISECOND, -1)
        }
        return start.timeInMillis to end.timeInMillis
    }

    private fun buildRecentMonths(count: Int): List<Pair<String, String>> {
        val cal = Calendar.getInstance()
        val list = mutableListOf<Pair<String, String>>()
        for (i in count - 1 downTo 0) {
            val c = cal.clone() as Calendar
            c.add(Calendar.MONTH, -i)
            val year = c.get(Calendar.YEAR)
            val month = c.get(Calendar.MONTH) + 1
            list.add("%04d-%02d".format(year, month) to "${month}月")
        }
        return list
    }

    private fun monthKey(timeMillis: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = timeMillis }
        return "%04d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    private fun isSelectedCurrentMonth(monthMillis: Long): Boolean {
        val now = Calendar.getInstance()
        val selected = Calendar.getInstance().apply { timeInMillis = monthMillis }
        return selected.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
            selected.get(Calendar.MONTH) == now.get(Calendar.MONTH)
    }

    private fun isSelectedFutureMonth(monthMillis: Long): Boolean {
        val now = Calendar.getInstance()
        val selectedStart = Calendar.getInstance().apply {
            timeInMillis = monthMillis
            normalizeToMonthStart(this)
        }
        val currentStart = Calendar.getInstance().apply { normalizeToMonthStart(this) }
        return selectedStart.after(currentStart)
    }

    private fun formatYuan(fen: Long): String =
        String.format(Locale.getDefault(), "%.2f", fen / 100.0)

    companion object {
        fun normalizeMonthStart(millis: Long): Long {
            val cal = Calendar.getInstance().apply { timeInMillis = millis }
            normalizeToMonthStart(cal)
            return cal.timeInMillis
        }

        fun normalizeToMonthStart(cal: Calendar) {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }
    }
}

class BillViewModelFactory(
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val categoryRepository: CategoryRepository,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BillViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BillViewModel(expenseRecordRepository, categoryRepository, ownerUsername) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
