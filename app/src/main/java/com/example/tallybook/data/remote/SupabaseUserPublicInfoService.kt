package com.example.tallybook.data.remote

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.CloudUploadLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class UserPublicInfoDto(
    val nickname: String,
    val avatarUrl: String?
)

class SupabaseUserPublicInfoService(
    private val context: Context
) {
    private val profileTable = "cloud_user_public_info"
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun uploadAvatar(ownerUsername: String, avatarUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
                val objectPath = "${appUserId}/avatar_${System.currentTimeMillis()}.jpg"
                val mime = context.contentResolver.getType(avatarUri) ?: "image/jpeg"
                val bytes = readBytes(context.contentResolver, avatarUri)
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/storage/v1/object/avatars/$objectPath")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                    .addHeader("Content-Type", mime)
                    .addHeader("x-upsert", "true")
                    .post(bytes.toRequestBody(mime.toMediaType()))
                    .build()
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "云端同步/用户资料",
                            "POST avatars 失败",
                            "http=${resp.code} user=$ownerUsername ${CloudUploadLog.truncate(text, 400)}"
                        )
                        error("upload avatar failed: ${resp.code} $text")
                    }
                }
                val publicUrl = "${SupabaseConfig.BASE_URL}/storage/v1/object/public/avatars/$objectPath"
                CloudUploadLog.i(
                    "云端同步/用户资料",
                    "POST avatars 成功",
                    "user=$ownerUsername appUserId=$appUserId path=$objectPath"
                )
                publicUrl
            }
        }

    suspend fun upsertUserPublicInfo(
        ownerUsername: String,
        nickname: String,
        avatarUrl: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
            val payload = JSONArray().put(
                JSONObject()
                    .put("user_id", appUserId)
                    .put("nickname", nickname.trim().ifBlank { ownerUsername })
                    .put("avatar_url", avatarUrl ?: JSONObject.NULL)
            )
            val request = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/rest/v1/$profileTable")
                .addHeader("apikey", SupabaseConfig.ANON_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = "table=$profileTable http=${resp.code} body=${CloudUploadLog.truncate(text, 400)}"
                    CloudUploadLog.w(
                        "云端同步/用户资料",
                        "POST $profileTable 失败",
                        "user=$ownerUsername $detail"
                    )
                    error("upsert profile failed: $detail")
                }
            }
            CloudUploadLog.i(
                "云端同步/用户资料",
                "POST 用户资料成功",
                "user=$ownerUsername appUserId=$appUserId table=$profileTable"
            )
        }
    }

    suspend fun fetchUserPublicInfo(ownerUsername: String): Result<UserPublicInfoDto?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
                UUID.fromString(appUserId)
                val url =
                    "${SupabaseConfig.BASE_URL}/rest/v1/$profileTable?select=nickname,avatar_url&user_id=eq.$appUserId&limit=1"
                val request = Request.Builder()
                    .url(url)
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                    .build()
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "云端同步/用户资料",
                            "GET $profileTable 失败",
                            "http=${resp.code} user=$ownerUsername ${CloudUploadLog.truncate(text, 400)}"
                        )
                        error("fetch profile failed: table=$profileTable http=${resp.code}")
                    }
                    val arr = JSONArray(text)
                    if (arr.length() == 0) return@use null
                    val obj = arr.getJSONObject(0)
                    UserPublicInfoDto(
                        nickname = obj.optString("nickname", ownerUsername),
                        avatarUrl = obj.optString("avatar_url").ifBlank { null }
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

    private fun readBytes(resolver: ContentResolver, uri: Uri): ByteArray {
        return resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot open image: $uri")
    }
}
