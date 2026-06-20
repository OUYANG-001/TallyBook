package com.example.tallybook.utils

/**
 * 同类支出稳健异常检测：中位数 + MAD（Median Absolute Deviation）的修正 Z 分数。
 * 比「均值×倍数」更抗极端值干扰；样本较少时不触发。
 */
object RobustMedianMadAnomaly {

    private const val MODIFIED_Z_THRESHOLD = 3.5
    private const val MIN_AMOUNT_FEN = 5_000L
    private const val MIN_SAMPLES = 4
    private const val MAX_HISTORICAL = 40
    private const val MAD_EPS = 1.0
    private const val CONSISTENCY = 0.6745

    data class Result(
        val triggered: Boolean,
        val medianYuan: Double,
        val modifiedZ: Double,
    )

    /**
     * @param latestAmountFen 当前待检测的一笔支出（分）
     * @param historicalSameCategoryFen 同一支出分类下、时间更早的若干笔金额（分），不含当前笔
     */
    fun evaluate(latestAmountFen: Long, historicalSameCategoryFen: List<Long>): Result {
        if (historicalSameCategoryFen.size < MIN_SAMPLES) {
            return Result(false, 0.0, 0.0)
        }
        val amounts = historicalSameCategoryFen.take(MAX_HISTORICAL)
        val median = medianLong(amounts)
        val deviations = amounts.map { kotlin.math.abs(it - median) }
        val mad = medianDouble(deviations)
        val z = if (mad < MAD_EPS) {
            if (latestAmountFen > median * 1.5 && latestAmountFen >= MIN_AMOUNT_FEN) {
                MODIFIED_Z_THRESHOLD
            } else {
                0.0
            }
        } else {
            CONSISTENCY * (latestAmountFen - median) / mad
        }
        val triggered = z >= MODIFIED_Z_THRESHOLD &&
            latestAmountFen >= MIN_AMOUNT_FEN &&
            latestAmountFen > median
        return Result(triggered, median / 100.0, z)
    }

    private fun medianLong(values: List<Long>): Double {
        if (values.isEmpty()) return 0.0
        val s = values.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2].toDouble()
        else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }

    private fun medianDouble(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val s = values.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2]
        else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }
}
