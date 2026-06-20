package com.example.tallybook.presentation.feature.billmanage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.BillExcelIo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class BillManageUiState(
    val startDateText: String = "",
    val endDateText: String = "",
    val typeFilterIndex: Int = 0
)

data class BillExportContext(
    val records: List<ExpenseRecord>,
    val categoryNameById: Map<Int, String>,
    val categoryTypeById: Map<Int, Int>
)

data class BillImportResult(
    val imported: Int,
    val failures: List<String>
)

sealed class BillManageUiEffect {
    data class Toast(val message: String) : BillManageUiEffect()
    data class RequestExportConfirm(val count: Int, val suggestedFilename: String) : BillManageUiEffect()
    data class ExportReady(val context: BillExportContext) : BillManageUiEffect()
    data class ImportFinished(val result: BillImportResult) : BillManageUiEffect()
}

class BillManageViewModel(
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val categoryRepository: CategoryRepository,
    private val ownerUsername: String
) : ViewModel() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    private var startMillis: Long = 0L
    private var endMillis: Long = 0L
    private var selectedType: Int = -1

    private val _uiState = MutableStateFlow(BillManageUiState())
    val uiState: StateFlow<BillManageUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<BillManageUiEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<BillManageUiEffect> = _effects.asSharedFlow()

    init {
        initDefaultRange()
    }

    private fun initDefaultRange() {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        startMillis = cal.timeInMillis

        val endCal = Calendar.getInstance().apply {
            timeInMillis = startMillis
            add(Calendar.MONTH, 1)
            add(Calendar.MILLISECOND, -1)
        }
        endMillis = endCal.timeInMillis
        publishDateTexts()
    }

    fun setTypeFilterIndex(position: Int) {
        selectedType = when (position) {
            1 -> 0
            2 -> 1
            else -> -1
        }
        _uiState.update { it.copy(typeFilterIndex = position) }
    }

    fun setStartDate(year: Int, month: Int, day: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        startMillis = cal.timeInMillis
        publishDateTexts()
    }

    fun setEndDate(year: Int, month: Int, day: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        endMillis = cal.timeInMillis
        publishDateTexts()
    }

    fun pickerDate(isStart: Boolean): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (isStart) startMillis else endMillis
        }
        return Triple(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun onExportClicked() {
        viewModelScope.launch {
            runCatching {
                validateRange()
                queryRecordsForExport()
            }.onSuccess { records ->
                val filename =
                    "${BillExcelIo.EXPORT_FILE_PREFIX}${dateFormat.format(Date())}${BillExcelIo.EXPORT_FILE_EXT}"
                _effects.emit(BillManageUiEffect.RequestExportConfirm(records.size, filename))
            }.onFailure {
                _effects.emit(BillManageUiEffect.Toast("导出失败：${it.message}"))
            }
        }
    }

    fun onExportConfirmed() {
        viewModelScope.launch {
            runCatching {
                validateRange()
                val records = queryRecordsForExport()
                val categoryIncome = categoryRepository.getCategoriesSync(0)
                val categoryExpense = categoryRepository.getCategoriesSync(1)
                val categoryMap = (categoryIncome + categoryExpense).associateBy { it.id }
                BillExportContext(
                    records = records,
                    categoryNameById = categoryMap.mapValues { it.value.name },
                    categoryTypeById = categoryMap.mapValues { it.value.type }
                )
            }.onSuccess { ctx ->
                _effects.emit(BillManageUiEffect.ExportReady(ctx))
            }.onFailure {
                _effects.emit(BillManageUiEffect.Toast("导出失败：${it.message}"))
            }
        }
    }

    fun onExportWritten(recordCount: Int) {
        viewModelScope.launch {
            _effects.emit(BillManageUiEffect.Toast("导出成功，共 $recordCount 条"))
        }
    }

    fun onExportWriteFailed(message: String) {
        viewModelScope.launch {
            _effects.emit(BillManageUiEffect.Toast("导出失败：$message"))
        }
    }

    fun importFromBytes(bytes: ByteArray) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    importRowsInternal(bytes)
                }
            }.onSuccess { result ->
                _effects.emit(BillManageUiEffect.ImportFinished(result))
            }.onFailure {
                _effects.emit(BillManageUiEffect.Toast("导入失败：${it.message}"))
            }
        }
    }

    private suspend fun importRowsInternal(bytes: ByteArray): BillImportResult {
        val incomeCategories = categoryRepository.getCategoriesSync(0)
        val expenseCategories = categoryRepository.getCategoriesSync(1)
        val incomeByName = incomeCategories.associateBy { it.name }
        val expenseByName = expenseCategories.associateBy { it.name }
        var imported = 0
        val failedDetails = mutableListOf<String>()

        val rows = BillExcelIo.readRows(bytes)
        if (rows.isEmpty()) error("文件中没有可导入的数据行")

        for (row in rows) {
            if (row.amount <= 0.0) {
                failedDetails.add("第${row.sourceLine}行：金额无效")
                continue
            }
            if (row.categoryText.isBlank()) {
                failedDetails.add("第${row.sourceLine}行：分类为空")
                continue
            }
            val timeMillis = BillExcelIo.parseTimeMillis(row.dateText)
            if (timeMillis == null) {
                failedDetails.add("第${row.sourceLine}行：日期格式错误（${row.dateText}）")
                continue
            }
            val type = if (row.typeText.contains("收入")) 0 else 1
            val categoryId = if (type == 0) {
                incomeByName[row.categoryText]?.id
            } else {
                expenseByName[row.categoryText]?.id
            }
            if (categoryId == null) {
                failedDetails.add("第${row.sourceLine}行：分类不存在（${row.categoryText}）")
                continue
            }
            expenseRecordRepository.insertExpenseRecord(
                ExpenseRecord(
                    ownerUsername = ownerUsername,
                    categoryId = categoryId,
                    amountFen = (row.amount * 100).toLong(),
                    timeMillis = timeMillis,
                    note = row.note
                )
            )
            imported++
        }
        return BillImportResult(imported, failedDetails)
    }

    private suspend fun queryRecordsForExport(): List<ExpenseRecord> {
        return if (selectedType == -1) {
            expenseRecordRepository.getExpenseRecordsByTimeRange(ownerUsername, startMillis, endMillis).first()
        } else {
            expenseRecordRepository.getExpenseRecordsByTypeAndTimeRange(
                ownerUsername,
                selectedType,
                startMillis,
                endMillis
            ).first()
        }
    }

    private fun validateRange() {
        if (startMillis > endMillis) error("开始时间不能大于结束时间")
    }

    private fun publishDateTexts() {
        _uiState.update {
            it.copy(
                startDateText = dateFormat.format(Date(startMillis)),
                endDateText = dateFormat.format(Date(endMillis))
            )
        }
    }
}

class BillManageViewModelFactory(
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val categoryRepository: CategoryRepository,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BillManageViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BillManageViewModel(expenseRecordRepository, categoryRepository, ownerUsername) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
