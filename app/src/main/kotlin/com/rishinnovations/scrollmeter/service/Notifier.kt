package com.rishinnovations.scrollmeter.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import com.rishinnovations.scrollmeter.MainActivity
import com.rishinnovations.scrollmeter.R
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.BlockReason
import com.rishinnovations.scrollmeter.domain.Streaks

/** Only two kinds of notification: a limit reached and a badge earned. */
object Notifier {
    fun limitReached(context: Context, reason: BlockReason) {
        val repo = Repo.get(context)
        if (!repo.prefs.notifyLimit || reason == BlockReason.ALWAYS || reason == BlockReason.COOLDOWN) return
        val key = "told.${reason.name}"
        val today = repo.today().toEpochDay()
        if (repo.prefs.raw.getLong(key, -1) == today) return
        if (post(context, reason.ordinal + 1, reason.title, "ScrollMeter is applying your limit.")) {
            repo.prefs.raw.edit().putLong(key, today).apply()
        }
    }

    /** Once a day, when the reel count passes 80% of the limit. */
    fun limitWarning(context: Context) {
        val repo = Repo.get(context)
        if (!repo.prefs.notifyWarn) return
        val limit = repo.prefs.limits.reels
        val reels = repo.todayUsage().reels
        if (limit <= 0 || reels < limit * 0.8 || reels >= limit) return
        val today = repo.today().toEpochDay()
        if (repo.prefs.raw.getLong("told.warn", -1) == today) return
        if (post(context, 90, "Almost at your reel limit", "$reels of $limit reels used today.")) {
            repo.prefs.raw.edit().putLong("told.warn", today).apply()
        }
    }

    fun stopped(context: Context) {
        if (!Repo.get(context).prefs.notifyStop) return
        post(context, 91, "ScrollMeter stopped", "Your phone stopped it. Open the app to switch it back on.")
    }

    fun checkBadges(context: Context) {
        val repo = Repo.get(context)
        if (!repo.prefs.notifyBadge) return
        val told = repo.prefs.raw.getStringSet("toldBadges", emptySet()).orEmpty()
        val fresh = Streaks.earned(repo.records(), repo.today()).keys.filter { it.name !in told }
        val best = fresh.maxByOrNull { it.days } ?: return
        if (post(context, 100, "${best.label} badge earned", "Reel limit streak of ${best.days} days.")) {
            repo.prefs.raw.edit().putStringSet("toldBadges", told + fresh.map { it.name }).apply()
        }
    }

    private fun post(context: Context, id: Int, title: String, text: String): Boolean {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("alerts", "Limits and badges", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            id,
            NotificationCompat.Builder(context, "alerts")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return true
    }
}
