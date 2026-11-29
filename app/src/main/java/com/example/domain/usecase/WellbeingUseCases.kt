package com.example.domain.usecase

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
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
     * Pure domain calculation of current and longest goal-meeting streaks.
     * Handles midnight transitions and calendar gaps reliably.
     */
    fun calculate(summaries: List<DailySummaryEntity>, todayKey: String = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone())): StreakRecordEntity {
        if (summaries.isEmpty()) return StreakRecordEntity()

        val sorted = summaries
            .filter { it.totalVideos > 0 || it.correctionTotal != 0 || it.date == todayKey }
            .sortedBy { it.date }
        if (sorted.isEmpty()) return StreakRecordEntity()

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

        // Current streak remains active if last successful date is today or yesterday
        val current = if (lastSuccessDate.isNotEmpty()) {
            val daysSinceLast = DateTimeUtils.daysBetween(lastSuccessDate, todayKey, clock.timeZone())
            if (daysSinceLast in 0..1) running else 0
        } else {
            0
        }

        return StreakRecordEntity(
            id = 1,
            currentStreak = current,
            longestStreak = longest,
            lastSuccessfulDate = lastSuccessDate
        )
    }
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

        val (bgStart, bgEnd, accent, textPrimary, textSecondary) = when (input.theme) {
            ShareCardTheme.INDIGO_CALM -> SharePalette(
                bgStart = Color.parseColor("#1E1B4B"),
                bgEnd = Color.parseColor("#312E81"),
                accent = Color.parseColor("#818CF8"),
                textPrimary = Color.WHITE,
                textSecondary = Color.parseColor("#C7D2FE")
            )
            ShareCardTheme.MIDNIGHT_SLATE -> SharePalette(
                bgStart = Color.parseColor("#0F172A"),
                bgEnd = Color.parseColor("#1E293B"),
                accent = Color.parseColor("#38BDF8"),
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#94A3B8")
            )
            ShareCardTheme.SAGE_MINIMAL -> SharePalette(
                bgStart = Color.parseColor("#064E3B"),
                bgEnd = Color.parseColor("#0F766E"),
                accent = Color.parseColor("#34D399"),
                textPrimary = Color.WHITE,
                textSecondary = Color.parseColor("#A7F3D0")
            )
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), bgStart, bgEnd, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle decorative card panel
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(32, 255, 255, 255)
        }
        val cardRect = RectF(76f, 110f, width - 76f, height - 110f)
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

        // Accent pill badge
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRoundRect(RectF(132f, 176f, 460f, 240f), 32f, 32f, badgePaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(input.type.label.uppercase(), 164f, 219f, badgeTextPaint)

        // Display name if provided
        if (input.displayName.isNotBlank()) {
            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textSecondary
                textSize = 38f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            canvas.drawText(input.displayName, 132f, 330f, namePaint)
        }

        // Big metric
        val metricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 148f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(input.primaryMetric, 132f, 540f, metricPaint)

        // Headline (wrapped cleanly across 2 lines if needed)
        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(canvas, input.headline, 132f, 650f, width - 264f, 68f, headlinePaint)

        // Subline
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 38f
        }
        drawWrappedText(canvas, input.subline, 132f, 845f, width - 264f, 52f, subPaint)

        // Divider
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 255, 255, 255)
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
            color = textSecondary
            textSize = 34f
        }
        canvas.drawText(footerText, 132f, 1095f, footerPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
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
        val bgStart: Int,
        val bgEnd: Int,
        val accent: Int,
        val textPrimary: Int,
        val textSecondary: Int
    )
}
