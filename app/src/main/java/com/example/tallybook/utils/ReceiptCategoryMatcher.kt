package com.example.tallybook.utils

import com.example.tallybook.data.local.entity.Category

/**
 * 小票 OCR / AI 结果 → 本地分类匹配。
 * AI 不确定时常返回「其他」，此处用商户/关键词从 OCR 文本二次推断。
 */
object ReceiptCategoryMatcher {

    private val OTHER_NAMES = setOf("其他", "其它", "杂项", "其他支出")

    /** 关键词 → 分类名（须与 [CategoryInitializer] 默认支出分类一致） */
    private val EXPENSE_KEYWORD_TO_CATEGORY: List<Pair<String, List<String>>> = listOf(
        "餐饮" to listOf(
            "餐饮", "饭店", "餐厅", "快餐", "外卖", "美团", "饿了么", "肯德基", "麦当劳",
            "星巴克", "咖啡", "奶茶", "火锅", "烧烤", "食堂", "小吃"
        ),
        "购物" to listOf("购物", "超市", "商场", "淘宝", "天猫", "京东", "拼多多", "便利店", "沃尔玛", "永辉"),
        "交通" to listOf("交通", "地铁", "公交", "出租车", "滴滴", "打车", "高铁", "火车", "机票", "加油", "停车"),
        "住房" to listOf("住房", "物业", "水电", "燃气"),
        "通讯" to listOf("通讯", "话费", "流量", "移动", "联通", "电信"),
        "娱乐" to listOf("娱乐", "电影", "KTV", "演出"),
        "医疗" to listOf("医疗", "医院", "药店", "药房", "挂号"),
        "生活缴费" to listOf("缴费", "生活缴费", "电费", "水费"),
        "零食" to listOf("零食"),
        "水果" to listOf("水果", "果切"),
        "旅行" to listOf("旅行", "酒店", "民宿", "机票", "景区"),
        "日用百货" to listOf("百货", "日用"),
        "衣服" to listOf("衣服", "服装", "鞋"),
        "学习" to listOf("学习", "培训", "课程"),
        "游戏" to listOf("游戏", "Steam"),
        "宠物" to listOf("宠物"),
    )

    fun resolve(
        aiCategoryHint: String,
        aiCategoryLocalId: Int?,
        aiNote: String,
        ocrText: String,
        categories: List<Category>
    ): Category? {
        if (categories.isEmpty()) return null

        val aiById = aiCategoryLocalId?.let { id -> categories.firstOrNull { it.id == id } }
        val hint = aiCategoryHint.trim()
        val aiByHint = if (hint.isNotBlank()) {
            categories.firstOrNull { c ->
                c.name.equals(hint, ignoreCase = true) ||
                    c.name.contains(hint, ignoreCase = true) ||
                    hint.contains(c.name, ignoreCase = true)
            }
        } else null

        val aiByNote = if (aiNote.isNotBlank()) {
            categories.firstOrNull { aiNote.contains(it.name, ignoreCase = true) }
        } else null

        var chosen = aiById ?: aiByHint ?: aiByNote

        val aiLooksLikeOther = chosen?.name in OTHER_NAMES ||
            hint in OTHER_NAMES ||
            (aiCategoryLocalId != null && chosen?.name in OTHER_NAMES)

        if (aiLooksLikeOther || chosen == null) {
            matchFromReceiptText(ocrText, aiNote, categories)?.let { fromText ->
                chosen = fromText
            }
        }

        return chosen
    }

    fun matchFromReceiptText(ocrText: String, note: String, categories: List<Category>): Category? {
        val text = "$ocrText $note".trim()
        if (text.isBlank()) return null

        categories.firstOrNull { text.contains(it.name, ignoreCase = true) }?.let { return it }

        for ((categoryName, keywords) in EXPENSE_KEYWORD_TO_CATEGORY) {
            if (keywords.any { kw -> text.contains(kw, ignoreCase = true) }) {
                categories.firstOrNull { it.name == categoryName }?.let { return it }
            }
        }
        return null
    }
}
