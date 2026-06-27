package com.example.tallybook.presentation.feature.autobook

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.AutoBookRuleEntity
import com.example.tallybook.data.repository.AutoBookRuleRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TimingBookAlarmScheduler {

    private const val REQUEST_CODE_BASE = 20_000

    fun schedule(context: Context, rule: AutoBookRuleEntity) {
        if (rule.id <= 0L || rule.enabled != 1) {
            cancel(context, rule.id)
            return
        }
        val triggerAt = TimingBookNextTrigger.computeNextMillis(rule)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = pendingIntent(context, rule.id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context, ruleId: Long) {
        if (ruleId <= 0L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(context, ruleId))
    }

    suspend fun rescheduleAll(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val rules = AutoBookRuleRepository(AppDatabase.getInstance(appContext)).getAllRulesSync()
        rules.forEach { rule ->
            if (rule.enabled == 1) {
                schedule(appContext, rule)
            } else {
                cancel(appContext, rule.id)
            }
        }
    }

    private fun pendingIntent(context: Context, ruleId: Long): PendingIntent {
        val intent = Intent(context, TimingBookAlarmReceiver::class.java).apply {
            action = TimingBookAlarmReceiver.ACTION_FIRE
            putExtra(TimingBookAlarmReceiver.EXTRA_RULE_ID, ruleId)
        }
        val requestCode = REQUEST_CODE_BASE + (ruleId and 0x7FFF).toInt()
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
