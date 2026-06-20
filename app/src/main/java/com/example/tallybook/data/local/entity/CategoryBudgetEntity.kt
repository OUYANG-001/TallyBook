package com.example.tallybook.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "category_budget",
    primaryKeys = ["ownerUsername", "categoryId", "periodType"],
    /** 与 MIGRATION_6_7 中创建的索引名一致，否则 Room 校验会认为迁移未正确处理该表 */
    indices = [
        Index(
            name = "index_category_budget_owner_period",
            value = ["ownerUsername", "periodType"]
        )
    ]
)
data class CategoryBudgetEntity(
    /** 预算所属账号（与 expense_records.ownerUsername 一致，用于多账号隔离） */
    @ColumnInfo(defaultValue = "''")
    val ownerUsername: String = "",
    val categoryId: Int,
    val periodType: Int,
    val amountFen: Long
)
