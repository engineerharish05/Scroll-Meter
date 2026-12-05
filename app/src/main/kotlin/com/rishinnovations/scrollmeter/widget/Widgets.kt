package com.rishinnovations.scrollmeter.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.rishinnovations.scrollmeter.MainActivity
import com.rishinnovations.scrollmeter.R
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.Streaks

class StreakWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)
}

class DashboardWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)
}

object Widgets {
    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val streakIds = manager.getAppWidgetIds(ComponentName(context, StreakWidget::class.java))
        val dashIds = manager.getAppWidgetIds(ComponentName(context, DashboardWidget::class.java))
        if (streakIds.isEmpty() && dashIds.isEmpty()) return

        val repo = Repo.get(context)
        repo.touchDay()
        val records = repo.records()
        val today = repo.today()
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        if (streakIds.isNotEmpty()) {
            val views = RemoteViews(context.packageName, R.layout.widget_streak).apply {
                setTextViewText(R.id.reel_value, Streaks.streak(records, today) { it.reelsMet }.current.toString())
                setTextViewText(R.id.scroll_value, Streaks.streak(records, today) { it.scrollsMet }.current.toString())
                setOnClickPendingIntent(R.id.root, open)
            }
            manager.updateAppWidget(streakIds, views)
        }
        if (dashIds.isNotEmpty()) {
            val usage = repo.todayUsage()
            val limits = repo.prefs.limits
            val views = RemoteViews(context.packageName, R.layout.widget_dashboard).apply {
                setTextViewText(R.id.reels, "${usage.reels} / ${limits.reels} reels")
                setProgressBar(R.id.reel_bar, limits.reels, usage.reels.coerceAtMost(limits.reels), false)
                setTextViewText(R.id.scrolls, "${usage.swipes} / ${limits.scrolls} scrolls")
                setProgressBar(R.id.scroll_bar, limits.scrolls, usage.swipes.coerceAtMost(limits.scrolls), false)
                setTextViewText(R.id.time, "${usage.seconds / 60} min watched today")
                setOnClickPendingIntent(R.id.root, open)
            }
            manager.updateAppWidget(dashIds, views)
        }
    }
}
