package com.example.tallybook.presentation.feature.autobook

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.repository.AutoBookRuleRepository
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.TimingBookExecutionPrefs
import kotlinx.coroutines.Dispatchers
import com.example.tallybook.utils.NotificationPermission
import java.util.Locale

object TimingBookExecutor {

    private const val CHANNEL_ID = "timing_book_result"

    suspend fun execute(context: Context, ruleId: Long) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstance(appContext)
        val ruleRepository = AutoBookRuleRepository(db)
        val rule = ruleRepository.getRuleById(ruleId) ?: return@withContext
        if (rule.enabled != 1) return@withContext

        val owner = AuthPrefs.getSavedUsername(appContext).orEmpty()
        if (owner.isBlank()) {
            TimingBookAlarmScheduler.schedule(appContext, rule)
            return@withContext
        }

        val firedAt = System.currentTimeMillis()
        val periodKey = TimingBookNextTrigger.periodKey(rule, firedAt)
        if (TimingBookExecutionPrefs.wasExecuted(appContext, rule.id, periodKey)) {
            TimingBookAlarmScheduler.schedule(appContext, rule)
            return@withContext
        }

        val categoryRepository = CategoryRepository(db)
        val allCategories = categoryRepository.getCategoriesSync(0) + categoryRepository.getCategoriesSync(1)
        if (allCategories.none { it.id == rule.categoryId }) {
            TimingBookAlarmScheduler.schedule(appContext, rule)
            return@withContext
        }

        val notePrefix = "定时记账"
        val note = if (rule.note.isBlank()) {
            "$notePrefix：${TimingBookScheduleFormatter.formatScheduleText(rule)}"
        } else {
            "$notePrefix：${rule.note}"
        }

        ExpenseRecordRepository(db).insertExpenseRecord(
            ExpenseRecord(
                ownerUsername = owner,
                categoryId = rule.categoryId,
                amountFen = rule.amountFen,
                timeMillis = firedAt,
                note = note
            )
        )
        TimingBookExecutionPrefs.markExecuted(appContext, rule.id, periodKey)
        notifyBooked(appContext, rule)
        TimingBookAlarmScheduler.schedule(appContext, rule)
    }

    private fun notifyBooked(context: Context, rule: com.example.tallybook.data.local.entity.AutoBookRuleEntity) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.timing_book_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.timing_book_channel_desc)
                }
            )
        }
        val amountYuan = String.format(Locale.getDefault(), "%.2f", rule.amountFen / 100.0)
        val typeLabel = if (rule.type == 0) "收入" else "支出"
        val text = "$typeLabel ¥$amountYuan · ${TimingBookScheduleFormatter.formatScheduleText(rule)}"
        val notification = androidx.core.app.NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_add)
            .setContentTitle(context.getString(R.string.timing_book_notification_title))
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        NotificationPermission.notifyManager(context, (9000 + (rule.id and 0xFFF).toInt()), notification)
    }
}
