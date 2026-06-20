package com.example.tallybook.data.remote

import android.content.Context
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.BudgetPeriodTypes
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.utils.AbnormalExpensePrefs
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * 同步“配置类数据”到 Supabase：
 * - 分类 cloud_categories
 * - 分类预算 cloud_category_budget
 * - 自动记账规则 cloud_auto_book_rules
 * - 异常预警设置 cloud_abnormal_expense_settings
 * - 用户预算总览 cloud_user_budget_summary
 * - 功能开关摸底 cloud_user_feature_usage
 */
class SupabaseMetaSyncService(
    private val db: AppDatabase,
    private val context: Context
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val analyticsPrefs by lazy {
        context.getSharedPreferences(PREF_CLOUD_ANALYTICS, Context.MODE_PRIVATE)
    }

    suspend fun syncAll(ownerUsername: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        val appUserId = AuthPrefs.getCloudAppUserId(context, ownerUsername).orEmpty()
        if (appUserId.isBlank()) return@withContext false

        val ok1 = upsertCategories(appUserId)
        val ok2 = upsertBudgets(appUserId, ownerUsername)
        val ok3 = upsertAutoRules(appUserId)
        val ok4 = upsertAbnormalSettings(appUserId)
        val ok5 = upsertUserBudgetSummary(appUserId, ownerUsername)
        val ok6 = upsertUserFeatureUsage(appUserId)
        ok1 && ok2 && ok3 && ok4 && ok5 && ok6
    }

    private suspend fun upsertCategories(appUserId: String): Boolean {
        val expense = db.categoryDao().getCategoriesByTypeSync(CategoryTypes.EXPENSE)
        val income = db.categoryDao().getCategoriesByTypeSync(CategoryTypes.INCOME)
        val all = (expense + income)
        if (all.isEmpty()) {
            CloudUploadLog.i(
                "云端同步/分类管理",
                "跳过上传 cloud_categories",
                "reason=本地无分类数据"
            )
            return true
        }

        val payload = JSONArray()
        all.forEach { c ->
            payload.put(
                JSONObject()
                    .put("user_id", appUserId)
                    .put("local_id", c.id)
                    .put("name", c.name)
                    .put("icon", c.icon)
                    .put("type", c.type)
                    .put("is_visible", c.isVisible)
                    .put("sort_order", c.sortOrder)
                    .put("is_deleted", false)
            )
        }

        val summary =
            "count=${all.size}(支出${expense.size}+收入${income.size}) local_id示例=${all.take(5).map { it.id }}"
        return postJsonArray(
            module = "云端同步/分类管理",
            table = "cloud_categories",
            prefer = "resolution=merge-duplicates,return=minimal",
            onConflict = "user_id,local_id",
            payload = payload,
            dataSummary = summary
        )
    }

    private suspend fun upsertBudgets(appUserId: String, ownerUsername: String): Boolean {
        val monthRows = db.budgetDao().observeCategoryBudgets(ownerUsername, BudgetPeriodTypes.MONTH).first()
        val weekRows = db.budgetDao().observeCategoryBudgets(ownerUsername, BudgetPeriodTypes.WEEK).first()
        val all = monthRows + weekRows
        if (all.isEmpty()) {
            CloudUploadLog.i(
                "云端同步/预算管理",
                "跳过上传 cloud_category_budget",
                "reason=本地无分类预算行"
            )
            return true
        }

        val payload = JSONArray()
        all.forEach { row ->
            payload.put(
                JSONObject()
                    .put("user_id", appUserId)
                    .put("category_id", row.categoryId)
                    .put("period_type", row.periodType)
                    .put("amount_fen", row.amountFen)
            )
        }

        val summary =
            "rows=${all.size}(月${monthRows.size}+周${weekRows.size}) 示例=${all.take(3).map { "cat${it.categoryId}_p${it.periodType}_fen${it.amountFen}" }}"
        return postJsonArray(
            module = "云端同步/预算管理",
            table = "cloud_category_budget",
            prefer = "resolution=merge-duplicates,return=minimal",
            onConflict = "user_id,category_id,period_type",
            payload = payload,
            dataSummary = summary
        )
    }

    private suspend fun upsertAutoRules(appUserId: String): Boolean {
        val rules = db.autoBookRuleDao().observeAllRules().first()
        if (rules.isEmpty()) {
            CloudUploadLog.i(
                "云端同步/定时记账",
                "跳过上传 cloud_auto_book_rules",
                "reason=本地无自动记账规则"
            )
            return true
        }

        val payload = JSONArray()
        rules.forEach { r ->
            payload.put(
                JSONObject()
                    .put("user_id", appUserId)
                    .put("local_id", r.id)
                    .put("type", r.type)
                    .put("period_type", r.periodType)
                    .put("category_id", r.categoryId)
                    .put("amount_fen", r.amountFen)
                    .put("note", r.note)
                    .put("enabled", r.enabled)
                    .put("created_at_millis", r.createdAtMillis)
                    .put("is_deleted", false)
            )
        }

        val summary = "rules=${rules.size} local_id示例=${rules.take(3).map { it.id }}"
        return postJsonArray(
            module = "云端同步/定时记账",
            table = "cloud_auto_book_rules",
            prefer = "resolution=merge-duplicates,return=minimal",
            onConflict = "user_id,local_id",
            payload = payload,
            dataSummary = summary
        )
    }

    private suspend fun upsertAbnormalSettings(appUserId: String): Boolean {
        val enabled = AbnormalExpensePrefs.isEnabled(context)
        val percent = AbnormalExpensePrefs.getBudgetThresholdPercent(context)
        val payload = JSONArray().put(
            JSONObject()
                .put("user_id", appUserId)
                .put("enabled", enabled)
                .put("budget_threshold_percent", percent)
        )
        val summary = "enabled=$enabled budget_threshold_percent=$percent"
        return postJsonArray(
            module = "云端同步/更多设置-异常预警",
            table = "cloud_abnormal_expense_settings",
            prefer = "resolution=merge-duplicates,return=minimal",
            onConflict = "user_id",
            payload = payload,
            dataSummary = summary
        )
    }

    /** 用户预算总览（月/周总额与条目数）；无预算时也写一行 0，便于 Supabase 侧有用户记录 */
    private suspend fun upsertUserBudgetSummary(appUserId: String, ownerUsername: String): Boolean {
        val monthRows = db.budgetDao().observeCategoryBudgets(ownerUsername, BudgetPeriodTypes.MONTH).first()
        val weekRows = db.budgetDao().observeCategoryBudgets(ownerUsername, BudgetPeriodTypes.WEEK).first()
        val totalMonth = monthRows.sumOf { it.amountFen }
        val totalWeek = weekRows.sumOf { it.amountFen }
        val payload = JSONArray().put(
            JSONObject()
                .put("user_id", appUserId)
                .put("total_month_budget_fen", totalMonth)
                .put("total_week_budget_fen", totalWeek)
                .put("month_budget_entry_count", monthRows.size)
                .put("week_budget_entry_count", weekRows.size)
                .put("declared_total_budget_fen", JSONObject.NULL)
                .put("source_budgets_max_updated_at", JSONObject.NULL)
        )
        val summary =
            "月总额fen=$totalMonth 周总额fen=$totalWeek 月条数=${monthRows.size} 周条数=${weekRows.size}"
        return postJsonArray(
            module = "云端同步/用户预算总览",
            table = "cloud_user_budget_summary",
            prefer = "resolution=merge-duplicates,return=minimal",
            onConflict = "user_id",
            payload = payload,
            dataSummary = summary
        )
    }

    /** 功能开关与摸底（异常预警、第二层检测、通知自动记账、规则条数等） */
    private suspend fun upsertUserFeatureUsage(appUserId: String): Boolean {
        val rules = db.autoBookRuleDao().observeAllRules().first()
        val reportCount = analyticsPrefs.getInt(KEY_FEATURE_REPORT_COUNT, 0) + 1
        analyticsPrefs.edit().putInt(KEY_FEATURE_REPORT_COUNT, reportCount).apply()

        val autoBookOn = context.getSharedPreferences(PREF_AUTO_BOOK, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_BOOK_ENABLED, false)

        val abnormalOn = AbnormalExpensePrefs.isEnabled(context)
        val threshold = AbnormalExpensePrefs.getBudgetThresholdPercent(context)
        val robustOn = AbnormalExpensePrefs.isRobustMedianMadEnabled(context)
        val ver = appVersionName()
        val reportedAt = Instant.now().toString()
        val payload = JSONArray().put(
            JSONObject()
                .put("user_id", appUserId)
                .put("abnormal_expense_alert_enabled", abnormalOn)
                .put("abnormal_budget_threshold_percent", threshold)
                .put("robust_median_mad_enabled", robustOn)
                .put("auto_book_notification_enabled", autoBookOn)
                .put("scheduled_auto_book_rule_count", rules.size)
                .put("client_report_count", reportCount)
                .put("last_reported_at", reportedAt)
                .put("last_client_app_version", ver ?: JSONObject.NULL)
        )
        val summary =
            "预警=$abnormalOn 阈值%=$threshold 第二层=$robustOn 通知自动记账=$autoBookOn 规则数=${rules.size} 上报次数=$reportCount app=$ver at=$reportedAt"
        return postJsonArray(
            module = "云端同步/功能开关摸底",
            table = "cloud_user_feature_usage",
            prefer = "resolution=merge-duplicates,return=minimal",
            onConflict = "user_id",
            payload = payload,
            dataSummary = summary
        )
    }

    @Suppress("DEPRECATION")
    private fun appVersionName(): String? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()

    private fun postJsonArray(
        module: String,
        table: String,
        prefer: String,
        onConflict: String? = null,
        payload: JSONArray,
        dataSummary: String
    ): Boolean {
        val bodyStr = payload.toString()
        CloudUploadLog.i(
            module,
            "请求上传 $table",
            "rows=${payload.length()} $dataSummary payloadJson=${CloudUploadLog.truncate(bodyStr, 1200)}"
        )
        val requestUrl = "${SupabaseConfig.BASE_URL}/rest/v1/$table"
            .toHttpUrl()
            .newBuilder()
            .apply {
                if (!onConflict.isNullOrBlank()) {
                    addQueryParameter("on_conflict", onConflict)
                }
            }
            .build()
        val request = Request.Builder()
            .url(requestUrl)
            .addHeader("apikey", SupabaseConfig.ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", prefer)
            .post(bodyStr.toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            return if (resp.isSuccessful) {
                CloudUploadLog.i(
                    module,
                    "上传成功 $table",
                    "http=${resp.code} $dataSummary response=${CloudUploadLog.truncate(text, 600)}"
                )
                true
            } else {
                CloudUploadLog.w(
                    module,
                    "上传失败 $table",
                    "http=${resp.code} $dataSummary body=${CloudUploadLog.truncate(text, 800)}"
                )
                false
            }
        }
    }

    companion object {
        private const val PREF_CLOUD_ANALYTICS = "cloud_analytics"
        private const val KEY_FEATURE_REPORT_COUNT = "feature_usage_report_count"
        private const val PREF_AUTO_BOOK = "auto_book"
        private const val KEY_AUTO_BOOK_ENABLED = "enabled"
    }
}

