package com.example.tallybook.data.remote

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.CloudUploadLog
import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import java.time.Instant
import okhttp3.HttpUrl.Companion.toHttpUrl

class SupabaseSyncService(
    private val db: AppDatabase,
    private val context: Context
) {
    private val expenseRepo = ExpenseRecordRepository(db)
    private val categoryRepo = CategoryRepository(db)
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun syncDownThenUp(ownerUsername: String): Boolean {
        val downOk = syncDownRecords(ownerUsername)
        val upOk = syncUpRecords(ownerUsername)
        return downOk && upOk
    }

    /**
     * 优先将本地未同步账单推送到云端，再拉取增量合并（适合启动时「先上传」）。
     */
    suspend fun syncUpThenDown(ownerUsername: String): Boolean {
        val upOk = syncUpRecords(ownerUsername)
        val downOk = syncDownRecords(ownerUsername)
        return upOk && downOk
    }

    /** 从云端拉取增量（按 cloud_records.updated_at）并合并到本地 */
    suspend fun syncDownRecords(ownerUsername: String): Boolean {
        if (!SupabaseConfig.isConfigured()) return false
        val userId = AuthPrefs.getCloudAppUserId(context, ownerUsername).orEmpty()
        if (userId.isBlank()) return false

        val lastPulledMs = AuthPrefs.getLastPulledCloudUpdatedAtMillis(context, ownerUsername)

        val url = "${SupabaseConfig.BASE_URL}/rest/v1/cloud_records"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("select", "id,user_id,local_id,category_id,amount_fen,note,time_millis,type,is_deleted,updated_at")
            .addQueryParameter("user_id", "eq.$userId")
            .addQueryParameter("order", "updated_at.asc")
            .apply {
                if (lastPulledMs > 0L) {
                    val iso = Instant.ofEpochMilli(lastPulledMs).toString()
                    addQueryParameter("updated_at", "gt.$iso")
                }
            }
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
            .build()

        CloudUploadLog.i(
            "云端同步/记账账单-拉取",
            "GET cloud_records 增量",
            "user=$ownerUsername lastPulledMs=$lastPulledMs filterUpdatedAfter=${lastPulledMs > 0}"
        )
        var maxPulledMs = lastPulledMs
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                CloudUploadLog.w(
                    "云端同步/记账账单-拉取",
                    "GET cloud_records 失败",
                    "http=${resp.code} body=${CloudUploadLog.truncate(text, 600)}"
                )
                return false
            }
            val arr = JSONArray(text)
            CloudUploadLog.i(
                "云端同步/记账账单-拉取",
                "GET cloud_records 成功",
                "mergedRows=${arr.length()} user=$ownerUsername"
            )
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val cloudId = obj.getString("id")
                val isDeleted = obj.optBoolean("is_deleted", false)
                val updatedAtIso = obj.optString("updated_at")
                val updatedMs = runCatching { Instant.parse(updatedAtIso).toEpochMilli() }.getOrNull() ?: 0L
                if (updatedMs > maxPulledMs) maxPulledMs = updatedMs

                val existing = expenseRepo.findByCloudId(ownerUsername, cloudId)
                if (isDeleted) {
                    if (existing != null) {
                        expenseRepo.deleteExpenseRecord(existing.id)
                    }
                    continue
                }

                val categoryId = obj.getInt("category_id")
                val amountFen = obj.getLong("amount_fen")
                val timeMillis = obj.getLong("time_millis")
                val note = obj.optString("note", "")

                val merged = if (existing != null) {
                    existing.copy(
                        categoryId = categoryId,
                        amountFen = amountFen,
                        timeMillis = timeMillis,
                        note = note,
                        cloudUpdatedAtMillis = updatedMs
                    )
                } else {
                    com.example.tallybook.data.local.entity.ExpenseRecord(
                        ownerUsername = ownerUsername,
                        cloudId = cloudId,
                        cloudUpdatedAtMillis = updatedMs,
                        categoryId = categoryId,
                        amountFen = amountFen,
                        timeMillis = timeMillis,
                        note = note
                    )
                }
                expenseRepo.insertExpenseRecord(merged)
            }
        }

        if (maxPulledMs > lastPulledMs) {
            AuthPrefs.setLastPulledCloudUpdatedAtMillis(context, ownerUsername, maxPulledMs)
        }
        return true
    }

    /** 将本地未上云的新增记录推到云端，并把云端 id 回写到本地 */
    suspend fun syncUpRecords(ownerUsername: String): Boolean {
        if (!SupabaseConfig.isConfigured()) return false
        val userId = AuthPrefs.getCloudAppUserId(context, ownerUsername).orEmpty()
        if (userId.isBlank()) return false

        val unsynced = expenseRepo.getUnsyncedRecords(ownerUsername)
        if (unsynced.isEmpty()) {
            CloudUploadLog.i(
                "云端同步/记账账单-上传",
                "跳过 POST cloud_records",
                "reason=无未同步本地账单 user=$ownerUsername"
            )
            return true
        }

        val categoryTypeMap = buildCategoryTypeMap()
        val payload = JSONArray()
        unsynced.forEach { row ->
            val type = categoryTypeMap[row.categoryId] ?: CategoryTypes.EXPENSE
            val item = JSONObject()
                .put("user_id", userId)
                .put("local_id", row.id)
                .put("category_id", row.categoryId)
                .put("amount_fen", row.amountFen)
                .put("note", row.note)
                .put("time_millis", row.timeMillis)
                .put("type", type)
                .put("is_deleted", false)
            payload.put(item)
        }
        if (payload.length() == 0) return true

        val bodyStr = payload.toString()
        val summary =
            "user=$ownerUsername 待上传条数=${unsynced.size} local_id=${unsynced.map { it.id }} category_id=${unsynced.map { it.categoryId }}"
        CloudUploadLog.i(
            "云端同步/记账账单-上传",
            "POST cloud_records",
            "$summary payloadJson=${CloudUploadLog.truncate(bodyStr, 1200)}"
        )

        val request = Request.Builder()
            .url("${SupabaseConfig.BASE_URL}/rest/v1/cloud_records")
            .addHeader("apikey", SupabaseConfig.ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
            .post(bodyStr.toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                CloudUploadLog.w(
                    "云端同步/记账账单-上传",
                    "POST cloud_records 失败",
                    "http=${resp.code} $summary body=${CloudUploadLog.truncate(text, 800)}"
                )
                return false
            }
            CloudUploadLog.i(
                "云端同步/记账账单-上传",
                "POST cloud_records 成功",
                "$summary response=${CloudUploadLog.truncate(text, 800)}"
            )
            // 回写 cloudId / cloudUpdatedAtMillis
            val arr = JSONArray(text)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val cloudId = obj.getString("id")
                val localId = obj.optLong("local_id", 0L)
                val updatedAtIso = obj.optString("updated_at")
                val updatedMs = runCatching { Instant.parse(updatedAtIso).toEpochMilli() }.getOrNull() ?: 0L
                val match = unsynced.firstOrNull { it.id == localId } ?: continue
                val updated = match.copy(
                    cloudId = cloudId,
                    cloudUpdatedAtMillis = updatedMs
                )
                expenseRepo.insertExpenseRecord(updated)
            }
        }
        return true
    }

    private suspend fun buildCategoryTypeMap(): Map<Int, Int> {
        val expense = categoryRepo.getCategoriesSync(CategoryTypes.EXPENSE).associate { it.id to CategoryTypes.EXPENSE }
        val income = categoryRepo.getCategoriesSync(CategoryTypes.INCOME).associate { it.id to CategoryTypes.INCOME }
        return expense + income
    }

}
