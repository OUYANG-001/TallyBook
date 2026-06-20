package com.example.tallybook.presentation.feature.budget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.tallybook.R
import kotlin.math.min

/**
 * 圆环：展示「剩余预算 / 总预算」比例（剩余占比）。
 */
class BudgetRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(12f)
        color = ContextCompat.getColor(context, R.color.budget_ring_track)
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(12f)
        color = ContextCompat.getColor(context, R.color.budget_ring_progress)
    }

    private val rect = RectF()
    private var sweepDegrees: Float = 0f

    fun setRemainingFraction(remaining: Long, total: Long) {
        sweepDegrees = when {
            total <= 0L -> 0f
            remaining <= 0L -> 0f
            else -> (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f) * 360f
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val size = min(w, h)
        val pad = progressPaint.strokeWidth / 2f
        rect.set(pad, pad, size - pad, size - pad)
        canvas.drawArc(rect, -90f, 360f, false, trackPaint)
        canvas.drawArc(rect, -90f, sweepDegrees, false, progressPaint)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
