package com.example.tallybook.utils

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 云端上传/同步统一日志：模块名、时间、数据摘要（Logcat 过滤 TAG：[TallyCloudUpload]）
 */
object CloudUploadLog {
    const val TAG = "TallyCloudUpload"

    private fun timeString(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date())

    fun truncate(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max) + "…(共${s.length}字符)"

    /** 成功或一般信息 */
    fun i(module: String, action: String, dataSummary: String? = null) {
        val sb = StringBuilder()
        sb.append("time=").append(timeString())
        sb.append(" | module=").append(module)
        sb.append(" | action=").append(action)
        if (!dataSummary.isNullOrBlank()) sb.append(" | ").append(dataSummary)
        Log.i(TAG, sb.toString())
    }

    /** 失败或异常响应 */
    fun w(module: String, action: String, detail: String? = null) {
        val sb = StringBuilder()
        sb.append("time=").append(timeString())
        sb.append(" | module=").append(module)
        sb.append(" | action=").append(action)
        if (!detail.isNullOrBlank()) sb.append(" | ").append(truncate(detail, 1500))
        Log.w(TAG, sb.toString())
    }
}
