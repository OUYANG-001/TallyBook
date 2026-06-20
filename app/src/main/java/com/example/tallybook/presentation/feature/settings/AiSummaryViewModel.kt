package com.example.tallybook.presentation.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.remote.SupabaseAiSummaryService
import com.example.tallybook.data.remote.SupabaseAppUserService
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AiSummaryUiState(
    val loading: Boolean = false,
    val showContent: Boolean = false,
    val showEmpty: Boolean = false,
    val emptyMessage: String = "",
    val summaryMonth: String = "",
    val summaryTime: String = "",
    val summaryContent: String = ""
)

class AiSummaryViewModel(
    private val appContext: Context,
    private val aiService: SupabaseAiSummaryService,
    private val appUserService: SupabaseAppUserService,
    private val ownerUsername: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiSummaryUiState())
    val uiState: StateFlow<AiSummaryUiState> = _uiState.asStateFlow()

    fun loadSummary() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(loading = true, showContent = false, showEmpty = false)
            }
            CloudUploadLog.i(MODULE, "页面开始加载", "username=$ownerUsername")
            if (ownerUsername.isBlank()) {
                CloudUploadLog.w(MODULE, "中止", "未登录")
                showEmpty("未登录，无法读取AI总结。")
                return@launch
            }

            val (userId, userIdSource) = withContext(Dispatchers.IO) {
                val cached = AuthPrefs.getCloudAppUserId(appContext, ownerUsername).orEmpty()
                if (cached.isNotBlank()) {
                    return@withContext cached to "AuthPrefs缓存"
                }
                val ensured = appUserService.ensureAppUserId(ownerUsername).getOrNull().orEmpty()
                if (ensured.isNotBlank()) {
                    AuthPrefs.setCloudAppUserId(appContext, ownerUsername, ensured)
                    return@withContext ensured to "ensureAppUserId"
                }
                "" to "无"
            }
            CloudUploadLog.i(
                MODULE,
                "解析 cloud user_id",
                "username=$ownerUsername user_id=$userId source=$userIdSource"
            )
            if (userId.isBlank()) {
                CloudUploadLog.w(MODULE, "中止", "cloud app_user_id 为空")
                showEmpty("未获取到云端用户ID，请稍后重试。\n（Logcat 过滤：TallyCloudUpload）")
                return@launch
            }

            val result = withContext(Dispatchers.IO) {
                aiService.fetchCurrentMonthSummary(userId)
            }
            result.onSuccess { summary ->
                when {
                    summary == null -> {
                        CloudUploadLog.w(
                            MODULE,
                            "页面结果",
                            "请求成功但无当月数据，请查看上方「诊断结果」日志对比 summary_month"
                        )
                        showEmpty(
                            "本月暂无AI总结。\n" +
                                "已用 user_id 查询，详见 Logcat：TallyCloudUpload"
                        )
                    }
                    summary.aiSummary.isBlank() -> {
                        CloudUploadLog.w(
                            MODULE,
                            "页面结果",
                            "有记录但 ai_summary 为空 summary_month=${summary.summaryMonth}"
                        )
                        showEmpty("本月总结内容为空，请检查 Supabase 字段 ai_summary。")
                    }
                    else -> {
                        CloudUploadLog.i(
                            MODULE,
                            "页面展示成功",
                            "summary_month=${summary.summaryMonth} len=${summary.aiSummary.length}"
                        )
                        _uiState.update {
                            it.copy(
                                loading = false,
                                showContent = true,
                                showEmpty = false,
                                summaryMonth = "月份：${summary.summaryMonth}",
                                summaryTime = "生成时间：${summary.summaryTime}",
                                summaryContent = summary.aiSummary
                            )
                        }
                    }
                }
            }.onFailure { e ->
                CloudUploadLog.w(
                    MODULE,
                    "页面加载失败",
                    "${e.message ?: e.javaClass.simpleName}（详见 TallyCloudUpload）"
                )
                showEmpty("读取失败：${e.message ?: "未知错误"}\n（Logcat 过滤：TallyCloudUpload）")
            }
        }
    }

    private fun showEmpty(message: String) {
        _uiState.update {
            it.copy(
                loading = false,
                showContent = false,
                showEmpty = true,
                emptyMessage = message
            )
        }
    }

    companion object {
        private const val MODULE = "AI总结/页面"
    }
}

class AiSummaryViewModelFactory(
    private val appContext: Context,
    private val aiService: SupabaseAiSummaryService,
    private val appUserService: SupabaseAppUserService,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AiSummaryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AiSummaryViewModel(
                appContext.applicationContext,
                aiService,
                appUserService,
                ownerUsername
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
