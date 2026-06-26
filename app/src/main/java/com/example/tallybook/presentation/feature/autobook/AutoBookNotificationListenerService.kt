package com.example.tallybook.presentation.feature.autobook

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AutoBookNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pref = getSharedPreferences(AutoBookViewModel.PREF_NAME, MODE_PRIVATE)
        if (!pref.getBoolean(AutoBookViewModel.KEY_ENABLED, false)) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        val content = "$title $text".trim()
        val amount = parseAmount(content) ?: return
        if (amount <= 0.0) return

        serviceScope.launch {
            val db = AppDatabase.getInstance(applicationContext)
            val categoryRepository = CategoryRepository(db)
            val expenseRecordRepository = ExpenseRecordRepository(db)
            val categoryId = categoryRepository.getCategoriesSync(1)
                .firstOrNull { it.name == "其他" }?.id ?: return@launch
            val owner = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
            val record = ExpenseRecord(
                ownerUsername = owner,
                categoryId = categoryId,
                amountFen = (amount * 100).toLong(),
                timeMillis = System.currentTimeMillis(),
                note = "通知自动记账：${content.take(60)}"
            )
            expenseRecordRepository.insertExpenseRecord(record)
        }
    }

    private fun parseAmount(text: String): Double? {
        val regex = Regex("(\\d+(?:\\.\\d+)?)\\s*(元|块|rmb|RMB|￥)?")
        return regex.find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }
}
