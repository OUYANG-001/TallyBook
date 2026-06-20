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

class SupabaseFeedbackService(
    private val context: Context
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun submitFeedback(
        ownerUsername: String,
        content: String,
        rating: Int,
        contact: String?,
        imageUris: List<Uri>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            CloudUploadLog.i(
                "问题反馈/云端上传",
                "开始 submitFeedback",
                "user=$ownerUsername rating=$rating images=${imageUris.size} contentLen=${content.length}"
            )
            val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
            val feedbackId = createFeedback(appUserId, content, rating, contact, imageUris.size)

            // 上传图片并写入图片关联表
            imageUris.forEachIndexed { idx, uri ->
                val objPath = "${appUserId}/${feedbackId}/${idx}_${System.currentTimeMillis()}.jpg"
                uploadToStorage(uri, objPath)
                insertFeedbackImage(feedbackId, objPath, idx)
            }
            CloudUploadLog.i(
                "问题反馈/云端上传",
                "完成 submitFeedback",
                "feedbackId=$feedbackId 图片数=${imageUris.size}"
            )
        }
    }

    private suspend fun cachedOrEnsureAppUserId(ownerUsername: String): Result<String> =
        withContext(Dispatchers.IO) {
            val cached = AuthPrefs.getCloudAppUserId(context, ownerUsername).orEmpty()
            if (cached.isNotBlank()) return@withContext Result.success(cached)
            SupabaseAppUserService().ensureAppUserId(ownerUsername)
        }

    private fun createFeedback(
        appUserId: String,
        content: String,
        rating: Int,
        contact: String?,
        imageCount: Int
    ): String {
        val payload = JSONArray().put(
            JSONObject()
                .put("user_id", appUserId)
                .put("content", content)
                .put("rating", rating)
                .put("contact", contact ?: JSONObject.NULL)
                .put("image_count", imageCount)
                .put("is_deleted", false)
        )
        CloudUploadLog.i(
            "问题反馈/云端上传",
            "POST cloud_user_feedback",
            "user_id=$appUserId rating=$rating image_count=$imageCount payload=${CloudUploadLog.truncate(payload.toString(), 800)}"
        )

        val request = Request.Builder()
            .url("${SupabaseConfig.BASE_URL}/rest/v1/cloud_user_feedback")
            .addHeader("apikey", SupabaseConfig.ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
            .post(payload.toString().toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                CloudUploadLog.w(
                    "问题反馈/云端上传",
                    "POST cloud_user_feedback 失败",
                    "http=${resp.code} ${CloudUploadLog.truncate(text, 600)}"
                )
                error("createFeedback failed: ${resp.code} $text")
            }
            val arr = JSONArray(text)
            if (arr.length() == 0) error("createFeedback returned empty")
            val id = arr.getJSONObject(0).getString("id")
            CloudUploadLog.i(
                "问题反馈/云端上传",
                "POST cloud_user_feedback 成功",
                "feedbackId=$id"
            )
            return id
        }
    }

    private fun insertFeedbackImage(feedbackId: String, imagePath: String, sortOrder: Int) {
        val payload = JSONArray().put(
            JSONObject()
                .put("feedback_id", feedbackId)
                .put("image_path", imagePath)
                .put("sort_order", sortOrder)
        )

        CloudUploadLog.i(
            "问题反馈/云端上传",
            "POST cloud_user_feedback_images",
            "feedback_id=$feedbackId sort_order=$sortOrder path=$imagePath"
        )
        val request = Request.Builder()
            .url("${SupabaseConfig.BASE_URL}/rest/v1/cloud_user_feedback_images")
            .addHeader("apikey", SupabaseConfig.ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(payload.toString().toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                val text = resp.body?.string().orEmpty()
                CloudUploadLog.w(
                    "问题反馈/云端上传",
                    "POST cloud_user_feedback_images 失败",
                    "http=${resp.code} ${CloudUploadLog.truncate(text, 400)}"
                )
                error("insertFeedbackImage failed: ${resp.code} $text")
            }
            CloudUploadLog.i(
                "问题反馈/云端上传",
                "POST cloud_user_feedback_images 成功",
                "feedback_id=$feedbackId path=$imagePath"
            )
        }
    }

    private fun uploadToStorage(imageUri: Uri, objectPath: String) {
        val contentResolver = context.contentResolver
        val mime = contentResolver.getType(imageUri) ?: "image/jpeg"
        val bytes = readBytes(contentResolver, imageUri)

        val bucket = "feedback-images"
        CloudUploadLog.i(
            "问题反馈/云端上传",
            "POST Storage object",
            "bucket=$bucket path=$objectPath bytes=${bytes.size} mime=$mime"
        )
        // Supabase Storage：POST /storage/v1/object/{bucket}/{objectPath}
        val request = Request.Builder()
            .url("${SupabaseConfig.BASE_URL}/storage/v1/object/$bucket/$objectPath")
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
                    "问题反馈/云端上传",
                    "POST Storage 失败",
                    "http=${resp.code} path=$objectPath ${CloudUploadLog.truncate(text, 400)}"
                )
                error("uploadToStorage failed: ${resp.code} $text")
            }
            CloudUploadLog.i(
                "问题反馈/云端上传",
                "POST Storage 成功",
                "path=$objectPath bytes=${bytes.size}"
            )
        }
    }

    private fun readBytes(resolver: ContentResolver, uri: Uri): ByteArray {
        return resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot open image: $uri")
    }
}

