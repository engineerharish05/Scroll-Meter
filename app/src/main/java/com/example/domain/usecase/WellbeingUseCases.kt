package com.example.domain.usecase

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.database.entity.BlockRuleEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.GoalEntity
import com.example.data.database.entity.StreakRecordEntity
import com.example.data.repository.ScrollMeterRepository
import com.example.domain.model.AchievementType
import com.example.domain.model.AppSettings
import com.example.domain.model.BlockDecision
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.DetoxMode
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.ShareCardType
import com.example.domain.model.ShortVideoPlatform
import com.example.utils.ClockProvider
import com.example.utils.DateTimeUtils
import com.example.utils.SystemClockProvider
import java.io.File
import java.io.FileOutputStream

class StartDetoxUseCase(
    private val repository: ScrollMeterRepository,
    private val clock: ClockProvider = SystemClockProvider
) {
    suspend operator fun invoke(
        mode: DetoxMode,
        durationMinutes: Int,
        platforms: Set<ShortVideoPlatform>
    ): DetoxSessionEntity {
        val now = clock.nowMillis()
        // End any previously lingering active detox cleanly
        repository.getActiveDetox()?.let { existing ->
            repository.updateDetox(
                existing.copy(
                    isActive = false,
                    actualDurationMillis = (now - existing.startTime).coerceAtLeast(0L),
                    completed = now >= existing.endTime,
                    exitReason = if (now >= existing.endTime) "Completed" else "Replaced by new session"
                )
            )
        }
        val durationMillis = durationMinutes.coerceAtLeast(1) * 60_000L
        val session = DetoxSessionEntity(
            mode = mode.name,
            startTime = now,
            endTime = now + durationMillis,
            plannedDurationMillis = durationMillis,
            actualDurationMillis = 0L,
            appsRestricted = platforms.joinToString(",") { it.name },
            completed = false,
            isActive = true,
            exitReason = ""
        )
        val id = repository.insertDetox(session)
        return session.copy(id = id)
    }
}

class EndDetoxUseCase(
    private val repository: ScrollMeterRepository,
    private val clock: ClockProvider = SystemClockProvider
) {
    suspend operator fun invoke(
        reason: String = "Ended early",
        forceCompleted: Boolean = false
    ): DetoxSessionEntity? {
        val active = repository.getActiveDetox() ?: return null
        val now = clock.nowMillis()
        val completed = forceCompleted || now >= active.endTime
        val updated = active.copy(
            isActive = false,
            actualDurationMillis = (now - active.startTime).coerceAtLeast(0L),
            completed = completed,
            exitReason = if (completed) "Completed" else reason
        )
        repository.updateDetox(updated)
        return updated
    }
}

class EvaluateStreakUseCase(
    private val clock: ClockProvider = SystemClockProvider
) {
    /**
     * Pure domain calculation of separate Daily Goal achievement streaks and Detox streaks.
     * Handles midnight transitions, calendar gaps, and multiple sessions per day reliably.
     */
    fun calculate(
        summaries: List<DailySummaryEntity>,
        todayKey: String = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone()),
        detoxSessions: List<DetoxSessionEntity> = emptyList()
    ): StreakRecordEntity {
        val goalStreak = calculateGoalStreak(summaries, todayKey)
        val detoxStreak = calculateDetoxStreak(detoxSessions, todayKey)

        return StreakRecordEntity(
            id = 1,
            currentStreak = goalStreak.current,
            longestStreak = goalStreak.longest,
            lastSuccessfulDate = goalStreak.lastDate,
            detoxCurrentStreak = detoxStreak.current,
            detoxLongestStreak = detoxStreak.longest,
            lastDetoxCompletedDate = detoxStreak.lastDate
        )
    }

    private fun calculateGoalStreak(
        summaries: List<DailySummaryEntity>,
        todayKey: String
    ): StreakCalcResult {
        if (summaries.isEmpty()) return StreakCalcResult()

        val sorted = summaries
            .filter { it.totalVideos > 0 || it.correctionTotal != 0 || it.date == todayKey }
            .sortedBy { it.date }
        if (sorted.isEmpty()) return StreakCalcResult()

        var longest = 0
        var running = 0
        var prevSuccessDate: String? = null
        var lastSuccessDate = ""

        for (day in sorted) {
            if (day.goalAchieved) {
                val gap = if (prevSuccessDate != null) {
                    DateTimeUtils.daysBetween(prevSuccessDate, day.date, clock.timeZone())
                } else {
                    1
                }
                running = if (prevSuccessDate != null && gap == 1) running + 1 else 1
                if (running > longest) longest = running
                prevSuccessDate = day.date
                lastSuccessDate = day.date
            } else {
                running = 0
                prevSuccessDate = null
            }
        }

        val current = if (lastSuccessDate.isNotEmpty()) {
            val daysSinceLast = DateTimeUtils.daysBetween(lastSuccessDate, todayKey, clock.timeZone())
            if (daysSinceLast in 0..1) running else 0
        } else {
            0
        }

        return StreakCalcResult(current = current, longest = longest, lastDate = lastSuccessDate)
    }

    private fun calculateDetoxStreak(
        detoxSessions: List<DetoxSessionEntity>,
        todayKey: String
    ): StreakCalcResult {
        val completedDays = detoxSessions
            .asSequence()
            .filter { it.completed }
            .map { session ->
                val ts = if (session.endTime > 0L) session.endTime else session.startTime
                DateTimeUtils.dayKey(ts, clock.timeZone())
            }
            .distinct()
            .sorted()
            .toList()

        if (completedDays.isEmpty()) return StreakCalcResult()

        var longest = 0
        var running = 0
        var prevDate: String? = null
        var lastDate = ""

        for (dayKey in completedDays) {
            val gap = if (prevDate != null) {
                DateTimeUtils.daysBetween(prevDate, dayKey, clock.timeZone())
            } else {
                1
            }
            running = if (prevDate != null && gap == 1) running + 1 else 1
            if (running > longest) longest = running
            prevDate = dayKey
            lastDate = dayKey
        }

        val current = if (lastDate.isNotEmpty()) {
            val daysSinceLast = DateTimeUtils.daysBetween(lastDate, todayKey, clock.timeZone())
            if (daysSinceLast in 0..1) running else 0
        } else {
            0
        }

        return StreakCalcResult(current = current, longest = longest, lastDate = lastDate)
    }

    private data class StreakCalcResult(
        val current: Int = 0,
        val longest: Int = 0,
        val lastDate: String = ""
    )
}

