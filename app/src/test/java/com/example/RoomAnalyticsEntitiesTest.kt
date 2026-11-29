package com.example

import com.example.data.database.ScrollMeterDatabase
import com.example.data.database.entity.DailyScrollInteractionEntity
import com.example.data.database.entity.HourlyScrollBucketEntity
import com.example.data.database.entity.SessionEntity
import com.example.data.database.entity.VideoEventEntity
import com.example.data.repository.ScrollAnalyticsAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RoomAnalyticsEntitiesTest {

    @Test
    fun `daily scroll interactions aggregate automatic counts and manual corrections separately per platform`() {
        val dayKey = "2026-11-29"
        val events = listOf(
            VideoEventEntity(
                appPackage = "com.instagram.android",
                platform = "INSTAGRAM",
                feedType = "REELS",
                timestamp = 1_000L,
                dayKey = dayKey,
                confidence = "HIGH",
                detectionMethod = "ACCESSIBILITY_STRUCTURAL",
                deduplicationKey = "ig_1",
                eventType = "TYPE_VIEW_SCROLLED"
            ),
            VideoEventEntity(
                appPackage = "com.instagram.android",
                platform = "INSTAGRAM",
                feedType = "REELS",
                timestamp = 5_000L,
                dayKey = dayKey,
                confidence = "HIGH",
                detectionMethod = "ACCESSIBILITY_STRUCTURAL",
                deduplicationKey = "ig_2",
                eventType = "TYPE_VIEW_SCROLLED"
            ),
            VideoEventEntity(
                appPackage = "com.instagram.android",
                platform = "INSTAGRAM",
                feedType = "REELS",
                timestamp = 8_000L,
                dayKey = dayKey,
                confidence = "HIGH",
                detectionMethod = "MANUAL_CORRECTION",
                deduplicationKey = "manual_ig",
                eventType = "MANUAL_CORRECTION",
                isManualCorrection = true,
                correctionValue = 3
            ),
            VideoEventEntity(
                appPackage = "com.google.android.youtube",
                platform = "YOUTUBE",
                feedType = "SHORTS",
                timestamp = 9_000L,
                dayKey = dayKey,
                confidence = "HIGH",
                detectionMethod = "ACCESSIBILITY_STRUCTURAL",
                deduplicationKey = "yt_1",
                eventType = "TYPE_VIEW_SCROLLED"
            )
        )
        val sessions = listOf(
            SessionEntity(
                appPackage = "com.instagram.android",
                platform = "INSTAGRAM",
                feedType = "REELS",
                dayKey = dayKey,
                startTime = 1_000L,
                endTime = 5_000L,
                durationSeconds = 36L,
                videoCount = 2
            ),
            SessionEntity(
                appPackage = "com.google.android.youtube",
                platform = "YOUTUBE",
                feedType = "SHORTS",
                dayKey = dayKey,
                startTime = 9_000L,
                endTime = 9_000L,
                durationSeconds = 18L,
                videoCount = 1
            )
        )

        val rows = ScrollAnalyticsAggregator.buildDailyInteractions(
            dayKey = dayKey,
            events = events,
            sessions = sessions,
            estimatedSecondsPerVideo = 18L,
            nowMillis = 10_000L
        )

        assertEquals(2, rows.size)

        val ig = rows.first { it.platform == "INSTAGRAM" }
        assertEquals(2, ig.scrollInteractionCount)
        assertEquals(3, ig.manualAdjustmentDelta)
        assertEquals(5, ig.effectiveTotalCount)
        assertEquals(1, ig.sessionCount)
        assertEquals(90L, ig.estimatedSeconds)
        assertEquals(1_000L, ig.firstInteractionAt)
        assertEquals(8_000L, ig.lastInteractionAt)

        val yt = rows.first { it.platform == "YOUTUBE" }
        assertEquals(1, yt.scrollInteractionCount)
        assertEquals(0, yt.manualAdjustmentDelta)
        assertEquals(1, yt.effectiveTotalCount)
    }

    @Test
    fun `hourly scroll buckets group automatic events by local hour and filter by date range`() {
        val utc = TimeZone.getTimeZone("UTC")
        val h14 = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 29, 14, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val h21 = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 29, 21, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val events = listOf(
            VideoEventEntity(
                appPackage = "com.instagram.android",
                platform = "INSTAGRAM",
                feedType = "REELS",
                timestamp = h14,
                dayKey = "2026-11-29",
                confidence = "HIGH",
                detectionMethod = "ACCESSIBILITY_STRUCTURAL",
                deduplicationKey = "k1",
                eventType = "TYPE_VIEW_SCROLLED"
            ),
            VideoEventEntity(
                appPackage = "com.instagram.android",
                platform = "INSTAGRAM",
                feedType = "REELS",
                timestamp = h14 + 5_000L,
                dayKey = "2026-11-29",
                confidence = "HIGH",
                detectionMethod = "ACCESSIBILITY_STRUCTURAL",
                deduplicationKey = "k2",
                eventType = "TYPE_VIEW_SCROLLED"
            ),
            VideoEventEntity(
                appPackage = "com.google.android.youtube",
                platform = "YOUTUBE",
                feedType = "SHORTS",
                timestamp = h21,
                dayKey = "2026-11-29",
                confidence = "HIGH",
                detectionMethod = "ACCESSIBILITY_STRUCTURAL",
                deduplicationKey = "k3",
                eventType = "TYPE_VIEW_SCROLLED"
            )
        )

        val buckets = ScrollAnalyticsAggregator.buildHourlyBuckets(events, utc, nowMillis = h21)
        assertEquals(2, buckets.size)

        val olderBucket = HourlyScrollBucketEntity(
            date = "2026-11-20",
            hourOfDay = 14,
            platform = "INSTAGRAM",
            scrollCount = 10,
            updatedAt = 0L
        )

        val recentArray = ScrollAnalyticsAggregator.aggregateHourlyArray(
            buckets = buckets + olderBucket,
            sinceDate = "2026-11-25"
        )
        assertEquals(2, recentArray[14])
        assertEquals(1, recentArray[21])
        assertEquals(0, recentArray[9])

        val fullArray = ScrollAnalyticsAggregator.aggregateHourlyArray(
            buckets = buckets + olderBucket,
            sinceDate = "2026-11-01"
        )
        assertEquals(12, fullArray[14])
    }

    @Test
    fun `effectiveTotalCount never drops below zero and migration 1 to 2 is registered`() {
        val negativeAdjusted = DailyScrollInteractionEntity(
            date = "2026-11-29",
            appPackage = "com.facebook.katana",
            platform = "FACEBOOK",
            feedType = "REELS",
            scrollInteractionCount = 2,
            manualAdjustmentDelta = -5
        )
        assertEquals(0, negativeAdjusted.effectiveTotalCount)
        assertTrue(ScrollMeterDatabase.MIGRATIONS.any { it.startVersion == 1 && it.endVersion == 2 })
    }
}
