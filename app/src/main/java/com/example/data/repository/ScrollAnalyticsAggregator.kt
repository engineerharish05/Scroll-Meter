package com.example.data.repository

import com.example.data.database.entity.DailyScrollInteractionEntity
import com.example.data.database.entity.HourlyScrollBucketEntity
import com.example.data.database.entity.SessionEntity
import com.example.data.database.entity.VideoEventEntity
import com.example.utils.DateTimeUtils
import java.util.TimeZone

/**
 * Pure aggregation functions transforming raw local VideoEventEntity & SessionEntity rows
 * into normalized DailyScrollInteractionEntity and HourlyScrollBucketEntity analytics rows.
 */
object ScrollAnalyticsAggregator {

    fun buildDailyInteractions(
        dayKey: String,
        events: List<VideoEventEntity>,
        sessions: List<SessionEntity>,
        estimatedSecondsPerVideo: Long,
        nowMillis: Long
    ): List<DailyScrollInteractionEntity> {
        if (events.isEmpty()) return emptyList()

        val sessionsByPlatformFeed = sessions.groupBy { it.platform to it.feedType }

        return events
            .groupBy { it.platform to it.feedType }
            .map { (key, groupEvents) ->
                val (platform, feedType) = key
                val autoCount = groupEvents.count { !it.isManualCorrection }
                val manualDelta = groupEvents
                    .filter { it.isManualCorrection }
                    .sumOf { it.correctionValue }
                val effective = (autoCount + manualDelta).coerceAtLeast(0)
                val matchingSessions = sessionsByPlatformFeed[key].orEmpty()
                val firstAt = groupEvents.minOfOrNull { it.timestamp } ?: nowMillis
                val lastAt = groupEvents.maxOfOrNull { it.timestamp } ?: nowMillis

                DailyScrollInteractionEntity(
                    date = dayKey,
                    appPackage = groupEvents.first().appPackage,
                    platform = platform,
                    feedType = feedType,
                    scrollInteractionCount = autoCount,
                    manualAdjustmentDelta = manualDelta,
                    sessionCount = matchingSessions.size,
                    estimatedSeconds = effective * estimatedSecondsPerVideo,
                    firstInteractionAt = firstAt,
                    lastInteractionAt = lastAt,
                    updatedAt = nowMillis
                )
            }
            .sortedBy { it.platform }
    }

    fun buildHourlyBuckets(
        events: List<VideoEventEntity>,
        timeZone: TimeZone,
        nowMillis: Long
    ): List<HourlyScrollBucketEntity> {
        return events
            .filter { !it.isManualCorrection }
            .groupBy { ev ->
                Triple(ev.dayKey, DateTimeUtils.hourOfDay(ev.timestamp, timeZone), ev.platform)
            }
            .map { (key, group) ->
                HourlyScrollBucketEntity(
                    date = key.first,
                    hourOfDay = key.second.coerceIn(0, 23),
                    platform = key.third,
                    scrollCount = group.size,
                    updatedAt = nowMillis
                )
            }
            .sortedWith(compareBy({ it.date }, { it.hourOfDay }, { it.platform }))
    }

    fun aggregateHourlyArray(
        buckets: List<HourlyScrollBucketEntity>,
        sinceDate: String
    ): IntArray {
        val result = IntArray(24)
        for (bucket in buckets) {
            if (bucket.date >= sinceDate && bucket.hourOfDay in 0..23) {
                result[bucket.hourOfDay] += bucket.scrollCount.coerceAtLeast(0)
            }
        }
        return result
    }
}