class EvaluateAchievementUseCase(
    private val repository: ScrollMeterRepository,
    private val clock: ClockProvider = SystemClockProvider
) {
    suspend operator fun invoke(
        summaries: List<DailySummaryEntity>,
        goal: GoalEntity,
        streak: StreakRecordEntity,
        completedDetoxCount: Int
    ): List<AchievementType> {
        val now = clock.nowMillis()
        val newlyUnlocked = mutableListOf<AchievementType>()

        suspend fun checkAndUnlock(type: AchievementType, condition: Boolean, meta: String = "") {
            if (condition && repository.unlockAchievement(type.name, now, meta)) {
                newlyUnlocked.add(type)
            }
        }

        val trackedDays = summaries.filter { it.totalVideos > 0 }
        checkAndUnlock(AchievementType.FIRST_TRACKING_DAY, trackedDays.isNotEmpty())
        checkAndUnlock(AchievementType.MINDFUL_START, goal.globalGoal != 100 || trackedDays.isNotEmpty())
        checkAndUnlock(AchievementType.STREAK_3_DAYS, streak.longestStreak >= 3)
        checkAndUnlock(AchievementType.STREAK_7_DAYS, streak.longestStreak >= 7)
        checkAndUnlock(AchievementType.STREAK_30_DAYS, streak.longestStreak >= 30)
        checkAndUnlock(AchievementType.DETOX_COMPLETED, completedDetoxCount >= 1)

        val baseline = goal.baseline.coerceAtLeast(1)
        val latest = trackedDays.maxByOrNull { it.date }
        val reductionPct = if (latest != null && baseline > 0) {
            (((baseline - latest.totalVideos).toFloat() / baseline.toFloat()) * 100f).toInt()
        } else {
            0
        }
        checkAndUnlock(AchievementType.REDUCTION_MILESTONE, latest != null && reductionPct >= 20, "$reductionPct%")
        checkAndUnlock(AchievementType.REDUCTION_50_PERCENT, latest != null && reductionPct >= 50, "$reductionPct%")

        val recent7 = summaries.sortedByDescending { it.date }.take(7)
        val weeklyAchievedCount = recent7.count { it.goalAchieved && it.totalVideos > 0 }
        checkAndUnlock(AchievementType.WEEKLY_GOAL_ACHIEVED, weeklyAchievedCount >= 5)

        val hasPersonalBest = trackedDays.any { it.totalVideos <= (it.goal / 2).coerceAtLeast(1) }
        checkAndUnlock(AchievementType.PERSONAL_BEST, hasPersonalBest)

        return newlyUnlocked
    }
}

