package com.example.tallybook.data.remote

import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class SupabaseProfileService {
    private val client = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun upsertProfile(accessToken: String, userId: String, username: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONArray().put(
                    JSONObject()
                        .put("id", userId)
                        .put("username", username.trim())
                )
                CloudUploadLog.i(
                    "云端同步/用户资料",
                    "POST profiles",
                    "userId=$userId username=${username.trim()} payload=${CloudUploadLog.truncate(payload.toString(), 400)}"
                )

                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/rest/v1/profiles")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Authorization", "Bearer $accessToken")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()

                client.newCall(request).execute().use { resp ->
                    val msg = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "云端同步/用户资料",
                            "POST profiles 失败",
                            "http=${resp.code} ${CloudUploadLog.truncate(msg, 500)}"
                        )
                        error("Supabase profiles upsert failed: ${resp.code} $msg")
                    }
                    CloudUploadLog.i(
                        "云端同步/用户资料",
                        "POST profiles 成功",
                        "userId=$userId username=${username.trim()}"
                    )
                }
            }
        }
}
