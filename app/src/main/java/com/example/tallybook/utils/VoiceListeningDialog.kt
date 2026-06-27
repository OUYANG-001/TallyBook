package com.example.tallybook.utils

import android.Manifest
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.tallybook.R
import kotlin.math.sin

/**
 * 语音聆听弹窗（Element Plus 样式）。
 *
 * 流程：先展示本 UI，再通过 [SpeechRecognizer] 在应用内识别；
 * 引擎在首次会话前即失败时自动降级 [RecognizerIntent]，也可手动点「使用系统语音识别」。
 */
object VoiceListeningDialog {

    private const val BAR_COUNT = 5

    fun show(
        context: Context,
        onResult: (String) -> Unit,
        onNeedSystemFallback: () -> Unit
    ) {
        val dialog = Dialog(context, R.style.Theme_TallyBook_ElementDialog)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_voice_listening, null)

        val tvTitle = root.findViewById<TextView>(R.id.tvListeningTitle)
        val tvHint = root.findViewById<TextView>(R.id.tvListeningHint)
        val tvPartial = root.findViewById<TextView>(R.id.tvPartialText)
        val btnDone = root.findViewById<TextView>(R.id.btnDone)
        val btnCancel = root.findViewById<TextView>(R.id.btnCancel)
        val btnUseSystem = root.findViewById<TextView>(R.id.btnUseSystem)
        val btnClose = root.findViewById<ImageButton>(R.id.btnClose)
        val barsContainer = root.findViewById<LinearLayout>(R.id.containerWaveBars)

        val density = context.resources.displayMetrics.density
        val barWidth = (4 * density).toInt()
        val barGap = (6 * density).toInt()
        val minBarHeight = (10 * density).toInt()
        val maxBarHeight = (36 * density).toInt()

        val bars = (0 until BAR_COUNT).map { index ->
            View(context).apply {
                setBackgroundResource(R.drawable.bg_el_voice_bar)
                layoutParams = LinearLayout.LayoutParams(barWidth, minBarHeight).apply {
                    if (index > 0) marginStart = barGap
                    gravity = Gravity.BOTTOM
                }
            }.also { barsContainer.addView(it) }
        }

        var finishedByUser = false
        var delivered = false
        var sessionActive = false
        var fallbackTriggered = false
        var controller: ListeningController? = null

        fun triggerSystemFallback() {
            if (fallbackTriggered || delivered) return
            fallbackTriggered = true
            delivered = true
            controller?.destroy()
            controller = null
            dialog.dismiss()
            onNeedSystemFallback()
        }

        fun deliver(text: String) {
            if (delivered) return
            delivered = true
            controller?.destroy()
            controller = null
            dialog.dismiss()
            if (text.isNotBlank()) onResult(text.trim())
        }

        fun showListeningUi() {
            tvTitle.text = "正在倾听"
            tvHint.text = "请说出金额、分类与备注"
            btnDone.text = "说完了"
            btnDone.isEnabled = true
            btnDone.alpha = 1f
            btnUseSystem.visibility = View.GONE
            idleWave(bars, minBarHeight, maxBarHeight)
        }

        fun showErrorUi(message: String) {
            if (finishedByUser) {
                tvTitle.text = "正在识别"
                tvHint.text = message
                btnDone.text = "说完了"
                btnUseSystem.visibility = View.GONE
            } else {
                tvTitle.text = "未听清"
                tvHint.text = message
                tvPartial.visibility = View.INVISIBLE
                btnDone.text = "重试"
                btnUseSystem.visibility = View.VISIBLE
                idleWave(bars, minBarHeight, maxBarHeight)
            }
            btnDone.isEnabled = true
            btnDone.alpha = 1f
        }

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val marginPx = (32 * context.resources.displayMetrics.density).toInt()
            val maxWidthPx = (360 * context.resources.displayMetrics.density).toInt()
            val screenWidth = context.resources.displayMetrics.widthPixels
            val contentWidth = (screenWidth - marginPx * 2).coerceAtMost(maxWidthPx)
            setLayout(contentWidth, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }
        dialog.setCancelable(true)
        dialog.show()
        showListeningUi()

        controller = try {
            ListeningController(
                context = context.applicationContext,
                partialCallback = { text ->
                    if (text.isNotBlank()) {
                        tvPartial.visibility = View.VISIBLE
                        tvPartial.text = text
                    }
                },
                rmsChangedCallback = { rms ->
                    val normalized = ((rms + 2f) / 12f).coerceIn(0.12f, 1f)
                    bars.forEachIndexed { index, bar ->
                        val wave = 0.65f + 0.35f * sin(index * 1.3f + rms * 0.25f).toFloat()
                        val height = (minBarHeight + (maxBarHeight - minBarHeight) * normalized * wave).toInt()
                        bar.layoutParams = (bar.layoutParams as LinearLayout.LayoutParams).apply {
                            this.height = height
                        }
                    }
                },
                sessionStartedCallback = { sessionActive = true },
                listeningCallback = { showListeningUi() },
                processingCallback = {
                    tvTitle.text = "正在识别"
                    tvHint.text = "请稍候…"
                    btnDone.text = "说完了"
                    btnDone.isEnabled = false
                    btnDone.alpha = 0.6f
                    btnUseSystem.visibility = View.GONE
                },
                finalCallback = { text -> deliver(text) },
                errorCallback = { errorCode, message ->
                    if (!sessionActive && shouldFallbackToSystem(errorCode)) {
                        triggerSystemFallback()
                    } else {
                        showErrorUi(message)
                    }
                }
            )
        } catch (_: Exception) {
            triggerSystemFallback()
            return
        }

