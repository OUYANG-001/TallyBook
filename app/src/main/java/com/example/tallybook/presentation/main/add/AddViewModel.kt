package com.example.tallybook.presentation.main.add

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.remote.ReceiptAiParseResult
import com.example.tallybook.data.remote.SupabaseAppUserService
import com.example.tallybook.data.remote.SupabaseCloudRecordService
import com.example.tallybook.data.remote.SupabaseConfig
import com.example.tallybook.data.remote.SupabaseReceiptAiService
import com.example.tallybook.data.remote.SupabaseReceiptImageService
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.ElementPlusDialog
import com.example.tallybook.utils.ReceiptCategoryMatcher
import com.example.tallybook.utils.ReceiptPhotoLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class AddUiState(
    val recordType: Int = 1,
    val dateMillis: Long = System.currentTimeMillis(),
    val dateText: String = "",
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: Int? = null,
    val actionsEnabled: Boolean = true
)

sealed class AddUiEffect {
    data class FillForm(
        val recordType: Int? = null,
        val amountText: String? = null,
        val noteText: String? = null,
        val dateMillis: Long? = null,
        val selectedCategoryId: Int? = null,
        val reloadCategories: Boolean = false
    ) : AddUiEffect()

    data object ResetForm : AddUiEffect()
    data object RequestCloudSync : AddUiEffect()
    data object ShowAiSuccessDialog : AddUiEffect()

    /** 语音输入解析完成后的 Element Plus 结果弹窗。 */
    data class ShowVoiceParseResult(val ui: ElementPlusDialog.VoiceParseResultUi) : AddUiEffect()

    /** 顶部轻提示（校验失败、解析失败等）。 */
    data class ShowTip(val message: String) : AddUiEffect()

    /** 关闭拍照分析等场景的加载弹窗。 */
    data object DismissLoading : AddUiEffect()
}