class ApplyBlockRuleUseCase(
    private val clock: ClockProvider = SystemClockProvider
) {
    /**
     * Evaluates whether a detected short-video feed should be restricted right now.
     * NEVER blocks non-short screens (DMs, search, profiles, long-form video).
     */
    operator fun invoke(
        platform: ShortVideoPlatform,
        isInShortVideoFeed: Boolean,
        todaySummary: DailySummaryEntity?,
        goal: GoalEntity,
        effectiveGlobalGoal: Int,
        activeDetox: DetoxSessionEntity?,
        enabledRules: List<BlockRuleEntity>,
        settings: AppSettings
    ): BlockDecision {
        if (!isInShortVideoFeed) {
            return BlockDecision(shouldBlock = false)
        }

        val now = clock.nowMillis()
        // Respect active temporary emergency override unless in Hard Detox
        val isHardDetox = activeDetox != null &&
            activeDetox.isActive &&
            activeDetox.endTime > now &&
            activeDetox.mode == DetoxMode.HARD.name

        if (!isHardDetox && settings.emergencyOverrideUntil > now) {
            return BlockDecision(shouldBlock = false)
        }

        // 1. Active Detox Session check
        if (activeDetox != null && activeDetox.isActive && activeDetox.endTime > now) {
            val restrictedPlatforms = activeDetox.appsRestricted
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (restrictedPlatforms.isEmpty() || platform.name in restrictedPlatforms) {
                val remaining = activeDetox.endTime - now
                return BlockDecision(
                    shouldBlock = true,
                    triggerType = BlockTriggerType.DETOX_SESSION,
                    reasonMessage = "${if (isHardDetox) "Hard Detox" else "Detox session"} is active for ${platform.feedLabel}.",
                    remainingDetoxMillis = remaining,
                    allowEmergencyOverride = !isHardDetox && settings.emergencyOverrideEnabled
                )
            }
        }

        // 2. Manual Block / Challenge Rules
        val matchingRules = enabledRules.filter { rule ->
            rule.enabled && (rule.platform == "ALL" || rule.platform == platform.name)
        }

        val manualRule = matchingRules.firstOrNull {
            it.triggerType == BlockTriggerType.MANUAL_BLOCK.name ||
                it.triggerType == BlockTriggerType.CHALLENGE_RESTRICTION.name
        }
        if (manualRule != null) {
            return BlockDecision(
                shouldBlock = true,
                triggerType = runCatching { BlockTriggerType.valueOf(manualRule.triggerType) }
                    .getOrDefault(BlockTriggerType.MANUAL_BLOCK),
                reasonMessage = manualRule.label.ifBlank { "${platform.feedLabel} is manually locked." },
                allowEmergencyOverride = settings.emergencyOverrideEnabled
            )
        }

        // 3. Scheduled Block Windows
        val currentMinute = DateTimeUtils.minuteOfDay(now, clock.timeZone())
        val activeSchedule = matchingRules.firstOrNull { rule ->
            rule.triggerType == BlockTriggerType.SCHEDULED_BLOCK.name &&
                DateTimeUtils.isWithinScheduleWindow(
                    currentMinuteOfDay = currentMinute,
                    startMinute = rule.scheduleStartMinute,
                    endMinute = rule.scheduleEndMinute
                )
        }
        if (activeSchedule != null) {
            return BlockDecision(
                shouldBlock = true,
                triggerType = BlockTriggerType.SCHEDULED_BLOCK,
                reasonMessage = activeSchedule.label.ifBlank { "Scheduled short-video focus window is active." },
                allowEmergencyOverride = settings.emergencyOverrideEnabled
            )
        }

        // 4. Daily Limit Reached
        val dailyLimitRule = matchingRules.firstOrNull {
            it.triggerType == BlockTriggerType.DAILY_LIMIT_REACHED.name
        }
        if (dailyLimitRule != null) {
            val total = todaySummary?.totalVideos ?: 0
            val perAppCount = when (platform) {
                ShortVideoPlatform.INSTAGRAM -> todaySummary?.instagramCount ?: 0
                ShortVideoPlatform.YOUTUBE -> todaySummary?.youtubeCount ?: 0
                ShortVideoPlatform.FACEBOOK -> todaySummary?.facebookCount ?: 0
            }
            val perAppLimit = when (platform) {
                ShortVideoPlatform.INSTAGRAM -> goal.instagramGoal
                ShortVideoPlatform.YOUTUBE -> goal.youtubeGoal
                ShortVideoPlatform.FACEBOOK -> goal.facebookGoal
            }
            if (total >= effectiveGlobalGoal) {
                return BlockDecision(
                    shouldBlock = true,
                    triggerType = BlockTriggerType.DAILY_LIMIT_REACHED,
                    reasonMessage = "You reached your daily goal of $effectiveGlobalGoal short videos.",
                    allowEmergencyOverride = settings.emergencyOverrideEnabled
                )
            }
            if (perAppLimit > 0 && perAppCount >= perAppLimit) {
                return BlockDecision(
                    shouldBlock = true,
                    triggerType = BlockTriggerType.DAILY_LIMIT_REACHED,
                    reasonMessage = "You reached your ${platform.displayName} limit ($perAppLimit videos).",
                    allowEmergencyOverride = settings.emergencyOverrideEnabled
                )
            }
        }

        return BlockDecision(shouldBlock = false)
    }
}

