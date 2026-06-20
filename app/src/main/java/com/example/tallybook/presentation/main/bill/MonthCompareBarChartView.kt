package com.example.tallybook.presentation.main.bill

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

/**
 * 月度收支对比柱状图（每个月两根柱：收入/支出）。
 */
class MonthCompareBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    data class Item(
        val label: String,
        val incomeYuan: Float,
        val expenseYuan: Float
    )

    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D7E9E4")
        strokeWidth = dp(1f)
        style = Paint.Style.STROKE
    }
    private val incomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#46DCCA")
        style = Paint.Style.FILL
    }
    private val expensePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#397C6D")
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5E7470")
        textSize = dp(10f)
    }

    private var items: List<Item> = emptyList()

    fun setData(newItems: List<Item>) {
        items = newItems
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return

        val left = paddingLeft + dp(10f)
        val top = paddingTop + dp(8f)
        val right = width - paddingRight - dp(8f)
        val bottom = height - paddingBottom - dp(22f)
        if (right <= left || bottom <= top) return

        canvas.drawLine(left, bottom, right, bottom, axisPaint)
        canvas.drawLine(left, top, left, bottom, axisPaint)

        val maxValue = max(
            1f,
            items.maxOfOrNull { max(it.incomeYuan, it.expenseYuan) } ?: 1f
        )
        val groupCount = items.size
        val groupWidth = (right - left) / groupCount
        val barWidth = groupWidth * 0.28f
        val gap = groupWidth * 0.10f

        items.forEachIndexed { index, item ->
            val groupStart = left + groupWidth * index
            val center = groupStart + groupWidth / 2f

            val incomeH = (item.incomeYuan / maxValue) * (bottom - top)
            val incomeLeft = center - gap / 2f - barWidth
            val incomeTop = bottom - incomeH
            canvas.drawRoundRect(
                incomeLeft,
                incomeTop,
                incomeLeft + barWidth,
                bottom,
                dp(3f),
                dp(3f),
                incomePaint
            )

            val expenseH = (item.expenseYuan / maxValue) * (bottom - top)
            val expenseLeft = center + gap / 2f
            val expenseTop = bottom - expenseH
            canvas.drawRoundRect(
                expenseLeft,
                expenseTop,
                expenseLeft + barWidth,
                bottom,
                dp(3f),
                dp(3f),
                expensePaint
            )

            val label = item.label
            val textW = labelPaint.measureText(label)
            canvas.drawText(label, center - textW / 2f, height - dp(6f), labelPaint)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
