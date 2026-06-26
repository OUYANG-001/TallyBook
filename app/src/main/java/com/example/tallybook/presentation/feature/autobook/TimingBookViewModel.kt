package com.example.tallybook.presentation.feature.autobook

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.entity.AutoBookPeriodTypes
import com.example.tallybook.data.local.entity.AutoBookRuleEntity
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.repository.AutoBookRuleRepository
import com.example.tallybook.data.repository.CategoryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

data class TimingBookUiState(
    val recordType: Int = 1,
    val periodTypeIndex: Int = 0,
    val categoryLabels: List<String> = emptyList(),
    val selectedCategoryIndex: Int = 0,
    val rules: List<AutoBookRuleUi> = emptyList()
)

sealed class TimingBookUiEffect {
    data object ClearForm : TimingBookUiEffect()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TimingBookViewModel(
    private val appContext: Context,
    private val categoryRepository: CategoryRepository,
    private val autoBookRuleRepository: AutoBookRuleRepository
) : ViewModel() {

    private val recordType = MutableStateFlow(1)
    private val periodTypeIndex = MutableStateFlow(0)
    private val selectedCategoryIndex = MutableStateFlow(0)
    private var currentCategories: List<Category> = emptyList()

    private val _uiState = MutableStateFlow(TimingBookUiState())
    val uiState: StateFlow<TimingBookUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<TimingBookUiEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<TimingBookUiEffect> = _effects.asSharedFlow()

    private val categoriesFlow = recordType.flatMapLatest { type ->
        categoryRepository.getVisibleCategories(type)
    }

    init {
        viewModelScope.launch {
            TimingBookAlarmScheduler.rescheduleAll(appContext)
        }
        viewModelScope.launch {
            combine(
                recordType,
                periodTypeIndex,
                selectedCategoryIndex,
                categoriesFlow,
                autoBookRuleRepository.observeAllRules()
            ) { type, periodIndex, categoryIndex, categories, rules ->
                Triple(
                    TimingFormSlice(type, periodIndex, categoryIndex, categories),
                    rules,
                    Unit
                )
            }.collect { (form, rules, _) ->
                currentCategories = form.categories
                val labels = if (form.categories.isEmpty()) {
                    listOf("暂无可用分类")
                } else {
                    form.categories.map { it.name }
                }
                val safeCategoryIndex = form.categoryIndex.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
                val categoryNameMap = (categoryRepository.getCategoriesSync(0) + categoryRepository.getCategoriesSync(1))
                    .associateBy({ it.id }, { it.name })
                _uiState.value = TimingBookUiState(
                    recordType = form.recordType,
                    periodTypeIndex = form.periodIndex,
                    categoryLabels = labels,
                    selectedCategoryIndex = safeCategoryIndex,
                    rules = mapRulesToUi(rules, categoryNameMap)
                )
            }
        }
    }

    fun setRecordType(type: Int) {
        if (recordType.value == type) return
        recordType.value = type
        selectedCategoryIndex.value = 0
    }

    fun setPeriodTypeIndex(position: Int) {
        periodTypeIndex.value = position
    }

    fun selectCategoryIndex(position: Int) {
        selectedCategoryIndex.value = position
    }

    fun addRule(amountStr: String, note: String, schedule: TimingBookScheduleInput) {
        val categoryId = currentCategories.getOrNull(selectedCategoryIndex.value)?.id
        if (categoryId == null || currentCategories.isEmpty()) return
        val amount = amountStr.toDoubleOrNull()
        if (amount == null || amount <= 0) return
        val periodType = when (periodTypeIndex.value) {
            0 -> AutoBookPeriodTypes.DAILY
            1 -> AutoBookPeriodTypes.WEEKLY
            else -> AutoBookPeriodTypes.MONTHLY
        }
        val rule = AutoBookRuleEntity(
            type = recordType.value,
            periodType = periodType,
            categoryId = categoryId,
            amountFen = (amount * 100).toLong(),
            note = note,
            triggerHour = schedule.triggerHour.coerceIn(0, 23),
            triggerMinute = schedule.triggerMinute.coerceIn(0, 59),
            dayOfWeek = schedule.dayOfWeek.coerceIn(1, 7),
            dayOfMonth = schedule.dayOfMonth.coerceIn(1, 28)
        )
        viewModelScope.launch {
            val id = autoBookRuleRepository.insertRule(rule)
            TimingBookAlarmScheduler.schedule(appContext, rule.copy(id = id))
            emitEffect(TimingBookUiEffect.ClearForm)
        }
    }

    fun deleteRule(ruleId: Long) {
        viewModelScope.launch {
            TimingBookAlarmScheduler.cancel(appContext, ruleId)
            autoBookRuleRepository.deleteRule(ruleId)
        }
    }

    private data class TimingFormSlice(
        val recordType: Int,
        val periodIndex: Int,
        val categoryIndex: Int,
        val categories: List<Category>
    )

    private fun mapRulesToUi(
        rules: List<AutoBookRuleEntity>,
        categoryNameMap: Map<Int, String>
    ): List<AutoBookRuleUi> {
        return rules.map { rule ->
            AutoBookRuleUi(
                id = rule.id,
                typeText = if (rule.type == 0) "收入" else "支出",
                periodText = when (rule.periodType) {
                    AutoBookPeriodTypes.DAILY -> "每天"
                    AutoBookPeriodTypes.WEEKLY -> "每周"
                    else -> "每月"
                },
                scheduleText = TimingBookScheduleFormatter.formatScheduleText(rule),
                amountText = "¥${String.format("%.2f", rule.amountFen / 100.0)}",
                categoryText = "分类：${categoryNameMap[rule.categoryId] ?: "未知分类"}",
                noteText = "备注：${if (rule.note.isBlank()) "无" else rule.note}"
            )
        }
    }

    private suspend fun emitEffect(effect: TimingBookUiEffect) {
        _effects.emit(effect)
    }
}

class TimingBookViewModelFactory(
    private val appContext: Context,
    private val categoryRepository: CategoryRepository,
    private val autoBookRuleRepository: AutoBookRuleRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TimingBookViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TimingBookViewModel(
                appContext.applicationContext,
                categoryRepository,
                autoBookRuleRepository
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
