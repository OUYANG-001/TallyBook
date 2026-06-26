package com.example.tallybook.utils

import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.tallybook.service.TodayDashboardForegroundService

object TodayDashboardController {

    fun setEnabled(context: Context, enabled: Boolean) {
        TodayDashboardPrefs.setEnabled(context, enabled)
        if (enabled) {
            start(context)
        } else {
            stop(context)
        }
    }

    fun start(context: Context) {
        val appContext = context.applicationContext
        val intent = Intent(appContext, TodayDashboardForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(intent)
        } else {
            appContext.startService(intent)
        }
    }

    fun stop(context: Context) {
        val appContext = context.applicationContext
        appContext.stopService(Intent(appContext, TodayDashboardForegroundService::class.java))
    }

    fun ensureStartedIfEnabled(context: Context) {
        if (TodayDashboardPrefs.isEnabled(context)) {
            start(context)
        }
    }
}
