package com.example.tallybook.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.presentation.main.MainActivity
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.NotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 前台 Service：在通知栏常驻展示今日收支与本月剩余预算。
 */
class TodayDashboardForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var categoryMap: Map<Int, Category> = emptyMap()
    private var observeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            TodayDashboardPrefs.setEnabled(applicationContext, false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val initialSnapshot = TodayDashboardSnapshot.empty()
        if (!NotificationPermission.canPostNotifications(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification(initialSnapshot))
        observeAndUpdate()
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeAndUpdate() {
        observeJob?.cancel()
        observeJob = serviceScope.launch {
            val db = AppDatabase.getInstance(applicationContext)
            categoryMap = TodayDashboardReader.loadCategoryMap(db)
            val owner = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
            TodayDashboardReader.observeSnapshot(db, owner, categoryMap).collect { snapshot ->
                NotificationPermission.notifyManager(
                    this@TodayDashboardForegroundService,
                    NOTIFICATION_ID,
                    buildNotification(snapshot)
                )
            }
        }
    }

    private fun buildNotification(snapshot: TodayDashboardSnapshot): Notification {
        val compactView = RemoteViews(packageName, R.layout.notification_today_dashboard_compact).apply {
            setTextViewText(R.id.tvIncomeCompact, "收 ¥${snapshot.incomeYuan}")
            setTextViewText(R.id.tvExpenseCompact, "支 ¥${snapshot.expenseYuan}")
            setTextViewText(R.id.tvRemainingCompact, "余 ¥${snapshot.remainingBudgetYuan}")
        }

        val expandedView = RemoteViews(packageName, R.layout.notification_today_dashboard).apply {
            setTextViewText(R.id.tvIncome, "¥${snapshot.incomeYuan}")
            setTextViewText(R.id.tvExpense, "¥${snapshot.expenseYuan}")
            setTextViewText(R.id.tvRemainingBudget, "¥${snapshot.remainingBudgetYuan}")
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, TodayDashboardForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColor = ContextCompat.getColor(this, R.color.el_primary)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_home)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher))
            .setContentTitle(getString(R.string.today_dashboard_notification_title))
            .setContentText(snapshot.summaryLine)
            .setSubText(getString(R.string.today_dashboard_notification_subtext))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(compactView)
            .setCustomBigContentView(expandedView)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setDefaults(0)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setColor(accentColor)
            .setColorized(true)
            .addAction(0, getString(R.string.today_dashboard_notification_stop), stopIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.foregroundServiceBehavior = NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
        }

        return builder.build()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        manager.deleteNotificationChannel(PROMINENT_CHANNEL_ID)

        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null && existing.importance < NotificationManager.IMPORTANCE_HIGH) {
            manager.deleteNotificationChannel(CHANNEL_ID)
        }

        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.today_dashboard_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.today_dashboard_channel_desc)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                enableLights(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_STOP = "com.example.tallybook.action.STOP_TODAY_DASHBOARD"

        private const val LEGACY_CHANNEL_ID = "today_dashboard_foreground"
        private const val PROMINENT_CHANNEL_ID = "today_dashboard_foreground_prominent"
        private const val CHANNEL_ID = "today_dashboard_foreground_high"
        private const val NOTIFICATION_ID = 7001
        private const val REQUEST_OPEN_APP = 7101
        private const val REQUEST_STOP = 7102
    }
}
