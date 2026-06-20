package com.example.tallybook.data.remote

import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

data class AiMonthlySummary(
    val summaryMonth: String,
    val summaryTime: String,
    val aiSummary: String
)

class SupabaseAiSummaryService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchCurrentMonthSummary(userId: String): Result<AiMonthlySummary?> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!SupabaseConfig.isConfigured()) error("supabase_not_configured")

                val zone = ZoneId.systemDefault()
                val monthStart = LocalDate.now(zone).withDayOfMonth(1)
                val monthText = monthStart.format(DateTimeFormatter.ISO_DATE)

                CloudUploadLog.i(
                    MODULE,
                    "开始请求",
                    "user_id=$userId login_month_filter=$monthText zone=$zone baseUrl=${SupabaseConfig.BASE_URL}"
                )

                val url = buildSummaryUrl(
                    userId = userId,
                    summaryMonthEq = monthText,
                    limit = 1
                )

                val response = executeGet(url)
                logHttpResult(
                    action = "GET cloud_ai_monthly_summaries（当月）",
                    requestUrl = url,
                    response = response
                )

                if (!response.isSuccessful) {
                    error("fetch_ai_summary_failed_${response.code}: ${response.body}")
                }

                val arr = JSONArray(response.body)
                if (arr.length() == 0) {
                    CloudUploadLog.w(
                        MODULE,
                        "当月无命中记录",
                        "user_id=$userId summary_month=$monthText 响应为空数组 []，将诊断该用户其它月份数据"
                    )
                    logUserSummaryDiagnostics(userId)
                    return@runCatching null
                }

                val obj = arr.getJSONObject(0)
                val result = AiMonthlySummary(
                    summaryMonth = obj.optString("summary_month", ""),
                    summaryTime = obj.optString("summary_time", ""),
                    aiSummary = obj.optString("ai_summary", "")
                )

                CloudUploadLog.i(
                    MODULE,
                    "解析成功",
                    "summary_month=${result.summaryMonth} summary_time=${result.summaryTime} " +
                        "ai_summary_len=${result.aiSummary.length} " +
                        "preview=${CloudUploadLog.truncate(result.aiSummary, 200)}"
                )

                if (result.aiSummary.isBlank()) {
                    CloudUploadLog.w(
                        MODULE,
                        "命中行但 ai_summary 为空",
                        "rawRow=${CloudUploadLog.truncate(obj.toString(), 800)}"
                    )
                }

                result
            }
        }

    /** 诊断：列出该用户最近几条总结（不筛月份），便于对比 summary_month 格式是否一致 */
    private fun logUserSummaryDiagnostics(userId: String) {
        runCatching {
            val url = buildSummaryUrl(userId = userId, summaryMonthEq = null, limit = 5)
            val response = executeGet(url)
            logHttpResult(
                action = "GET cloud_ai_monthly_summaries（诊断-最近5条）",
                requestUrl = url,
                response = response
            )
            if (!response.isSuccessful) return

            val arr = JSONArray(response.body)
            if (arr.length() == 0) {
                CloudUploadLog.w(
                    MODULE,
                    "诊断结果",
                    "user_id=$userId 通过 anon REST 返回 []。" +
                        "若 Table Editor 能看到数据：多为 RLS 未放行 anon（http=200 仍为空）；" +
                        "或数据在其它表/其它项目。请执行 docs/supabase_cloud_ai_monthly_summaries.sql 关闭 RLS 或添加 select 策略"
                )
                return
            }

            val lines = buildString {
                append("共返回 ${arr.length()} 条（最多5条）: ")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    append("[")
                    append("summary_month=").append(o.optString("summary_month", "?"))
                    append(", summary_time=").append(o.optString("summary_time", "?"))
                    append(", ai_len=").append(o.optString("ai_summary", "").length)
                    append("] ")
                }
            }
            CloudUploadLog.w(MODULE, "诊断结果", lines)
        }.onFailure {
            CloudUploadLog.w(MODULE, "诊断请求失败", it.message ?: it.toString())
        }
    }

    private fun buildSummaryUrl(
        userId: String,
        summaryMonthEq: String?,
        limit: Int
    ): String {
        val builder = "${SupabaseConfig.BASE_URL}/rest/v1/cloud_ai_monthly_summaries"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("select", "summary_month,summary_time,ai_summary,user_id")
            .addQueryParameter("user_id", "eq.$userId")
            .addQueryParameter("order", "summary_time.desc")
            .addQueryParameter("limit", limit.toString())

        if (!summaryMonthEq.isNullOrBlank()) {
            builder.addQueryParameter("summary_month", "eq.$summaryMonthEq")
        }
        return builder.build().toString()
    }

    private data class HttpResult(
        val code: Int,
        val body: String,
        val isSuccessful: Boolean
    )

    private fun executeGet(url: String): HttpResult {
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
            .get()
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            return HttpResult(
                code = resp.code,
                body = text,
                isSuccessful = resp.isSuccessful
            )
        }
    }

    private fun logHttpResult(action: String, requestUrl: String, response: HttpResult) {
        val status = if (response.isSuccessful) "成功" else "失败"
        CloudUploadLog.i(
            MODULE,
            "$action $status",
            "http=${response.code} url=$requestUrl body=${CloudUploadLog.truncate(response.body, 1500)}"
        )
    }

    companion object {
        private const val MODULE = "AI总结/读取"
    }
}
