package com.example.tallybook.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "expense_records",
    indices = [
        Index(
            name = "index_expense_records_owner_time",
            value = ["ownerUsername", "timeMillis"]
        ),
        Index(
            name = "index_expense_records_cloudId",
            value = ["cloudId"]
        )
    ]
)
data class ExpenseRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    /** 该条记录所属账号（本地用户名）。用于多账号隔离 */
    @ColumnInfo(defaultValue = "''")
    val ownerUsername: String = "",
    /** 云端记录 id（Supabase cloud_records.id）。用于双端同步去重/更新 */
    val cloudId: String? = null,
    /** 云端 updated_at（毫秒）。用于增量拉取与合并 */
    @ColumnInfo(defaultValue = "0")
    val cloudUpdatedAtMillis: Long = 0L,
    val categoryId: Int,
    val amountFen: Long,
    val timeMillis: Long,
    @ColumnInfo(name = "note", defaultValue = "''")
    val note: String = ""
)
