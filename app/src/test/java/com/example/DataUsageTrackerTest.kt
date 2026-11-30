package com.example

import com.example.data.database.ScrollMeterDatabase
import com.example.data.database.entity.DailySummaryEntity
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.VideoQualityPreset
import com.example.tracking.network.DataUsageFormatter
import com.example.tracking.network.ShortVideoDataUsageCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataUsageTrackerTest {

    @Test
    fun formatterFormatsBytesIntoReadableUnits() {
        assertEquals("0 MB", DataUsageFormatter.format(0L))
        assertEquals("0MB", DataUsageFormatter.formatCompact(0L))

        assertEquals("512 KB", DataUsageFormatter.format(512L * 1024L))
        assertEquals("512KB", DataUsageFormatter.formatCompact(512L * 1024L))

        val mb34 = (3.4 * ShortVideoDataUsageCalculator.BYTES_PER_MB).toLong()
        assertEquals("3.4 MB", DataUsageFormatter.format(mb34))
        assertEquals("3.4MB", DataUsageFormatter.formatCompact(mb34))

        val mb142 = 142L * ShortVideoDataUsageCalculator.BYTES_PER_MB
        assertEquals("142 MB", DataUsageFormatter.format(mb142))
        assertEquals("142MB", DataUsageFormatter.formatCompact(mb142))

        val gb15 = (1.5 * 1024.0 * ShortVideoDataUsageCalculator.BYTES_PER_MB).toLong()
        assertEquals("1.50 GB", DataUsageFormatter.format(gb15))
        assertEquals("1.5GB", DataUsageFormatter.formatCompact(gb15))
    }

    @Test
    fun platformAndQualityPresetsScaleEstimatesAsExpected() {
        val igSaver = ShortVideoDataUsageCalculator.estimateBytesPerVideo(
            ShortVideoPlatform.INSTAGRAM,
            VideoQualityPreset.DATA_SAVER
        )
        val igStd = ShortVideoDataUsageCalculator.estimateBytesPerVideo(
            ShortVideoPlatform.INSTAGRAM,
            VideoQualityPreset.STANDARD
        )
        val igHd = ShortVideoDataUsageCalculator.estimateBytesPerVideo(
            ShortVideoPlatform.INSTAGRAM,
            VideoQualityPreset.HIGH_HD
        )
        val ytStd = ShortVideoDataUsageCalculator.estimateBytesPerVideo(
            ShortVideoPlatform.YOUTUBE,
            VideoQualityPreset.STANDARD
        )
        val fbStd = ShortVideoDataUsageCalculator.estimateBytesPerVideo(
            ShortVideoPlatform.FACEBOOK,
            VideoQualityPreset.STANDARD
        )

        assertTrue(igSaver < igStd)
        assertTrue(igStd < igHd)
        assertTrue(ytStd > igStd)
        assertTrue(igStd > fbStd)
    }

    @Test
    fun resolveEventMeasurementPrefersOsDeltaAndClampsOutliers() {
        val normalDelta = 4_200_000L
        val measured = ShortVideoDataUsageCalculator.resolveEventMeasurement(
            osDeltaBytes = normalDelta,
            platform = ShortVideoPlatform.INSTAGRAM,
            preset = VideoQualityPreset.STANDARD,
            transportLabel = "Wi-Fi",
            isSimulated = false
        )
        assertTrue(measured.isOsMeasured)
        assertEquals(normalDelta, measured.bytes)
        assertEquals("Wi-Fi", measured.transportLabel)

        val hugeSpike = 200L * ShortVideoDataUsageCalculator.BYTES_PER_MB
        val clamped = ShortVideoDataUsageCalculator.resolveEventMeasurement(
            osDeltaBytes = hugeSpike,
            platform = ShortVideoPlatform.YOUTUBE,
            preset = VideoQualityPreset.STANDARD,
            transportLabel = "Mobile",
            isSimulated = false
        )
        assertTrue(clamped.isOsMeasured)
        assertEquals(ShortVideoDataUsageCalculator.MAX_SINGLE_CLIP_OS_BYTES, clamped.bytes)

        val fallback = ShortVideoDataUsageCalculator.resolveEventMeasurement(
            osDeltaBytes = null,
            platform = ShortVideoPlatform.FACEBOOK,
            preset = VideoQualityPreset.DATA_SAVER,
            transportLabel = "Wi-Fi",
            isSimulated = false
        )
        assertFalse(fallback.isOsMeasured)
        assertEquals(
            ShortVideoDataUsageCalculator.estimateBytesPerVideo(
                ShortVideoPlatform.FACEBOOK,
                VideoQualityPreset.DATA_SAVER
            ),
            fallback.bytes
        )
    }

    @Test
    fun resolveSummaryBytesUsesPersistedValuesOrCalibratedFallback() {
        val persistedSummary = DailySummaryEntity(
            date = "2026-11-29",
            instagramCount = 5,
            youtubeCount = 5,
            facebookCount = 0,
            totalVideos = 10,
            totalDataBytes = 40_000_000L,
            instagramDataBytes = 18_000_000L,
            youtubeDataBytes = 22_000_000L,
            facebookDataBytes = 0L,
            hasOsMeasuredData = true
        )
        assertEquals(
            40_000_000L,
            ShortVideoDataUsageCalculator.resolveSummaryTotalBytes(persistedSummary, VideoQualityPreset.STANDARD)
        )
        assertEquals(
            22_000_000L,
            ShortVideoDataUsageCalculator.resolveSummaryPlatformBytes(
                persistedSummary,
                ShortVideoPlatform.YOUTUBE,
                VideoQualityPreset.STANDARD
            )
        )

        val legacySummary = DailySummaryEntity(
            date = "2026-11-28",
            instagramCount = 10,
            youtubeCount = 0,
            facebookCount = 0,
            totalVideos = 10,
            totalDataBytes = 0L
        )
        val expectedLegacy = 10L * ShortVideoDataUsageCalculator.estimateBytesPerVideo(
            ShortVideoPlatform.INSTAGRAM,
            VideoQualityPreset.STANDARD
        )
        assertEquals(
            expectedLegacy,
            ShortVideoDataUsageCalculator.resolveSummaryTotalBytes(legacySummary, VideoQualityPreset.STANDARD)
        )
    }

    @Test
    fun databaseRegistersMigration3To4() {
        assertTrue(ScrollMeterDatabase.MIGRATIONS.contains(ScrollMeterDatabase.MIGRATION_3_4))
        assertEquals(3, ScrollMeterDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, ScrollMeterDatabase.MIGRATION_3_4.endVersion)
    }
}
