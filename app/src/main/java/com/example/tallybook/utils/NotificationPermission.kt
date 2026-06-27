package com.example.tallybook.utils

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** 通知权限检查，消除 MissingPermission Lint 并避免 API 33+ 崩溃。 */
object NotificationPermission {

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun notifyCompat(context: Context, id: Int, notification: Notification) {
        if (!canPostNotifications(context)) return
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun notifyManager(context: Context, id: Int, notification: Notification) {
        if (!canPostNotifications(context)) return
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }
}