        btnDone.setOnClickListener {
            val ctrl = controller ?: return@setOnClickListener
            if (btnDone.text.toString() == "重试") {
                finishedByUser = false
                sessionActive = false
                showListeningUi()
                ctrl.startListening()
            } else {
                finishedByUser = true
                ctrl.stopListening()
            }
        }

        btnUseSystem.setOnClickListener { triggerSystemFallback() }

        val cancelAction = {
            delivered = true
            controller?.destroy()
            controller = null
            dialog.dismiss()
        }
        btnCancel.setOnClickListener { cancelAction() }
        btnClose.setOnClickListener { cancelAction() }

        dialog.setOnDismissListener {
            if (!fallbackTriggered && !delivered) {
                controller?.destroy()
            }
            controller = null
        }

        root.post {
            if (controller == null || delivered || fallbackTriggered) return@post
            try {
                controller?.startListening()
            } catch (_: Exception) {
                triggerSystemFallback()
            }
        }
    }

    /** 首次会话尚未 [onReadyForSpeech] 时的致命错误，才自动跳转系统语音。 */
    private fun shouldFallbackToSystem(errorCode: Int): Boolean = when (errorCode) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
        SpeechRecognizer.ERROR_AUDIO,
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> true
        else -> false
    }

    private fun idleWave(bars: List<View>, minHeight: Int, maxHeight: Int) {
        bars.forEachIndexed { index, bar ->
            val ratio = 0.35f + 0.15f * sin(index * 0.9f).toFloat()
            val height = (minHeight + (maxHeight - minHeight) * ratio).toInt()
            bar.layoutParams = (bar.layoutParams as LinearLayout.LayoutParams).apply {
                this.height = height
            }
        }
    }

    /**
     * 应用内识别控制器。
     * 回调参数使用 *Callback 命名，避免与 [RecognitionListener] 同名方法产生递归调用。
     */
    private class ListeningController(
        context: Context,
        private val partialCallback: (String) -> Unit,
        private val rmsChangedCallback: (Float) -> Unit,
        private val sessionStartedCallback: () -> Unit,
        private val listeningCallback: () -> Unit,
        private val processingCallback: () -> Unit,
        private val finalCallback: (String) -> Unit,
        private val errorCallback: (Int, String) -> Unit
    ) : RecognitionListener {

        private val recognizer: SpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
        private var destroyed = false

        init {
            recognizer.setRecognitionListener(this)
        }

        fun startListening() {
            if (destroyed) return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                errorCallback(
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                    "缺少麦克风权限"
                )
                return
            }
            recognizer.cancel()
            listeningCallback()
            recognizer.startListening(buildIntent())
        }

        fun stopListening() {
            if (destroyed) return
            processingCallback()
            recognizer.stopListening()
        }

        fun destroy() {
            if (destroyed) return
            destroyed = true
            recognizer.stopListening()
            recognizer.cancel()
            recognizer.destroy()
        }

        private fun buildIntent(): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }

        override fun onReadyForSpeech(params: Bundle?) {
            sessionStartedCallback()
        }

        override fun onBeginningOfSpeech() {
            sessionStartedCallback()
            listeningCallback()
        }

        override fun onRmsChanged(rmsdB: Float) = rmsChangedCallback(rmsdB)

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = processingCallback()

        override fun onError(error: Int) {
            // stopListening / cancel 会触发 ERROR_CLIENT，不属于用户可见错误
            if (error == SpeechRecognizer.ERROR_CLIENT) return
            errorCallback(error, errorMessage(error))
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            finalCallback(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isNotBlank()) partialCallback(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        private fun errorMessage(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "录音失败，请检查麦克风"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "缺少麦克风权限"
            SpeechRecognizer.ERROR_NETWORK -> "网络异常，请检查后重试"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "网络超时，请重试"
            SpeechRecognizer.ERROR_NO_MATCH -> "未识别到语音，请重试"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "识别服务忙碌，将尝试系统语音识别"
            SpeechRecognizer.ERROR_SERVER -> "识别服务不可用，将尝试系统语音识别"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "未检测到语音，请重试"
            else -> "识别失败，请重试"
        }
    }
}
