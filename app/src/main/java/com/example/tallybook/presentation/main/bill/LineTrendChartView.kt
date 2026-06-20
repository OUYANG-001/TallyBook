package com.example.tallybook.presentation.main.bill

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

class LineTrendChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D7E9E4")
        strokeWidth = dp(1f)
        style = Paint.Style.STROKE
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#46DCCA")
        strokeWidth = dp(2.4f)
        style = Paint.Style.STROKE
    }

    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#397C6D")
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5E7470")
        textSize = dp(10f)
    }

    private var labels: List<String> = emptyList()
    private var values: List<Float> = emptyList()
    private var pointPositions: List<Pair<Float, Float>> = emptyList()
    private var selectedIndex: Int = -1

    private val selectedPointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#46DCCA")
        style = Paint.Style.FILL
    }
    private val tooltipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#142025")
        style = Paint.Style.FILL
    }
    private val tooltipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(10f)
    }

    fun setData(newLabels: List<String>, newValues: List<Float>) {
        labels = newLabels
        values = newValues
        selectedIndex = -1
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (labels.isEmpty() || values.isEmpty() || labels.size != values.size) return

        val left = paddingLeft + dp(12f)
        val top = paddingTop + dp(10f)
        val right = width - paddingRight - dp(8f)
        val bottom = height - paddingBottom - dp(20f)
        if (right <= left || bottom <= top) return

        canvas.drawLine(left, bottom, right, bottom, axisPaint)
        canvas.drawLine(left, top, left, bottom, axisPaint)

        val maxVal = max(1f, values.maxOrNull() ?: 1f)
        val count = values.size
        val stepX = if (count <= 1) 0f else (right - left) / (count - 1)
        val mutablePoints = mutableListOf<Pair<Float, Float>>()

        val linePath = Path()
        values.forEachIndexed { index, value ->
            val x = left + stepX * index
            val ratio = value / maxVal
            val y = bottom - (bottom - top) * ratio
            mutablePoints.add(x to y)
            if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        pointPositions = mutablePoints
        canvas.drawPath(linePath, linePaint)

        values.forEachIndexed { index, value ->
            val x = left + stepX * index
            val ratio = value / maxVal
            val y = bottom - (bottom - top) * ratio
            canvas.drawCircle(x, y, dp(2.8f), pointPaint)
        }

        if (selectedIndex in pointPositions.indices) {
            val (sx, sy) = pointPositions[selectedIndex]
            canvas.drawCircle(sx, sy, dp(4f), selectedPointPaint)

            val valueText = "¥${String.format("%.2f", values[selectedIndex])}"
            val textWidth = tooltipTextPaint.measureText(valueText)
            val paddingH = dp(7f)
            val paddingV = dp(5f)
            val bubbleWidth = textWidth + paddingH * 2
            val bubbleHeight = tooltipTextPaint.textSize + paddingV * 2
            val bubbleLeft = (sx - bubbleWidth / 2f).coerceIn(left, right - bubbleWidth)
            val bubbleTop = (sy - bubbleHeight - dp(8f)).coerceAtLeast(top)
            val bubbleRect = RectF(
                bubbleLeft,
                bubbleTop,
                bubbleLeft + bubbleWidth,
                bubbleTop + bubbleHeight
            )
            canvas.drawRoundRect(bubbleRect, dp(6f), dp(6f), tooltipBgPaint)
            canvas.drawText(
                valueText,
                bubbleLeft + paddingH,
                bubbleTop + paddingV + tooltipTextPaint.textSize * 0.9f,
                tooltipTextPaint
            )
        }

        val maxLabels = 6
        val sampleStep = max(1, labels.size / maxLabels)
        labels.forEachIndexed { index, label ->
            if (index % sampleStep != 0 && index != labels.lastIndex) return@forEachIndexed
            val x = left + stepX * index
            canvas.drawText(label, x - dp(8f), height - dp(4f), labelPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (pointPositions.isEmpty()) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 先消费DOWN，确保后续UP事件可以稳定收到（尤其在模拟器里）
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val tapX = event.x
                val tapY = event.y
                val touchRadius = dp(26f)
                var hitIndex = -1
                var minDistance = Float.MAX_VALUE

                pointPositions.forEachIndexed { index, (px, py) ->
                    val distance = sqrt((tapX - px).pow(2) + (tapY - py).pow(2))
                    if (distance < minDistance) {
                        minDistance = distance
                        hitIndex = index
                    }
                }

                if (hitIndex >= 0 && minDistance <= touchRadius) {
                    selectedIndex = hitIndex
                    invalidate()
                } else {
                    selectedIndex = -1
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            else -> return super.onTouchEvent(event)
        }
    }

    init {
        isClickable = true
        isFocusable = true
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}