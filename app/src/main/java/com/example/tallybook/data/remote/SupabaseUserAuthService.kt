package com.example.tallybook.data.remote

import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

class SupabaseUserAuthService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun register(username: String, password: String): Result<String> =
        callRpcUuid("app_register", username, password)

    suspend fun login(username: String, password: String): Result<String> =
        callRpcUuid("app_login", username, password)

    private suspend fun callRpcUuid(fn: String, username: String, password: String): Result<String> =
        withContext(Dispatchers.IO) {
            withTimeout(8_000) {
                runCatching {
                    if (!SupabaseConfig.isConfigured()) error("supabase_not_configured")
                    CloudUploadLog.i(
                        "登录注册/RPC",
                        "POST rpc/$fn",
                        "username=${username.trim()}（密码已省略）"
                    )
                    val body = JSONObject()
                        .put("p_username", username.trim())
                        .put("p_password", password)

                    val request = Request.Builder()
                        .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/$fn")
                        .addHeader("apikey", SupabaseConfig.ANON_KEY)
                        .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                        .addHeader("Content-Type", "application/json")
                        .post(body.toString().toRequestBody(jsonType))
                        .build()

                    client.newCall(request).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            CloudUploadLog.w(
                                "登录注册/RPC",
                                "rpc/$fn 失败",
                                "http=${resp.code} username=${username.trim()} ${CloudUploadLog.truncate(text, 400)}"
                            )
                            error("rpc_failed_${resp.code}_$text")
                        }
                        // PostgREST 对返回 uuid，body 通常是 JSON 字符串，如: "xxxxxxxx-...."
                        val cleaned = text.trim().trim('"')
                        UUID.fromString(cleaned) // validate
                        CloudUploadLog.i(
                            "登录注册/RPC",
                            "rpc/$fn 成功",
                            "username=${username.trim()} user_id=$cleaned"
                        )
                        cleaned
                    }
                }
            }
        }

}

