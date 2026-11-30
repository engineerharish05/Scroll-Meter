package com.example.tracking.network

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.database.entity.DailySummaryEntity
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.VideoQualityPreset
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToLong

data class DataUsageMeasurement(
    val bytes: Long,
    val isOsMeasured: Boolean,
    val transportLabel: String
)

/**
 * Pure formatting helpers for human-readable internet consumption alongside scroll counts.
 */
object DataUsageFormatter {
    private const val KB = 1024.0
    private const val MB = 1024.0 * 1024.0
    private const val GB = 1024.0 * 1024.0 * 1024.0

    fun format(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe == 0L -> "0 MB"
            safe < MB -> String.format(Locale.US, "%.0f KB", (safe / KB).coerceAtLeast(1.0))
            safe < GB -> {
                val mb = safe / MB
                if (mb >= 100.0) String.format(Locale.US, "%.0f MB", mb)
                else String.format(Locale.US, "%.1f MB", mb)
            }
            else -> String.format(Locale.US, "%.2f GB", safe / GB)
        }
    }

    fun formatCompact(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe == 0L -> "0MB"
            safe < MB -> String.format(Locale.US, "%.0fKB", (safe / KB).coerceAtLeast(1.0))
            safe < GB -> {
                val mb = safe / MB
                if (mb >= 10.0) String.format(Locale.US, "%.0fMB", mb)
                else String.format(Locale.US, "%.1fMB", mb)
            }
            else -> String.format(Locale.US, "%.1fGB", safe / GB)
        }
    }
}

/**
 * Pure, testable calculator for short-video internet consumption.
 * Combines real Android OS NetworkStatsManager UID byte deltas (when available) with
 * platform-calibrated short-video bitrate fallbacks when Usage Access is disabled or OS buckets lag.
 */
object ShortVideoDataUsageCalculator {
    const val BYTES_PER_MB = 1_048_576L
    const val MAX_SINGLE_CLIP_OS_BYTES = 45L * BYTES_PER_MB // guard against stale OS bucket spikes

    private fun platformMultiplier(platform: ShortVideoPlatform): Float = when (platform) {
        ShortVideoPlatform.YOUTUBE -> 1.12f   // YouTube Shorts often preloads 1080p VP9/AV1
        ShortVideoPlatform.INSTAGRAM -> 1.00f // Instagram Reels baseline
        ShortVideoPlatform.FACEBOOK -> 0.90f  // Facebook Reels slightly heavier compression
    }

    fun estimateBytesPerVideo(
        platform: ShortVideoPlatform,
        preset: VideoQualityPreset
    ): Long {
        val mb = preset.avgMbPerClip * platformMultiplier(platform)
        return (mb * BYTES_PER_MB).roundToLong().coerceAtLeast(256L * 1024L)
    }

    fun resolveEventMeasurement(
        osDeltaBytes: Long?,
        platform: ShortVideoPlatform,
        preset: VideoQualityPreset,
        transportLabel: String,
        isSimulated: Boolean
    ): DataUsageMeasurement {
        if (!isSimulated && osDeltaBytes != null && osDeltaBytes > 0L) {
            val clamped = osDeltaBytes.coerceAtMost(MAX_SINGLE_CLIP_OS_BYTES)
            return DataUsageMeasurement(
                bytes = clamped,
                isOsMeasured = true,
                transportLabel = transportLabel
            )
        }
        return DataUsageMeasurement(
            bytes = estimateBytesPerVideo(platform, preset),
            isOsMeasured = false,
            transportLabel = transportLabel
        )
    }

    /**
     * Resolves total internet bytes for a DailySummaryEntity.
     * Uses persisted Room bytes when recorded; falls back to calibrated estimate for older rows
     * recorded prior to enabling the optional internet meter.
     */
    fun resolveSummaryTotalBytes(
        summary: DailySummaryEntity?,
        preset: VideoQualityPreset
    ): Long {
        if (summary == null || summary.totalVideos <= 0) return 0L
        if (summary.totalDataBytes > 0L) return summary.totalDataBytes
        return (summary.instagramCount * estimateBytesPerVideo(ShortVideoPlatform.INSTAGRAM, preset)) +
            (summary.youtubeCount * estimateBytesPerVideo(ShortVideoPlatform.YOUTUBE, preset)) +
            (summary.facebookCount * estimateBytesPerVideo(ShortVideoPlatform.FACEBOOK, preset))
    }