@OptIn(ExperimentalCoroutinesApi::class)
class AddViewModel(
    private val categoryRepository: CategoryRepository,
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val cloudRecordService: SupabaseCloudRecordService,
    private val receiptImageService: SupabaseReceiptImageService,
    private val receiptAiService: SupabaseReceiptAiService,
    private val appUserService: SupabaseAppUserService,
    private val ownerUsername: String,
    private val getCloudAppUserId: suspend () -> String?
) : ViewModel() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val recordType = MutableStateFlow(1)
    private val dateMillis = MutableStateFlow(System.currentTimeMillis())
    private val selectedCategoryId = MutableStateFlow<Int?>(null)
    private val actionsEnabled = MutableStateFlow(true)

    private val _effects = MutableSharedFlow<AddUiEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<AddUiEffect> = _effects.asSharedFlow()

    private val categoriesFlow = recordType.flatMapLatest { type ->
        if (ownerUsername.isBlank()) flowOf(emptyList()) else categoryRepository.getVisibleCategories(type)
    }

    val uiState: StateFlow<AddUiState> = kotlinx.coroutines.flow.combine(
        recordType,
        dateMillis,
        selectedCategoryId,
        actionsEnabled,
        categoriesFlow
    ) { type, millis, categoryId, enabled, categories ->
        AddUiState(
            recordType = type,
            dateMillis = millis,
            dateText = dateFormat.format(millis),
            categories = categories,
            selectedCategoryId = categoryId,
            actionsEnabled = enabled
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AddUiState(dateText = dateFormat.format(System.currentTimeMillis()))
    )

    fun setRecordType(type: Int) {
        if (recordType.value == type) return
        recordType.value = type
        selectedCategoryId.value = null
    }

    fun selectCategory(category: Category) {
        selectedCategoryId.value = category.id
    }

    fun setDate(year: Int, month: Int, day: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        dateMillis.value = cal.timeInMillis
    }

    fun pickerDate(): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis.value }
        return Triple(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun saveRecord(amountStr: String, note: String) {
        when {
            ownerUsername.isBlank() -> {
                emitTip("请先登录")
                return
            }
            selectedCategoryId.value == null -> {
                emitTip("请选择分类")
                return
            }
            amountStr.isBlank() -> {
                emitTip("请输入金额")
                return
            }
            else -> {
                val amount = amountStr.toDoubleOrNull()
                if (amount == null || amount <= 0) {
                    emitTip("请输入有效金额")
                    return
                }
            }
        }
        val categoryId = selectedCategoryId.value ?: return
        val amount = amountStr.toDouble()
        val record = ExpenseRecord(
            ownerUsername = ownerUsername,
            categoryId = categoryId,
            amountFen = (amount * 100).toLong(),
            timeMillis = dateMillis.value,
            note = note
        )
        viewModelScope.launch {
            val id = expenseRecordRepository.insertExpenseRecord(record)
            if (id > 0) {
                emitEffect(AddUiEffect.ResetForm)
                emitEffect(AddUiEffect.RequestCloudSync)
            }
        }
    }

    private fun emitTip(message: String) {
        viewModelScope.launch {
            emitEffect(AddUiEffect.ShowTip(message))
        }
    }

    fun onFormResetAcknowledged() {
        selectedCategoryId.value = null
    }

    fun applyVoiceInput(rawText: String) {
        viewModelScope.launch {
            val parsedType = AddInputParser.parseType(rawText)
            if (parsedType != null && parsedType != recordType.value) {
                recordType.value = parsedType
                selectedCategoryId.value = null
            }
            val amountText = AddInputParser.parseAmount(rawText)?.let {
                String.format(Locale.getDefault(), "%.2f", it)
            }
            val parsedDate = AddInputParser.parseDate(rawText)?.timeInMillis
            if (parsedDate != null) dateMillis.value = parsedDate

            val categories = categoryRepository.getVisibleCategories(recordType.value).first()
            // 未提到分类名时用列表首项占位，用户可在解析弹窗确认后改选
            val matched = categories.firstOrNull { rawText.contains(it.name, ignoreCase = true) }
                ?: categories.firstOrNull()
            if (matched != null) selectedCategoryId.value = matched.id

            emitEffect(
                AddUiEffect.FillForm(
                    recordType = parsedType,
                    amountText = amountText,
                    noteText = rawText,
                    dateMillis = parsedDate,
                    selectedCategoryId = matched?.id,
                    reloadCategories = parsedType != null
                )
            )
            emitEffect(
                AddUiEffect.ShowVoiceParseResult(
                    ElementPlusDialog.VoiceParseResultUi(
                        rawText = rawText,
                        recordTypeLabel = if (recordType.value == 0) "收入" else "支出",
                        amountText = amountText,
                        dateText = dateFormat.format(dateMillis.value),
                        categoryName = matched?.name
                    )
                )
            )
        }
    }

    fun processReceiptImage(ocrText: String, uri: Uri) {
        if (!SupabaseConfig.isConfigured()) {
            viewModelScope.launch { finishReceiptAnalysis(failed = true) }
            return
        }
        if (ownerUsername.isBlank()) {
            viewModelScope.launch { finishReceiptAnalysis(failed = true) }
            return
        }

        viewModelScope.launch {
            actionsEnabled.value = false
            val log = ReceiptPhotoLog.start("拍照AI全流程")
            log.step("start", "uri=$uri")
            var failed = false
            try {
                coroutineScope {
                    val uploadDeferred = async(Dispatchers.IO) {
                        receiptImageService.uploadReceiptImage(ownerUsername, uri)
                    }
                    val appUserId = withContext(Dispatchers.IO) { getCloudAppUserId() }
                    log.step("resolve_user_id", "has_user=${!appUserId.isNullOrBlank()}")

                    if (ocrText.isBlank()) {
                        log.finish(false, "ocr_empty（未识别到文字）")
                        uploadDeferred.cancel()
                        failed = true
                        return@coroutineScope
                    }
                    log.step("ocr_text_ready", "chars=${ocrText.length}")

                    val expenseCategories = categoryRepository
                        .getVisibleCategories(CategoryTypes.EXPENSE)
                        .first()
                        .map { it.id to it.name }
                    val aiResult = withContext(Dispatchers.IO) {
                        receiptAiService.parseReceiptByAi(ocrText, appUserId, expenseCategories)
                    }
                    val parsed = aiResult.getOrNull()
                    if (parsed == null) {
                        log.step("ai_parse_failed", aiResult.exceptionOrNull()?.message)
                        log.finish(false, "ai_parse_failed")
                        uploadDeferred.cancel()
                        failed = true
                        return@coroutineScope
                    }
                    log.step(
                        "ai_parse_ok",
                        "amount=${parsed.amountYuan} type=${parsed.type} category=${parsed.categoryHint}"
                    )

                    val applyResult = applyAiResult(parsed, ocrText, log)
                    if (applyResult.category == null) {
                        log.finish(false, "no_category_matched hint=${parsed.categoryHint} id=${parsed.categoryLocalId}")
                        uploadDeferred.cancel()
                        failed = true
                        return@coroutineScope
                    }
                    log.step("apply_ui", "category=${applyResult.category.name} id=${applyResult.category.id}")

                    val insertResult = saveAiParsedRecordToCloud(
                        category = applyResult.category,
                        amountText = applyResult.amountText,
                        note = applyResult.note,
                        timeMillis = applyResult.timeMillis,
                        type = applyResult.recordType,
                        log = log
                    )
                    insertResult.onSuccess {
                        emitEffect(AddUiEffect.RequestCloudSync)
                    }.onFailure { e ->
                        log.finish(false, "cloud_insert_failed: ${e.message}")
                        uploadDeferred.cancel()
                        failed = true
                        return@coroutineScope
                    }

                    log.finish(true, "入账完成(upload_async)")
                    emitEffect(AddUiEffect.DismissLoading)
                    emitEffect(AddUiEffect.ShowAiSuccessDialog)
                    emitEffect(
                        AddUiEffect.FillForm(
                            recordType = applyResult.recordType,
                            amountText = applyResult.amountText,
                            noteText = applyResult.note,
                            dateMillis = applyResult.timeMillis,
                            selectedCategoryId = applyResult.category.id,
                            reloadCategories = true
                        )
                    )

                    uploadDeferred.await()
                        .onSuccess { upload -> log.step("upload_bg_ok", upload.objectPath) }
                        .onFailure { e ->
                            log.step("upload_bg_failed", e.message)
                        }
                }
            } catch (e: Exception) {
                log.finish(false, "exception: ${e.message}")
                failed = true
            } finally {
                actionsEnabled.value = true
                if (failed) {
                    finishReceiptAnalysis(failed = true)
                }
            }
        }
    }

    private suspend fun finishReceiptAnalysis(failed: Boolean) {
        emitEffect(AddUiEffect.DismissLoading)
        if (failed) {
            emitEffect(AddUiEffect.ShowTip("未解析到账单内容"))
        }
    }

    fun uploadReceiptImage(uri: Uri) {
        if (!SupabaseConfig.isConfigured() || ownerUsername.isBlank()) return
        viewModelScope.launch {
            receiptImageService.uploadReceiptImage(ownerUsername, uri)
        }
    }

    fun uploadReceiptImages(uris: List<Uri>) {
        if (uris.isEmpty() || !SupabaseConfig.isConfigured() || ownerUsername.isBlank()) return
        viewModelScope.launch {
            uris.forEach { uri ->
                receiptImageService.uploadReceiptImage(ownerUsername, uri)
            }
        }
    }

    private data class AiApplyResult(
        val category: Category?,
        val amountText: String,
        val note: String,
        val timeMillis: Long,
        val recordType: Int
    )

    private suspend fun applyAiResult(
        result: ReceiptAiParseResult,
        ocrText: String,
        log: ReceiptPhotoLog.Session?
    ): AiApplyResult {
        val roundedAmount = String.format(Locale.getDefault(), "%.2f", result.amountYuan)
        val normalizedTime = normalizeAiParsedTime(result.timeMillis)
        val type = result.type
        if (type != recordType.value) {
            recordType.value = type
            selectedCategoryId.value = null
        }
        dateMillis.value = normalizedTime

        val categories = categoryRepository.getVisibleCategories(recordType.value).first()
        if (categories.isEmpty()) {
            log?.step("resolve_category", "no_visible_categories type=$recordType")
            return AiApplyResult(null, roundedAmount, result.note, normalizedTime, type)
        }

        val matched = ReceiptCategoryMatcher.resolve(
            aiCategoryHint = result.categoryHint,
            aiCategoryLocalId = result.categoryLocalId,
            aiNote = result.note,
            ocrText = ocrText,
            categories = categories
        )
        val aiWasOther = result.categoryHint.trim() in setOf("其他", "其它", "")
        val overridden = aiWasOther && matched != null && matched.name !in setOf("其他", "其它")
        log?.step(
            "resolve_category",
            "matched=${matched?.name} ai_hint=${result.categoryHint} ai_localId=${result.categoryLocalId} " +
                "ocr_override=$overridden pool=${categories.size} ocr_preview=${ocrText.take(48)}"
        )
        if (matched != null) selectedCategoryId.value = matched.id

        val note = result.note.ifBlank { "拍照AI识别入账" }
        return AiApplyResult(matched, roundedAmount, note, normalizedTime, type)
    }

    private suspend fun saveAiParsedRecordToCloud(
        category: Category,
        amountText: String,
        note: String,
        timeMillis: Long,
        type: Int,
        log: ReceiptPhotoLog.Session?
    ): Result<Unit> {
        if (!SupabaseConfig.isConfigured()) {
            return Result.failure(IllegalStateException("云端未配置"))
        }
        if (ownerUsername.isBlank()) {
            return Result.failure(IllegalStateException("未登录"))
        }
        selectedCategoryId.value = category.id
        val amount = amountText.toDoubleOrNull()
        if (amount == null || amount <= 0) {
            log?.step("cloud_insert_skip", "invalid_amount")
            return Result.failure(IllegalStateException("金额无效"))
        }
        val amountFen = (amount * 100).toLong()
        log?.step("cloud_insert_start", "fen=$amountFen cat=${category.id}")
        return withContext(Dispatchers.IO) {
            cloudRecordService.insertRecordFromImage(
                ownerUsername = ownerUsername,
                categoryId = category.id,
                amountFen = amountFen,
                timeMillis = timeMillis,
                type = type,
                note = note
            ).onSuccess {
                log?.step("cloud_insert_ok")
            }.onFailure {
                log?.step("cloud_insert_failed", it.message)
            }
        }
    }

    private fun normalizeAiParsedTime(parsedTimeMillis: Long): Long {
        val now = System.currentTimeMillis()
        if (parsedTimeMillis <= 0L) return now
        val maxFutureMs = 24L * 60 * 60 * 1000
        val maxPastMs = 7L * 24 * 60 * 60 * 1000
        return if (parsedTimeMillis > now + maxFutureMs || parsedTimeMillis < now - maxPastMs) {
            now
        } else {
            parsedTimeMillis
        }
    }

    private suspend fun emitEffect(effect: AddUiEffect) {
        _effects.emit(effect)
    }
}

