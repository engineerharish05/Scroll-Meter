package com.rishinnovations.scrollmeter.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.rishinnovations.scrollmeter.MainActivity
import com.rishinnovations.scrollmeter.R
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.Streaks

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.refresh(context)
}

/** Small 2x2 streak card. */
class StreakWidget : BaseWidget()

/** Wide 4x2 streak cards with the last seven days. */
class StreakWideWidget : BaseWidget()

/** Medium 4x2 dashboard. */
class DashboardWidget : BaseWidget()

/** Large 4x3 dashboard with data and a seven day chart. */
class DashboardLargeWidget : BaseWidget()

object Widgets {
    private enum class Kind(val provider: Class<*>, val wDp: Int, val hDp: Int, val label: String) {
        STREAK(StreakWidget::class.java, 150, 150, "Reel limit streak"),
        STREAK_WIDE(StreakWideWidget::class.java, 300, 150, "Streaks"),
        DASH(DashboardWidget::class.java, 300, 150, "Today"),
        DASH_LARGE(DashboardLargeWidget::class.java, 300, 230, "Today"),
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val found = Kind.entries.associateWith { manager.getAppWidgetIds(ComponentName(context, it.provider)) }
        if (found.values.all { it.isEmpty() }) return

        val repo = Repo.get(context)
        repo.touchDay()
        val records = repo.records()
        val today = repo.today()
        val usage = repo.todayUsage()
        val limits = repo.prefs.limits
        val bytes = repo.totalsFor(today).bytes
        val reelStreak = Streaks.streak(records, today) { it.reelsMet }.current
        val scrollStreak = Streaks.streak(records, today) { it.scrollsMet }.current
        val week = (6 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            if (back == 0) usage.reels else records.firstOrNull { it.date == date }?.reels ?: 0
        }
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        found.forEach { (kind, ids) ->
            ids.forEach { id ->
                // Draw to the size the launcher gave this widget, so it fills the space.
                val options = manager.getAppWidgetOptions(id)
                val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, kind.wDp).takeIf { it > 40 } ?: kind.wDp
                val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, kind.hDp).takeIf { it > 40 } ?: kind.hDp
                val art = WidgetArt(context, w, h)
                val (bitmap, description) = when (kind) {
                    Kind.STREAK -> art.streakSmall(reelStreak) to "Reel limit streak: $reelStreak days"
                    Kind.STREAK_WIDE -> art.streakWide(reelStreak, scrollStreak, records, today) to
                        "Reel limit streak $reelStreak days, scroll limit streak $scrollStreak days"
                    Kind.DASH, Kind.DASH_LARGE -> art.dashboard(usage, limits, bytes, week, kind == Kind.DASH_LARGE) to
                        "Today: ${usage.reels} of ${limits.reels} reels, ${usage.swipes} of ${limits.scrolls} scrolls"
                }
                val views = RemoteViews(context.packageName, R.layout.widget_image).apply {
                    setImageViewBitmap(R.id.art, bitmap)
                    setContentDescription(R.id.art, description)
                    setOnClickPendingIntent(R.id.root, open)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}
