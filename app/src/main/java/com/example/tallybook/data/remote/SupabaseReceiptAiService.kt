package com.example.tallybook.data.remote

import com.example.tallybook.utils.CloudUploadLog
import com.example.tallybook.utils.ReceiptPhotoLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReceiptAiParseResult(
    val amountYuan: Double,
    val type: Int,
    val note: String,
    val categoryHint: String,
    val categoryLocalId: Int?,
    val timeMillis: Long
)

class SupabaseReceiptAiService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val functionSlug = "smooth-service"

    suspend fun parseReceiptByAi(
        ocrText: String,
        appUserId: String?,
        expenseCategories: List<Pair<Int, String>> = emptyList()
    ): Result<ReceiptAiParseResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ocrText.isNotBlank()) { "ocr_text_empty" }
                val body = JSONObject()
                    .put("ocr_text", ocrText)
                    .put("user_id", appUserId ?: JSONObject.NULL)
                if (expenseCategories.isNotEmpty()) {
                    val arr = org.json.JSONArray()
                    expenseCategories.forEach { (id, name) ->
                        arr.put(
                            JSONObject()
                                .put("id", id)
                                .put("name", name)
                        )
                    }
                    body.put("expense_categories", arr)
                }
                val req = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/functions/v1/$functionSlug/app/receipt/parse")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                val httpStart = System.currentTimeMillis()
                client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    ReceiptPhotoLog.detail(
                        "ai子步骤",
                        "edge_parse_http",
                        "http=${resp.code} ocr_len=${ocrText.length} ms=${System.currentTimeMillis() - httpStart}"
                    )
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "云端同步/拍照AI解析",
                            "POST app/receipt/parse 失败",
                            "http=${resp.code} ${CloudUploadLog.truncate(text, 600)}"
                        )
                        error("ai_parse_http_${resp.code}")
                    }
                    val obj = JSONObject(text)
                    val result = ReceiptAiParseResult(
                        amountYuan = obj.optDouble("amount_yuan", 0.0),
                        type = if (obj.optInt("type", 1) == 0) 0 else 1,
                        note = obj.optString("note", ""),
                        categoryHint = obj.optString("category_hint", ""),
                        categoryLocalId = if (obj.has("category_local_id") && !obj.isNull("category_local_id")) {
                            obj.optInt("category_local_id")
                        } else null,
                        timeMillis = obj.optLong("time_millis", System.currentTimeMillis())
                    )
                    if (result.amountYuan <= 0.0) error("ai_parse_amount_invalid")
                    result
                }
            }
        }

    suspend fun parseReceiptImageByAi(imageUrl: String, appUserId: String?): Result<ReceiptAiParseResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(imageUrl.isNotBlank()) { "image_url_empty" }
                val body = JSONObject()
                    .put("image_url", imageUrl)
                    .put("user_id", appUserId ?: JSONObject.NULL)
                val req = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/functions/v1/$functionSlug/app/receipt/parse-image")
                    .addHeader("apikey", SupabaseConfig.ANON_KEY)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        CloudUploadLog.w(
                            "云端同步/拍照AI解析",
                            "POST app/receipt/parse-image 失败",
                            "http=${resp.code} ${CloudUploadLog.truncate(text, 600)}"
                        )
                        error("ai_parse_image_http_${resp.code}")
                    }
                    val obj = JSONObject(text)
                    val result = ReceiptAiParseResult(
                        amountYuan = obj.optDouble("amount_yuan", 0.0),
                        type = if (obj.optInt("type", 1) == 0) 0 else 1,
                        note = obj.optString("note", ""),
                        categoryHint = obj.optString("category_hint", ""),
                        categoryLocalId = if (obj.has("category_local_id") && !obj.isNull("category_local_id")) {
                            obj.optInt("category_local_id")
                        } else null,
                        timeMillis = obj.optLong("time_millis", System.currentTimeMillis())
                    )
                    if (result.amountYuan <= 0.0) error("ai_parse_image_amount_invalid")
                    result
                }
            }
        }
}
