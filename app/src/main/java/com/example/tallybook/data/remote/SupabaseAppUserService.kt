package com.example.tallybook.data.remote

import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 不使用 Supabase Auth：改用自建 app_users 表（username 唯一）。
 * 该方案需要你在 Supabase 对 app_users / cloud_records 关闭 RLS（或写允许 anon 的策略）。
 */
class SupabaseAppUserService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun ensureAppUserId(username: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val u = username.trim()
            require(u.isNotBlank()) { "username blank" }

            // 1) 先查
            val queryUrl = "${SupabaseConfig.BASE_URL}/rest/v1/app_users"
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("select", "id")
                .addQueryParameter("username", "eq.$u")
                .build()

            val getReq = Request.Builder()
                .url(queryUrl)
                .addHeader("apikey", SupabaseConfig.ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                .build()

            client.newCall(getReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val arr = JSONArray(text)
                    if (arr.length() > 0) {
                        val id = arr.getJSONObject(0).getString("id")
                        CloudUploadLog.i(
                            "云端同步/app用户",
                            "GET app_users 已存在",
                            "username=$u user_id=$id"
                        )
                        return@runCatching id
                    }
                }
            }

            // 2) 没有则插入（merge duplicates）
            val payload = JSONArray().put(
                JSONObject().put("username", u)
            )
            CloudUploadLog.i(
                "云端同步/app用户",
                "POST app_users 新建",
                "username=$u payload=${CloudUploadLog.truncate(payload.toString(), 400)}"
            )
            val postReq = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/rest/v1/app_users")
                .addHeader("apikey", SupabaseConfig.ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
                .post(payload.toString().toRequestBody(jsonType))
                .build()

            client.newCall(postReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    CloudUploadLog.w(
                        "云端同步/app用户",
                        "POST app_users 失败",
                        "http=${resp.code} username=$u ${CloudUploadLog.truncate(text, 500)}"
                    )
                    error("app_users insert failed: ${resp.code} $text")
                }
                val arr = JSONArray(text)
                if (arr.length() <= 0) error("app_users insert empty")
                val newId = arr.getJSONObject(0).getString("id")
                CloudUploadLog.i(
                    "云端同步/app用户",
                    "POST app_users 成功",
                    "username=$u user_id=$newId"
                )
                newId
            }
        }
    }
}

