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
    val createdAtMillis: Long = System.currentTimeMillis()
)

object AutoBookPeriodTypes {
    const val DAILY = 0
    const val WEEKLY = 1
    const val MONTHLY = 2
}
