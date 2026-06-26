package com.example.tallybook.utils

import android.content.Context

/** 防止同一规则在同一周期内重复入账。 */
object TimingBookExecutionPrefs {
    private const val PREF_NAME = "timing_book_execution"

    fun wasExecuted(context: Context, ruleId: Long, periodKey: String): Boolean {
        val key = "executed_${ruleId}_$periodKey"
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(key, false)
    }

    fun markExecuted(context: Context, ruleId: Long, periodKey: String) {
        val key = "executed_${ruleId}_$periodKey"
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(key, true)
            .apply()
    }
}
