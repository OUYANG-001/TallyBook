package com.example.tallybook.utils

import com.example.tallybook.data.local.BudgetPeriodTypes
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object BudgetPeriodUtils {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    /**
     * 当前自然月 [start, end) 毫秒时间戳
     */
    fun currentMonthRangeMillis(now: Instant = Instant.now()): Pair<Long, Long> {
        val date = LocalDate.ofInstant(now, zone)
        val start = date.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusMonths(1).withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    /**
     * 当前 ISO 周（周一至周日）[start, end) 毫秒时间戳
     */
    fun currentWeekRangeMillis(now: Instant = Instant.now()): Pair<Long, Long> {
        val date = LocalDate.ofInstant(now, zone)
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val start = monday.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = monday.plusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun rangeMillisFor(periodType: Int, now: Instant = Instant.now()): Pair<Long, Long> =
        when (periodType) {
            BudgetPeriodTypes.WEEK -> currentWeekRangeMillis(now)
            else -> currentMonthRangeMillis(now)
        }

    /** 当天 [start, end) 毫秒时间戳 */
    fun todayRangeMillis(now: Instant = Instant.now()): Pair<Long, Long> {
        val date = LocalDate.ofInstant(now, zone)
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }
}
