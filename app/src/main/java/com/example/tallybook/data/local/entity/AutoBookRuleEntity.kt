package com.example.tallybook.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "auto_book_rules")
data class AutoBookRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val type: Int, // 0 收入，1 支出
    val periodType: Int, // 0 每天，1 每周，2 每月
    val categoryId: Int,
    val amountFen: Long,
    val note: String = "",
    val enabled: Int = 1,
    val createdAtMillis: Long = System.currentTimeMillis(),
    /** 触发小时 0-23 */
    val triggerHour: Int = 8,
    /** 触发分钟 0-59 */
    val triggerMinute: Int = 0,
    /** ISO 星期：1=周一 … 7=周日，用于每周规则 */
    val dayOfWeek: Int = 1,
    /** 每月日期 1-28，用于每月规则 */
    val dayOfMonth: Int = 1
)

object AutoBookPeriodTypes {
    const val DAILY = 0
    const val WEEKLY = 1
    const val MONTHLY = 2
}