    fun resolveSummaryPlatformBytes(
        summary: DailySummaryEntity?,
        platform: ShortVideoPlatform,
        preset: VideoQualityPreset
    ): Long {
        if (summary == null) return 0L
        val persisted = when (platform) {
            ShortVideoPlatform.INSTAGRAM -> summary.instagramDataBytes
            ShortVideoPlatform.YOUTUBE -> summary.youtubeDataBytes
            ShortVideoPlatform.FACEBOOK -> summary.facebookDataBytes
        }
        if (persisted > 0L) return persisted
        val count = when (platform) {
            ShortVideoPlatform.INSTAGRAM -> summary.instagramCount
            ShortVideoPlatform.YOUTUBE -> summary.youtubeCount
            ShortVideoPlatform.FACEBOOK -> summary.facebookCount
        }
        return count.coerceAtLeast(0) * estimateBytesPerVideo(platform, preset)
    }
}

/**
 * Android runtime internet consumption tracker scoped strictly to active Reels/Shorts windows.
 * Uses Android's NetworkStatsManager.queryDetailsForUid (requires Usage Access, zero READ_PHONE_STATE)
 * to measure actual Wi-Fi + Mobile data consumed by the foreground app's UID while watching short videos,
 * falling back cleanly to calibrated bitrate estimation when Usage Access is not granted.
 */
class ShortVideoDataUsageTracker(
    private val context: Context
) {
    private val lastSampleTimestampByPkg = ConcurrentHashMap<String, Long>()
    private val lastCumulativeUidBytesByPkg = ConcurrentHashMap<String, Long>()

    fun measureTransitionBytes(
        appPackage: String,
        platform: ShortVideoPlatform,
        timestampMillis: Long,
        qualityPreset: VideoQualityPreset,
        isSimulated: Boolean
    ): DataUsageMeasurement {
        val transport = currentTransportLabel()
        if (isSimulated) {
            return ShortVideoDataUsageCalculator.resolveEventMeasurement(
                osDeltaBytes = null,
                platform = platform,
                preset = qualityPreset,
                transportLabel = transport,
                isSimulated = true
            )
        }

        val osDelta = sampleUidDeltaBytes(appPackage, timestampMillis)
        return ShortVideoDataUsageCalculator.resolveEventMeasurement(
            osDeltaBytes = osDelta,
            platform = platform,
            preset = qualityPreset,
            transportLabel = transport,
            isSimulated = false
        )
    }

    fun resetPackageWindow(appPackage: String? = null) {
        if (appPackage == null) {
            lastSampleTimestampByPkg.clear()
            lastCumulativeUidBytesByPkg.clear()
        } else {
            lastSampleTimestampByPkg.remove(appPackage)
            lastCumulativeUidBytesByPkg.remove(appPackage)
        }
    }

    @Suppress("DEPRECATION")
    private fun sampleUidDeltaBytes(appPackage: String, nowMillis: Long): Long? {
        val networkStatsManager = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return null

        val uid = runCatching {
            context.packageManager.getApplicationInfo(appPackage, 0).uid
        }.getOrNull() ?: return null

        val previousTs = lastSampleTimestampByPkg.put(appPackage, nowMillis)
        // Query a rolling 60-minute window ending now and compute delta from previous cumulative read,
        // or direct window delta if previous timestamp is recent (within 90s).
        val windowStart = if (previousTs != null && (nowMillis - previousTs) in 500L..90_000L) {
            previousTs
        } else {
            nowMillis - 30_000L
        }

        val wifiBytes = queryUidBytesForType(
            manager = networkStatsManager,
            networkType = ConnectivityManager.TYPE_WIFI,
            startMillis = windowStart,
            endMillis = nowMillis,
            uid = uid
        )
        val mobileBytes = queryUidBytesForType(
            manager = networkStatsManager,
            networkType = ConnectivityManager.TYPE_MOBILE,
            startMillis = windowStart,
            endMillis = nowMillis,
            uid = uid
        )

        val totalWindowBytes = (wifiBytes ?: 0L) + (mobileBytes ?: 0L)
        if (wifiBytes == null && mobileBytes == null) {
            return null
        }

        if (previousTs != null && (nowMillis - previousTs) in 500L..90_000L) {
            return totalWindowBytes.takeIf { it > 0L }
        }

        val prevCum = lastCumulativeUidBytesByPkg.put(appPackage, totalWindowBytes)
        return if (prevCum != null && totalWindowBytes > prevCum) {
            totalWindowBytes - prevCum
        } else {
            totalWindowBytes.takeIf { it > 0L }
        }
    }

    private fun queryUidBytesForType(
        manager: NetworkStatsManager,
        networkType: Int,
        startMillis: Long,
        endMillis: Long,
        uid: Int
    ): Long? {
        return runCatching {
            val stats = manager.queryDetailsForUid(networkType, null, startMillis, endMillis, uid)
                ?: return null
            var total = 0L
            val bucket = NetworkStats.Bucket()
            stats.use {
                while (it.hasNextBucket()) {
                    it.getNextBucket(bucket)
                    total += bucket.rxBytes + bucket.txBytes
                }
            }
            total
        }.getOrNull()
    }

    private fun currentTransportLabel(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Network"
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
            ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Network"
        }
    }
}
