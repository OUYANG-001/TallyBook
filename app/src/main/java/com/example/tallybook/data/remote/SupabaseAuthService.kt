package com.example.tallybook.data.remote

import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest

data class SupabaseAuthSession(
    val accessToken: String,
    val userId: String
)

class SupabaseAuthService {
    private val client = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun signIn(username: String, password: String): Result<SupabaseAuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val email = toPseudoEmail(username)
                val body = JSONObject()
                    .put("email", email)
                    .put("password", password)
                CloudUploadLog.i(
                    "登录注册/SupabaseAuth",
                    "POST auth/v1/token 登录",
                    "pseudoEmail=$email（密码已省略）"
                )
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/auth/v1/token?grant_type=password")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "登录注册/SupabaseAuth",
                            "登录失败",
                            "http=${resp.code} ${CloudUploadLog.truncate(text, 400)}"
                        )
                        error("Supabase登录失败: ${resp.code}")
                    }
                    val json = JSONObject(text)
                    val token = json.getString("access_token")
                    val userId = json.getJSONObject("user").getString("id")
                    CloudUploadLog.i(
                        "登录注册/SupabaseAuth",
                        "登录成功",
                        "authUserId=$userId tokenLen=${token.length}"
                    )
                    SupabaseAuthSession(token, userId)
                }
            }
        }

    suspend fun signUp(username: String, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val email = toPseudoEmail(username)
                val body = JSONObject()
                    .put("email", email)
                    .put("password", password)
                CloudUploadLog.i(
                    "登录注册/SupabaseAuth",
                    "POST auth/v1/signup 注册",
                    "pseudoEmail=$email（密码已省略）"
                )
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/auth/v1/signup")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (resp.code == 200 || resp.code == 201) {
                        CloudUploadLog.i(
                            "登录注册/SupabaseAuth",
                            "注册成功",
                            "http=${resp.code}"
                        )
                        return@use
                    }

                    // 已注册不是致命错误，登录环节会继续 signIn
                    if (resp.code == 400 && text.contains("already", ignoreCase = true)) {
                        CloudUploadLog.i(
                            "登录注册/SupabaseAuth",
                            "注册跳过-账号已存在",
                            "http=${resp.code}"
                        )
                        return@use
                    }

                    CloudUploadLog.w(
                        "登录注册/SupabaseAuth",
                        "注册失败",
                        "http=${resp.code} ${CloudUploadLog.truncate(text, 400)}"
                    )
                    error("Supabase注册失败: ${resp.code} $text")
                }
            }
        }

    private fun toPseudoEmail(username: String): String {
        // 避免中文/特殊字符导致邮箱格式非法，统一映射成稳定可复现的邮箱
        val normalized = username.trim().lowercase()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return "u_$digest@tallybook.app"
    }
}
