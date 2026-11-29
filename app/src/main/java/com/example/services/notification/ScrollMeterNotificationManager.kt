package com.example.services.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ScrollMeterNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_TRACKING = "scrollmeter_tracking"
        const val CHANNEL_ALERTS = "scrollmeter_alerts"
        const val NOTIFICATION_ID_OVERLAY = 1001
        const val NOTIFICATION_ID_WARNING = 1002
        const val NOTIFICATION_ID_DETOX = 1003
    }

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val trackingChannel = NotificationChannel(
            CHANNEL_TRACKING,
            context.getString(R.string.notification_channel_tracking_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_tracking_desc)
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notification_channel_alerts_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_alerts_desc)
        }

        manager.createNotificationChannel(trackingChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun buildOverlayForegroundNotification(todayTotal: Int, goal: Int, statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hideIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, com.example.services.overlay.FloatingCounterService::class.java).apply {
                action = com.example.services.overlay.FloatingCounterService.ACTION_HIDE_10M
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            2,
            Intent(context, com.example.services.overlay.FloatingCounterService::class.java).apply {
                action = com.example.services.overlay.FloatingCounterService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ScrollMeter Active • $todayTotal / $goal today")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Hide 10m", hideIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    fun showLimitWarning(currentCount: Int, goal: Int) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Mindful check-in")
            .setContentText("You've watched $currentCount of $goal short videos today. A quick breather can reset your focus.")
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_WARNING, notification) }
    }

    fun showDetoxCompleted(durationMinutes: Int) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Detox session complete")
            .setContentText("You stayed away from short-form feeds for $durationMinutes minutes. Great focus.")
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DETOX, notification) }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
