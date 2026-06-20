package com.example.tallybook.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey


@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,                 // 分类名称
    val icon: String,                 // 图标（字体图标 Unicode 或资源名称）
    val type: Int,                    // 类型：0=收入，1=支出（与 CategoryTypes 保持一致）
    @ColumnInfo(name = "isVisible")
    val isVisible: Int = 1,           // 是否显示：1显示，0隐藏（与 CategoryVisibility 保持一致）
    @ColumnInfo(name = "sortOrder")
    val sortOrder: Int = 0            // 排序顺序
)