/** 从语音/OCR 文本中规则解析类型、金额、日期（与云端 AI 无关的本地兜底）。 */
object AddInputParser {
    fun parseType(text: String): Int? {
        val expenseKeywords = listOf("花", "花费", "消费", "买", "购物", "支出", "付款")
        val incomeKeywords = listOf("收入", "工资", "奖金", "收款", "到账", "赚了")
        return when {
            incomeKeywords.any { text.contains(it) } -> 0
            expenseKeywords.any { text.contains(it) } -> 1
            else -> null
        }
    }

    fun parseAmount(text: String): Double? {
        val normalized = text.replace(",", "").replace("，", " ").trim()
        val marked = Regex("(?:￥|人民币)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?=元|块|人民币)")
            .find(normalized)
            ?.groupValues
            ?.getOrNull(1)
            ?.toDoubleOrNull()
        if (marked != null) return marked
        val numbers = Regex("(\\d+(?:\\.\\d+)?)")
            .findAll(normalized)
            .mapNotNull { it.groupValues.getOrNull(1)?.toDoubleOrNull() }
            .toList()
            .filter { it > 0 }
        if (numbers.isEmpty()) return null
        val filtered = numbers.filterNot { v ->
            val iv = v.toInt()
            // 过滤年份、日号等，降低误当金额的概率
            iv in 1900..2099 || iv in 1..31
        }
        return filtered.lastOrNull() ?: numbers.last()
    }

