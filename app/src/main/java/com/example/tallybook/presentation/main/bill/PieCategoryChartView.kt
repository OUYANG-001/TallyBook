package com.example.tallybook.presentation.main.bill

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 简易饼图：仅绘制扇区，不引入第三方图表库。
 */
class PieCategoryChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    data class Slice(
        val label: String,
        val value: Float,
        val color: Int
    )

    data class SliceSelection(
        val label: String,
        val value: Float,
        val percent: Float
    )

    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val data: MutableList<Slice> = mutableListOf()
    private var selectedIndex: Int = -1
    private var centerX = 0f
    private var centerY = 0f
    private var outerRadius = 0f
    private var innerRadius = 0f
    private var totalValue = 0f
    private var onSliceSelected: ((SliceSelection?) -> Unit)? = null

    fun setOnSliceSelectedListener(listener: (SliceSelection?) -> Unit) {
        onSliceSelected = listener
    }

    fun setData(slices: List<Slice>) {
        data.clear()
        data.addAll(slices.filter { it.value > 0f })
        totalValue = data.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(0.0001f)
        selectedIndex = -1
        onSliceSelected?.invoke(null)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty()) return

        val size = min(width, height).toFloat()
        val padding = 12f * resources.displayMetrics.density
        val radius = size / 2f - padding
        val cx = width / 2f
        val cy = height / 2f
        centerX = cx
        centerY = cy
        outerRadius = radius
        innerRadius = radius * 0.45f

        val oval = RectF(
            cx - radius,
            cy - radius,
            cx + radius,
            cy + radius
        )

        var startAngle = -90f
        data.forEachIndexed { index, slice ->
            val sweep = 360f * (slice.value / totalValue)
            slicePaint.color = slice.color
            canvas.drawArc(oval, startAngle, sweep, true, slicePaint)
            if (index == selectedIndex) {
                slicePaint.color = 0x55FFFFFF
                canvas.drawArc(oval, startAngle, sweep, true, slicePaint)
            }
            startAngle += sweep
        }

        // 中间挖空形成环形，视觉更清爽
        slicePaint.color = 0xFFF7FBFA.toInt()
        canvas.drawCircle(cx, cy, innerRadius, slicePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (data.isEmpty()) return super.onTouchEvent(event)
        if (event.actionMasked != MotionEvent.ACTION_UP) return true

        val dx = event.x - centerX
        val dy = event.y - centerY
        val distance = sqrt(dx.pow(2) + dy.pow(2))
        if (distance < innerRadius || distance > outerRadius) {
            selectedIndex = -1
            onSliceSelected?.invoke(null)
            invalidate()
            return true
        }

        var angle = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
        angle += 90f
        if (angle < 0f) angle += 360f

        var cursor = 0f
        var hit = -1
        data.forEachIndexed { index, slice ->
            val sweep = 360f * (slice.value / totalValue)
            if (angle >= cursor && angle < cursor + sweep) {
                hit = index
                return@forEachIndexed
            }
            cursor += sweep
        }

        selectedIndex = hit
        if (hit in data.indices) {
            val s = data[hit]
            onSliceSelected?.invoke(
                SliceSelection(
                    label = s.label,
                    value = s.value,
                    percent = s.value / totalValue * 100f
                )
            )
        } else {
            onSliceSelected?.invoke(null)
        }
        invalidate()
        return true
    }
}
