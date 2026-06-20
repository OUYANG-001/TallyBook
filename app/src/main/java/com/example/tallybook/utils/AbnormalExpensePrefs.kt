package com.example.tallybook.utils

import android.content.Context

object AbnormalExpensePrefs {
    private const val PREF = "abnormal_expense_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ROBUST_MEDIAN_MAD = "robust_median_mad_enabled"
    private const val KEY_LAST_ALERTED_ID = "last_alerted_id"
    private const val KEY_BUDGET_THRESHOLD_PERCENT = "budget_threshold_percent"

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        if (!enabled) {
            setRobustMedianMadEnabled(context, false)
        }
    }

    /** 第二层：同类支出「中位数 + MAD」稳健异常检测（可选，依赖总开关开启后才有意义） */
    fun isRobustMedianMadEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getBoolean(KEY_ROBUST_MEDIAN_MAD, false)
    }

    fun setRobustMedianMadEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ROBUST_MEDIAN_MAD, enabled)
            .apply()
    }

    fun getLastAlertedId(context: Context): Long {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_ALERTED_ID, -1L)
    }

    fun setLastAlertedId(context: Context, id: Long) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_ALERTED_ID, id)
            .apply()
    }

    fun getBudgetThresholdPercent(context: Context): Int {
        val value = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getInt(KEY_BUDGET_THRESHOLD_PERCENT, 10)
        return value.coerceIn(1, 100)
    }

    fun setBudgetThresholdPercent(context: Context, percent: Int) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_BUDGET_THRESHOLD_PERCENT, percent.coerceIn(1, 100))
            .apply()
    }
}
