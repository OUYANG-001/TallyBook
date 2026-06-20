// CategoryInitializer.kt
package com.example.tallybook.data.local

import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.utils.IconConstants

object CategoryInitializer {

    fun getDefaultIncomeCategories(): List<Category> {
        return listOf(
            Category(name = "工资", icon = IconConstants.GONGZI, type = CategoryTypes.INCOME, isVisible = CategoryVisibility.VISIBLE, sortOrder = 0),
            Category(name = "奖金", icon = IconConstants.JIANGJIN, type = CategoryTypes.INCOME, isVisible = CategoryVisibility.VISIBLE, sortOrder = 1),
            Category(name = "红包", icon = IconConstants.HONGBAO, type = CategoryTypes.INCOME, isVisible = CategoryVisibility.VISIBLE, sortOrder = 2),
            Category(name = "报销", icon = IconConstants.BAOXIAO, type = CategoryTypes.INCOME, isVisible = CategoryVisibility.VISIBLE, sortOrder = 3),
            Category(name = "礼金", icon = IconConstants.LIJIN, type = CategoryTypes.INCOME, isVisible = CategoryVisibility.VISIBLE, sortOrder = 4),
            Category(name = "理财收益", icon = IconConstants.LICAI, type = CategoryTypes.INCOME, isVisible = CategoryVisibility.VISIBLE, sortOrder = 5)
        )
    }

    fun getDefaultExpenseCategories(): List<Category> {
        return listOf(
            Category(name = "餐饮", icon = IconConstants.CANYIN, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 0),
            Category(name = "购物", icon = IconConstants.GOUWU, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 1),
            Category(name = "交通", icon = IconConstants.JIAOTONG, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 2),
            Category(name = "住房", icon = IconConstants.ZHUFANG, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 3),
            Category(name = "通讯", icon = IconConstants.TONGXUN, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 4),
            Category(name = "娱乐", icon = IconConstants.YULE, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 5),
            Category(name = "运动", icon = IconConstants.YUNDONG, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 6),
            Category(name = "游戏", icon = IconConstants.YOUXI, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 7),
            Category(name = "生活缴费", icon = IconConstants.SHENGHUOFEI, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 8),
            Category(name = "房租", icon = IconConstants.SHOUZU, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 9),
            Category(name = "零食", icon = IconConstants.LINGSHI, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 10),
            Category(name = "宠物", icon = IconConstants.CHONGWU, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 11),
            Category(name = "旅行", icon = IconConstants.LVHANG, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 12),
            Category(name = "医疗", icon = IconConstants.YILIAO, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 13),
            Category(name = "衣服", icon = IconConstants.CLOTHES, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 14),
            Category(name = "借贷", icon = IconConstants.JIECHU, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 15),
            Category(name = "日用百货", icon = IconConstants.RIYONGBAIHUO, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 16),
            Category(name = "其他", icon = IconConstants.QITADINGDAN, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 17),
            Category(name = "水果", icon = IconConstants.SHUIGUO, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 18),
            Category(name = "学习", icon = IconConstants.XUEXI, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 19),
            Category(name = "研究", icon = IconConstants.YANJIU, type = CategoryTypes.EXPENSE, isVisible = CategoryVisibility.VISIBLE, sortOrder = 20)
        )
    }

    fun getAllDefaultCategories(): List<Category> {
        return getDefaultIncomeCategories() + getDefaultExpenseCategories()
    }
}