class GenerateShareCardUseCase {

    data class ShareCardInput(
        val type: ShareCardType,
        val theme: ShareCardTheme,
        val displayName: String,
        val headline: String,
        val primaryMetric: String,
        val subline: String,
        val footerBreakdown: String,
        val hideBreakdown: Boolean
    )

    fun renderBitmap(input: ShareCardInput): Bitmap {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val palette = when (input.theme) {
            ShareCardTheme.INDIGO_CALM -> SharePalette(
                bgColor = Color.parseColor("#0A0A0A"),
                panelColor = Color.parseColor("#171717"),
                borderColor = Color.parseColor("#333333"),
                badgeBg = Color.WHITE,
                badgeText = Color.parseColor("#0A0A0A"),
                textPrimary = Color.WHITE,
                textSecondary = Color.parseColor("#B3B3B3"),
                dividerColor = Color.parseColor("#383838")
            )
            ShareCardTheme.MIDNIGHT_SLATE -> SharePalette(
                bgColor = Color.parseColor("#242424"),
                panelColor = Color.parseColor("#303030"),
                borderColor = Color.parseColor("#4D4D4D"),
                badgeBg = Color.parseColor("#E5E5E5"),
                badgeText = Color.parseColor("#141414"),
                textPrimary = Color.parseColor("#FAFAFA"),
                textSecondary = Color.parseColor("#C4C4C4"),
                dividerColor = Color.parseColor("#4D4D4D")
            )
            ShareCardTheme.SAGE_MINIMAL -> SharePalette(
                bgColor = Color.WHITE,
                panelColor = Color.parseColor("#F5F5F5"),
                borderColor = Color.parseColor("#D4D4D4"),
                badgeBg = Color.parseColor("#0A0A0A"),
                badgeText = Color.WHITE,
                textPrimary = Color.parseColor("#0A0A0A"),
                textSecondary = Color.parseColor("#525252"),
                dividerColor = Color.parseColor("#D4D4D4")
            )
        }

        // Solid flat monochrome background (no gradient)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.bgColor
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Flat card panel with crisp monochrome stroke
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.panelColor
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = palette.borderColor
        }
        val cardRect = RectF(76f, 110f, width - 76f, height - 110f)
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

        // Monochrome pill badge
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.badgeBg }
        canvas.drawRoundRect(RectF(132f, 176f, 480f, 240f), 32f, 32f, badgePaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(input.type.label.uppercase(), 164f, 219f, badgeTextPaint)

        // Display name if provided
        if (input.displayName.isNotBlank()) {
            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondary
                textSize = 38f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            canvas.drawText(input.displayName, 132f, 330f, namePaint)
        }

        // Big metric
        val metricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            textSize = 148f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(input.primaryMetric, 132f, 540f, metricPaint)

        // Headline (wrapped cleanly across 2 lines if needed)
        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(canvas, input.headline, 132f, 650f, width - 264f, 68f, headlinePaint)

        // Subline
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            textSize = 38f
        }
        drawWrappedText(canvas, input.subline, 132f, 845f, width - 264f, 52f, subPaint)

        // Divider
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.dividerColor
            strokeWidth = 2f
        }
        canvas.drawLine(132f, 1020f, width - 132f, 1020f, dividerPaint)

        // Breakdown or privacy note
        val footerText = if (input.hideBreakdown) {
            "Tracked locally with ScrollMeter"
        } else {
            input.footerBreakdown
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            textSize = 34f
        }
        canvas.drawText(footerText, 132f, 1095f, footerPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("ScrollMeter • Count every scroll.", 132f, 1175f, brandPaint)

        return bitmap
    }

    fun writeShareCardToCache(context: Context, input: ShareCardInput): File {
        val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
        val file = File(dir, "scrollmeter_${input.type.name.lowercase()}_${System.currentTimeMillis()}.png")
        val bitmap = renderBitmap(input)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return file
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float,
        paint: Paint
    ) {
        val words = text.split(" ")
        var line = ""
        var y = startY
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                canvas.drawText(line, x, y, paint)
                line = word
                y += lineHeight
            } else {
                line = candidate
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line, x, y, paint)
        }
    }

    private data class SharePalette(
        val bgColor: Int,
        val panelColor: Int,
        val borderColor: Int,
        val badgeBg: Int,
        val badgeText: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val dividerColor: Int
    )
}
