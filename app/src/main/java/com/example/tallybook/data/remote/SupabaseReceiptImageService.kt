package com.example.tallybook.data.remote

import android.content.Context
import android.net.Uri
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.CloudUploadLog
import com.example.tallybook.utils.ReceiptImageUploadCompress
import com.example.tallybook.utils.ReceiptPhotoLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class ReceiptImageUploadResult(
    val objectPath: String,
    val publicUrl: String
)

class SupabaseReceiptImageService(
    private val context: Context
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val bucketId = "receipt-images"

    suspend fun uploadReceiptImage(ownerUsername: String, imageUri: Uri): Result<ReceiptImageUploadResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appUserId = cachedOrEnsureAppUserId(ownerUsername).getOrThrow()
                val readStart = System.currentTimeMillis()
                val prepared = ReceiptImageUploadCompress.prepare(context.contentResolver, imageUri)
                val bytes = prepared.bytes
                val mime = prepared.mime
                ReceiptPhotoLog.detail(
                    "upload子步骤",
                    "read_compress",
                    "mime=$mime bytes=${bytes.size} ms=${System.currentTimeMillis() - readStart}"
                )
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                val ext = prepared.fileExt
                val objectPath = "$appUserId/$date/${UUID.randomUUID()}.$ext"

                val uploadReq = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/storage/v1/object/$bucketId/$objectPath")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                    .addHeader("Content-Type", mime)
                    .addHeader("x-upsert", "true")
                    .post(bytes.toRequestBody(mime.toMediaType()))
                    .build()

                val storageStart = System.currentTimeMillis()
                client.newCall(uploadReq).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    ReceiptPhotoLog.detail(
                        "upload子步骤",
                        "storage_post",
                        "http=${resp.code} ms=${System.currentTimeMillis() - storageStart}"
                    )
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "云端同步/拍照记账",
                            "POST Storage receipt-images 失败",
                            "http=${resp.code} user=$ownerUsername ${CloudUploadLog.truncate(text, 500)}"
                        )
                        error("upload receipt image failed: http=${resp.code}")
                    }
                }

                val payload = JSONArray().put(
                    JSONObject()
                        .put("user_id", appUserId)
                        .put("bucket_id", bucketId)
                        .put("object_path", objectPath)
                        .put("file_size", bytes.size.toLong())
                        .put("mime_type", mime)
                )
                val insertReq = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/rest/v1/receipt_images")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()

                val metaStart = System.currentTimeMillis()
                client.newCall(insertReq).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    ReceiptPhotoLog.detail(
                        "upload子步骤",
                        "receipt_images_post",
                        "http=${resp.code} ms=${System.currentTimeMillis() - metaStart}"
                    )
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "云端同步/拍照记账",
                            "POST receipt_images 失败",
                            "http=${resp.code} user=$ownerUsername ${CloudUploadLog.truncate(text, 500)}"
                        )
                        error("save receipt_images failed: http=${resp.code}")
                    }
                }

                CloudUploadLog.i(
                    "云端同步/拍照记账",
                    "上传并入库成功",
                    "user=$ownerUsername bucket=$bucketId object_path=$objectPath size=${bytes.size}"
                )
                val publicUrl = "${SupabaseConfig.BASE_URL}/storage/v1/object/public/$bucketId/$objectPath"
                ReceiptImageUploadResult(
                    objectPath = objectPath,
                    publicUrl = publicUrl
                )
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
