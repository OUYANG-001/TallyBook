package com.example.tallybook.utils

import android.os.SystemClock
import android.util.Log

/**
 * 拍照记账耗时日志（仅观测，不改变业务逻辑）。
 * Logcat 过滤：`tag:TallyReceiptPhoto`
 */
object ReceiptPhotoLog {
    const val TAG = "TallyReceiptPhoto"
    private const val MODULE = "拍照记账"

    fun start(session: String): Session = Session(session)

    /** 上传/AI 网络层单步耗时（不参与全流程 Session 汇总） */
    fun detail(subSession: String, step: String, detail: String? = null) {
        val msg = buildString {
            append('[').append(MODULE).append("] ").append(subSession)
            append(" | ").append(step)
            if (!detail.isNullOrBlank()) append(" | ").append(detail)
        }
        Log.i(TAG, msg)
    }

    class Session(private val session: String) {
        private val wallStartMs = SystemClock.elapsedRealtime()
        private var lastMarkMs = wallStartMs
        private val steps = mutableListOf<String>()

        fun step(name: String, detail: String? = null) {
            val now = SystemClock.elapsedRealtime()
            val stepMs = now - lastMarkMs
            val totalMs = now - wallStartMs
            lastMarkMs = now
            val line = buildString {
                append(name).append('=').append(stepMs).append("ms")
                append(" 累计=").append(totalMs).append("ms")
                if (!detail.isNullOrBlank()) append(' ').append(detail)
            }
            steps.add(line)
            Log.i(TAG, "[$MODULE] $session | $line")
        }

        fun finish(success: Boolean, detail: String? = null) {
            val totalMs = SystemClock.elapsedRealtime() - wallStartMs
            val sb = StringBuilder()
            sb.append("[$MODULE] ").append(session)
            sb.append(" | 结束 total=").append(totalMs).append("ms")
            sb.append(" success=").append(success)
            if (!detail.isNullOrBlank()) sb.append(" | ").append(detail)
            if (steps.isNotEmpty()) sb.append(" | 步骤: ").append(steps.joinToString(" → "))
            Log.i(TAG, sb.toString())
        }
    }
}