    fun parseDate(text: String): Calendar? {
        val now = Calendar.getInstance()
        return when {
            text.contains("今天") -> now
            text.contains("昨天") -> (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
            text.contains("前天") -> (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -2) }
            else -> {
                val regex = Regex("(20\\d{2})[-/年](\\d{1,2})[-/月](\\d{1,2})[日]?")
                val m = regex.find(text)
                if (m != null) {
                    Calendar.getInstance().apply {
                        set(Calendar.YEAR, m.groupValues[1].toInt())
                        set(Calendar.MONTH, m.groupValues[2].toInt() - 1)
                        set(Calendar.DAY_OF_MONTH, m.groupValues[3].toInt())
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                } else null
            }
        }
    }
}

class AddViewModelFactory(
    private val categoryRepository: CategoryRepository,
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val cloudRecordService: SupabaseCloudRecordService,
    private val receiptImageService: SupabaseReceiptImageService,
    private val receiptAiService: SupabaseReceiptAiService,
    private val appUserService: SupabaseAppUserService,
    private val ownerUsername: String,
    private val getCloudAppUserId: suspend () -> String?
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AddViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AddViewModel(
                categoryRepository,
                expenseRecordRepository,
                cloudRecordService,
                receiptImageService,
                receiptAiService,
                appUserService,
                ownerUsername,
                getCloudAppUserId
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
