package com.example.tallybook.presentation.main

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.BudgetPeriodTypes
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.remote.SupabaseAppUserService
import com.example.tallybook.data.remote.SupabaseConfig
import com.example.tallybook.data.remote.SupabaseMetaSyncService
import com.example.tallybook.data.remote.SupabaseSyncService
import com.example.tallybook.data.remote.SupabaseUserAuthService
import com.example.tallybook.data.repository.BudgetRepository
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AbnormalExpensePrefs
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.CloudUploadLog
import com.example.tallybook.utils.ElementPlusDialog
import com.example.tallybook.utils.RobustMedianMadAnomaly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class MainUiEffect {
    data class Toast(val message: String, val longDuration: Boolean = false) : MainUiEffect()

    data class AbnormalExpenseAlert(
        val alertUi: ElementPlusDialog.AbnormalExpenseAlertUi,
        val notificationText: String,
        val recordId: Long
    ) : MainUiEffect()

    data object CloudSyncNowFinished : MainUiEffect()
}

class MainViewModel(
    private val appContext: Context,
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository
) : ViewModel() {

    private val _effects = MutableSharedFlow<MainUiEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<MainUiEffect> = _effects.asSharedFlow()

    private var lastBackgroundCloudSyncElapsed: Long = 0L

    fun onMainCreated() {
        checkAbnormalExpenseAndAlert()
        adoptLegacyDataIfNeeded()
        scheduleCloudSyncOnLaunch(forceImmediate = true)
    }

    fun onMainStarted() {
        scheduleCloudSyncOnLaunch(forceImmediate = false)
    }

    fun requestCloudSync() {
        runCloudSync(showResultToast = false, forceFullPull = false, notifyWhenFinished = false)
    }

    fun requestCloudSyncNow() {
        runCloudSync(showResultToast = true, forceFullPull = true, notifyWhenFinished = true)
    }

    fun onAbnormalAlertShown(recordId: Long) {
        AbnormalExpensePrefs.setLastAlertedId(appContext, recordId)
    }

    private fun adoptLegacyDataIfNeeded() {
        viewModelScope.launch(Dispatchers.IO) {
            val owner = AuthPrefs.getSavedUsername(appContext).orEmpty()
            if (owner.isBlank()) return@launch
            expenseRecordRepository.adoptLegacyRecordsIfNeeded(owner)
            budgetRepository.adoptLegacyCategoryBudgetsIfNeeded(owner)
        }
    }

    private fun checkAbnormalExpenseAndAlert() {
        if (!AbnormalExpensePrefs.isEnabled(appContext)) return
        viewModelScope.launch(Dispatchers.IO) {
            val owner = AuthPrefs.getSavedUsername(appContext).orEmpty()
            if (owner.isBlank()) return@launch

            val expenseList = expenseRecordRepository.getExpenseRecordsByType(owner, 1).first()
            if (expenseList.isEmpty()) return@launch

            val latest = expenseList.first()
            if (latest.id == AbnormalExpensePrefs.getLastAlertedId(appContext)) return@launch

            val categoryMap = categoryRepository.getCategoriesSync(CategoryTypes.EXPENSE).associateBy { it.id }
            val categoryName = categoryMap[latest.categoryId]?.name ?: "该分类"
            val budgetMap = budgetRepository.observeCategoryBudgets(owner, BudgetPeriodTypes.MONTH)
                .first()
                .associate { it.categoryId to it.amountFen }
            val categoryBudgetFen = budgetMap[latest.categoryId] ?: 0L
            val budgetPercent = AbnormalExpensePrefs.getBudgetThresholdPercent(appContext)
            val budgetRatio = budgetPercent / 100.0

            val baselineRecords = expenseList.drop(1).take(20)
            val avgFen = if (baselineRecords.isNotEmpty()) {
                baselineRecords.map { it.amountFen }.average()
            } else {
                0.0
            }
            val latestFen = latest.amountFen.toDouble()

            val byHistoryRule = baselineRecords.size >= 4 &&
                latestFen >= avgFen * 3 &&
                latestFen >= 50_000
            val byBudgetRule = categoryBudgetFen > 0L &&
                latest.amountFen >= (categoryBudgetFen * budgetRatio)
            val sameCategoryHistoryRecords = expenseList
                .drop(1)
                .filter { it.categoryId == latest.categoryId }
                .take(40)
            val sameCategoryHistoryFen = sameCategoryHistoryRecords.map { it.amountFen }
            val robustResult = if (AbnormalExpensePrefs.isRobustMedianMadEnabled(appContext)) {
                RobustMedianMadAnomaly.evaluate(latest.amountFen, sameCategoryHistoryFen)
            } else {
                RobustMedianMadAnomaly.Result(false, 0.0, 0.0)
            }
            val byRobustRule = robustResult.triggered
            val isAbnormal = byHistoryRule || byBudgetRule || byRobustRule
            if (!isAbnormal) return@launch

            val amountYuan = latestFen / 100.0
            val avgYuan = avgFen / 100.0
            val budgetThresholdYuan = categoryBudgetFen * budgetRatio / 100.0
            val triggeredLayerLabels = buildList {
                if (byBudgetRule) add("第一层｜预算占比预警")
                if (byHistoryRule) add("第一层｜近期多笔均值倍数预警")
                if (byRobustRule) add("第二层｜同类中位数+MAD 预警（更多设置中可开关）")
            }
            val reasons = buildList {
                if (byBudgetRule) {
                    add(
                        "超过该分类月预算的${budgetPercent}%（阈值约 ¥${
                            "%.2f".format(Locale.getDefault(), budgetThresholdYuan)
                        }）"
                    )
                }
                if (byHistoryRule) {
                    add(
                        "最近一笔达到近期 20 笔支出均值的约 3 倍及以上，且金额不低于 ¥500（与「$categoryName」等同屏下各分类混合统计）"
                    )
                }
                if (byRobustRule) {
                    add(
                        "在「$categoryName」最近多笔同类支出中，这笔金额显著偏高（中位数约 ¥${
                            "%.2f".format(Locale.getDefault(), robustResult.medianYuan)
                        }；稳健统计修正 Z≈${
                            "%.1f".format(Locale.getDefault(), robustResult.modifiedZ)
                        }）。说明：用中位数与 MAD 衡量「典型消费」与波动，减轻个别极端历史账单对判断的干扰"
                    )
                }
            }
            val alertUi = ElementPlusDialog.AbnormalExpenseAlertUi(
                categoryName = categoryName,
                amountYuan = amountYuan,
                avgYuan = if (byHistoryRule && baselineRecords.isNotEmpty()) avgYuan else null,
                triggeredLayers = triggeredLayerLabels,
                reasons = reasons,
                currentBillLine = formatAbnormalAlertExpenseLine(latest, categoryMap),
                historySampleLines = if (byHistoryRule) {
                    baselineRecords.map { formatAbnormalAlertExpenseLine(it, categoryMap) }
                } else {
                    emptyList()
                },
                robustSampleLines = if (byRobustRule) {
                    sameCategoryHistoryRecords.map { formatAbnormalAlertExpenseLine(it, categoryMap) }
                } else {
                    emptyList()
                },
                showBudgetOnlyNote = byBudgetRule && !byHistoryRule && !byRobustRule
            )

            emitEffect(
                MainUiEffect.AbnormalExpenseAlert(
                    alertUi = alertUi,
                    notificationText = ElementPlusDialog.buildAbnormalExpenseNotificationText(alertUi),
                    recordId = latest.id
                )
            )
        }
    }

    private fun scheduleCloudSyncOnLaunch(forceImmediate: Boolean) {
        if (!SupabaseConfig.isConfigured()) return
        val owner = AuthPrefs.getSavedUsername(appContext).orEmpty()
        if (owner.isBlank()) return

        val now = SystemClock.elapsedRealtime()
        if (!forceImmediate) {
            if (now - lastBackgroundCloudSyncElapsed < BACKGROUND_CLOUD_SYNC_INTERVAL_MS) return
        }
        lastBackgroundCloudSyncElapsed = now

        viewModelScope.launch(Dispatchers.IO) {
            runCloudSyncPipeline(owner, forceFullPull = forceImmediate)
        }
    }

    private fun runCloudSync(
        showResultToast: Boolean,
        forceFullPull: Boolean,
        notifyWhenFinished: Boolean
    ) {
        if (!SupabaseConfig.isConfigured()) {
            if (showResultToast) {
                emitToast("Supabase 未配置")
            }
            if (notifyWhenFinished) {
                emitEffect(MainUiEffect.CloudSyncNowFinished)
            }
            return
        }
        val owner = AuthPrefs.getSavedUsername(appContext).orEmpty()
        if (owner.isBlank()) {
            if (showResultToast) {
                emitToast("请先登录")
            }
            if (notifyWhenFinished) {
                emitEffect(MainUiEffect.CloudSyncNowFinished)
            }
            return
        }

        viewModelScope.launch {
            if (showResultToast) {
                emitToast("正在同步到云端…")
            }
            val (recordsOk, metaOk) = withContext(Dispatchers.IO) {
                runCloudSyncPipeline(owner, forceFullPull = forceFullPull)
            }
            if (!showResultToast) {
                if (!recordsOk || !metaOk) {
                    val message = when {
                        !recordsOk && !metaOk -> "云端同步失败，请检查网络与 Supabase 配置"
                        !recordsOk -> "账单未同步到云端，请查看 Logcat：TallyCloudUpload"
                        else -> "分类/预算等配置同步失败"
                    }
                    emitToast(message, longDuration = true)
                }
                return@launch
            }
            val message = when {
                recordsOk && metaOk -> "云端同步成功"
                recordsOk && !metaOk -> "账单已同步，配置同步失败"
                !recordsOk && metaOk -> "账单同步失败，请查看 Logcat：TallyCloudUpload"
                else -> "云端同步失败，请检查网络与 Supabase"
            }
            emitToast(message, longDuration = !(recordsOk && metaOk))
            if (notifyWhenFinished) {
                emitEffect(MainUiEffect.CloudSyncNowFinished)
            }
        }
    }

    private suspend fun runCloudSyncPipeline(owner: String, forceFullPull: Boolean): Pair<Boolean, Boolean> {
        CloudUploadLog.i(
            "云端同步/流水线",
            "开始",
            "owner=$owner（账单 down+up + 元数据 syncAll） forceFullPull=$forceFullPull"
        )
        expenseRecordRepository.adoptLegacyRecordsIfNeeded(owner)
        budgetRepository.adoptLegacyCategoryBudgetsIfNeeded(owner)

        var appUserId = AuthPrefs.getCloudAppUserId(appContext, owner).orEmpty()
        if (appUserId.isBlank()) {
            val password = AuthPrefs.getSavedPassword(appContext)
            if (!password.isNullOrBlank()) {
                appUserId = SupabaseUserAuthService().login(owner, password).getOrNull().orEmpty()
            }
        }
        if (appUserId.isBlank()) {
            appUserId = SupabaseAppUserService().ensureAppUserId(owner).getOrNull().orEmpty()
        }
        if (appUserId.isNotBlank()) {
            AuthPrefs.setCloudAppUserId(appContext, owner, appUserId)
        }
        if (appUserId.isBlank()) {
            CloudUploadLog.w(
                "云端同步/流水线",
                "中止",
                "无法解析 app_user_id owner=$owner"
            )
            return false to false
        }

        if (forceFullPull) {
            AuthPrefs.setLastPulledCloudUpdatedAtMillis(appContext, owner, 0L)
        }

        val db = AppDatabase.getInstance(appContext)
        val recordsOk = SupabaseSyncService(db = db, context = appContext).syncDownThenUp(owner)
        val metaOk = SupabaseMetaSyncService(db = db, context = appContext).syncAll(owner)
        CloudUploadLog.i(
            "云端同步/流水线",
            "结束",
            "owner=$owner appUserId=$appUserId recordsOk=$recordsOk metaOk=$metaOk"
        )
        return recordsOk to metaOk
    }

    private fun formatAbnormalAlertExpenseLine(
        record: ExpenseRecord,
        categoryMap: Map<Int, Category>
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val cat = categoryMap[record.categoryId]?.name ?: "分类${record.categoryId}"
        val yuan = record.amountFen / 100.0
        val notePart = if (record.note.isNotBlank()) "  备注:${record.note}" else ""
        return "${sdf.format(Date(record.timeMillis))}  ¥${"%.2f".format(Locale.getDefault(), yuan)}  $cat$notePart"
    }

    private fun emitToast(message: String, longDuration: Boolean = false) {
        viewModelScope.launch {
            _effects.emit(MainUiEffect.Toast(message, longDuration))
        }
    }

    private fun emitEffect(effect: MainUiEffect) {
        viewModelScope.launch {
            _effects.emit(effect)
        }
    }

    companion object {
        private const val BACKGROUND_CLOUD_SYNC_INTERVAL_MS = 90_000L
    }
}

class MainViewModelFactory(
    private val appContext: Context,
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(
                appContext.applicationContext,
                expenseRecordRepository,
                budgetRepository,
                categoryRepository
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
