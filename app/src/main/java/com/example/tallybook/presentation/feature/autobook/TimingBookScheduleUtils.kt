package com.example.tallybook.presentation.feature.autobook

import com.example.tallybook.data.local.entity.AutoBookPeriodTypes
import com.example.tallybook.data.local.entity.AutoBookRuleEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object TimingBookScheduleFormatter {

    private val weekDayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun formatTime(hour: Int, minute: Int): String =
        String.format(Locale.getDefault(), "%02d:%02d", hour, minute)

    fun formatScheduleText(rule: AutoBookRuleEntity): String {
        val time = formatTime(rule.triggerHour, rule.triggerMinute)
        return when (rule.periodType) {
            AutoBookPeriodTypes.DAILY -> "每天 $time"
            AutoBookPeriodTypes.WEEKLY -> {
                val label = weekDayNames.getOrNull(rule.dayOfWeek - 1) ?: "周${rule.dayOfWeek}"
                "$label $time"
            }
            AutoBookPeriodTypes.MONTHLY -> "每月${rule.dayOfMonth}日 $time"
            else -> time
        }
    }
}

object TimingBookNextTrigger {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun computeNextMillis(rule: AutoBookRuleEntity, now: Instant = Instant.now()): Long {
        val current = LocalDateTime.ofInstant(now, zone)
        val targetTime = current.toLocalDate().atTime(rule.triggerHour, rule.triggerMinute)
        return when (rule.periodType) {
            AutoBookPeriodTypes.DAILY -> {
                val candidate = if (current.isBefore(targetTime)) {
                    targetTime
                } else {
                    targetTime.plusDays(1)
                }
                candidate.atZone(zone).toInstant().toEpochMilli()
            }
            AutoBookPeriodTypes.WEEKLY -> {
                val dow = DayOfWeek.of(rule.dayOfWeek.coerceIn(1, 7))
                var date = current.toLocalDate().with(TemporalAdjusters.nextOrSame(dow))
                var candidate = date.atTime(rule.triggerHour, rule.triggerMinute)
                if (!candidate.isAfter(current)) {
                    date = date.plusWeeks(1)
                    candidate = date.atTime(rule.triggerHour, rule.triggerMinute)
                }
                candidate.atZone(zone).toInstant().toEpochMilli()
            }
            AutoBookPeriodTypes.MONTHLY -> {
                val day = rule.dayOfMonth.coerceIn(1, 28)
                var date = current.toLocalDate()
                var candidate = date.withDayOfMonth(day).atTime(rule.triggerHour, rule.triggerMinute)
                if (!candidate.isAfter(current)) {
                    date = date.plusMonths(1)
                    candidate = date.withDayOfMonth(day).atTime(rule.triggerHour, rule.triggerMinute)
                }
                candidate.atZone(zone).toInstant().toEpochMilli()
            }
            else -> targetTime.plusDays(1).atZone(zone).toInstant().toEpochMilli()
        }
    }

    fun periodKey(rule: AutoBookRuleEntity, firedAtMillis: Long): String {
        val date = LocalDate.ofInstant(Instant.ofEpochMilli(firedAtMillis), zone)
        return when (rule.periodType) {
            AutoBookPeriodTypes.DAILY -> "d:${date}"
            AutoBookPeriodTypes.WEEKLY -> {
                val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                "w:$monday"
            }
            AutoBookPeriodTypes.MONTHLY -> "m:${date.year}-${date.monthValue}"
            else -> "x:$firedAtMillis"
        }
    }
}
