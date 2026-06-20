package com.example.tallybook.data.remote

import android.content.Context
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SupabaseCloudRecordService(
    private val context: Context
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun insertRecordFromImage(
        ownerUsername: String,
        categoryId: Int,
        amountFen: Long,
        timeMillis: Long,
        type: Int,
        note: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
            val payload = JSONArray().put(
                JSONObject()
                    .put("user_id", appUserId)
                    .put("local_id", JSONObject.NULL)
                    .put("category_id", categoryId)
                    .put("amount_fen", amountFen)
                    .put("note", note)
                    .put("time_millis", timeMillis)
                    .put("type", type)
                    .put("is_deleted", false)
            )
            val req = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/rest/v1/cloud_records")
                .addHeader("apikey", SupabaseConfig.ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    CloudUploadLog.w(
                        "云端同步/拍照AI入账",
                        "POST cloud_records 失败",
                        "http=${resp.code} user=$ownerUsername ${CloudUploadLog.truncate(text, 600)}"
                    )
                    error("insert cloud_records failed: http=${resp.code}")
                }
                CloudUploadLog.i(
                    "云端同步/拍照AI入账",
                    "POST cloud_records 成功",
                    "user=$ownerUsername categoryId=$categoryId amountFen=$amountFen type=$type"
                )
            }
        }
    }

    suspend fun softDeleteRecordByCloudId(
        ownerUsername: String,
        cloudId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (cloudId.isBlank()) error("cloud_id_blank")
            val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
            val body = JSONObject().put("is_deleted", true).toString()
            val url = "${SupabaseConfig.BASE_URL}/rest/v1/cloud_records"
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("id", "eq.$cloudId")
                .addQueryParameter("user_id", "eq.$appUserId")
                .build()
            val req = Request.Builder()
                .url(url)
                .addHeader("apikey", SupabaseConfig.ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(body.toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    CloudUploadLog.w(
                        "云端同步/首页删除",
                        "PATCH cloud_records 失败",
                        "http=${resp.code} user=$ownerUsername cloudId=$cloudId ${CloudUploadLog.truncate(text, 600)}"
                    )
                    error("soft delete cloud_records failed: http=${resp.code}")
                }
                CloudUploadLog.i(
                    "云端同步/首页删除",
                    "PATCH cloud_records 成功",
                    "user=$ownerUsername cloudId=$cloudId is_deleted=true"
                )
            }
        }
    }

    suspend fun updateRecordByCloudId(
        ownerUsername: String,
        cloudId: String,
        categoryId: Int,
        amountFen: Long,
        timeMillis: Long,
        note: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (cloudId.isBlank()) error("cloud_id_blank")
            val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
            val body = JSONObject()
                .put("category_id", categoryId)
                .put("amount_fen", amountFen)
                .put("time_millis", timeMillis)
                .put("note", note)
                .toString()
            val url = "${SupabaseConfig.BASE_URL}/rest/v1/cloud_records"
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("id", "eq.$cloudId")
                .addQueryParameter("user_id", "eq.$appUserId")
                .build()
            val req = Request.Builder()
                .url(url)
                .addHeader("apikey", SupabaseConfig.ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(body.toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    CloudUploadLog.w(
                        "云端同步/首页编辑",
                        "PATCH cloud_records 失败",
                        "http=${resp.code} user=$ownerUsername cloudId=$cloudId ${CloudUploadLog.truncate(text, 600)}"
                    )
                    error("update cloud_records failed: http=${resp.code}")
                }
                CloudUploadLog.i(
                    "云端同步/首页编辑",
                    "PATCH cloud_records 成功",
                    "user=$ownerUsername cloudId=$cloudId amountFen=$amountFen"
                )
            }
        }
    }

    private suspend fun cachedOrEnsureAppUserId(ownerUsername: String): Result<String> =
        withContext(Dispatchers.IO) {
            val cached = AuthPrefs.getCloudAppUserId(context, ownerUsername).orEmpty()
            if (cached.isNotBlank()) return@withContext Result.success(cached)
            SupabaseAppUserService().ensureAppUserId(ownerUsername).onSuccess {
                AuthPrefs.setCloudAppUserId(context, ownerUsername, it)
            }
        }
}
