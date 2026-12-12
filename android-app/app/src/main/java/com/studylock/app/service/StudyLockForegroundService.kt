package com.studylock.app.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.studylock.app.core.StudyLockEngine
import com.studylock.app.core.StudyLockSnapshot
import com.studylock.app.data.StudyLockLocator
import com.studylock.app.ui.MainActivity

class StudyLockForegroundService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var notificationManager: NotificationManager

    private val tickRunnable = object : Runnable {
        override fun run() {
            val snapshot = StudyLockLocator.engine(this@StudyLockForegroundService).getSnapshot()
            if (!snapshot.isLocked) {
                showUnlockedNotification()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }

            notificationManager.notify(NOTIFICATION_ID, buildActiveNotification(snapshot))
            handler.postDelayed(this, TICK_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val snapshot = StudyLockLocator.engine(this).getSnapshot()
        if (!snapshot.isLocked) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildActiveNotification(snapshot)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        handler.removeCallbacks(tickRunnable)
        handler.postDelayed(tickRunnable, TICK_INTERVAL_MS)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val snapshot = StudyLockLocator.engine(this).getSnapshot()
        if (snapshot.isLocked) {
            val restartIntent = Intent(applicationContext, StudyLockForegroundService::class.java)
            val pendingIntent = PendingIntent.getService(
                applicationContext,
                1001,
                restartIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + 500L,
                pendingIntent
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(tickRunnable)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureNotificationChannel() {
        val activeChannel = NotificationChannel(
            CHANNEL_ACTIVE_ID,
            "Study Mode Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows the live remaining Study Mode lock time"
            setShowBadge(false)
        }

        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE_ID,
            "Study Mode Complete",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies when your Study Mode lock finishes"
        }

        notificationManager.createNotificationChannel(activeChannel)
        notificationManager.createNotificationChannel(completeChannel)
    }

    private fun buildActiveNotification(snapshot: StudyLockSnapshot): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formatted = StudyLockEngine.formatRemainingTime(snapshot.remainingMs)
        return NotificationCompat.Builder(this, CHANNEL_ACTIVE_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Study Mode Active • $formatted left")
            .setContentText("Instagram & YouTube are locked")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPendingIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun showUnlockedNotification() {
        val openIntent = Intent(this, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_COMPLETE_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Study Mode Complete")
            .setContentText("Instagram & YouTube are now unlocked.")
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()
        notificationManager.notify(COMPLETE_NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ACTIVE_ID = "study_lock_active"
        private const val CHANNEL_COMPLETE_ID = "study_lock_complete"
        private const val NOTIFICATION_ID = 4001
        private const val COMPLETE_NOTIFICATION_ID = 4002
        private const val TICK_INTERVAL_MS = 1000L

        fun start(context: Context) {
            val intent = Intent(context, StudyLockForegroundService::class.java)
            context.startForegroundService(intent)
        }
    }
}
