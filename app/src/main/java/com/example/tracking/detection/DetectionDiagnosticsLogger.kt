package com.example.tracking.detection

import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DiagnosticLogEntry
import com.example.domain.model.DiagnosticSnapshot
import com.example.domain.model.ScreenClassification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Local bounded diagnostics ring buffer.
 * Stores ONLY structural detection metadata (package, detector name, event type, confidence, dedup status).
 * Never captures or displays private text, usernames, captions, or messages.
 */
class DetectionDiagnosticsLogger(
    private val maxEntries: Int = 80
) {
    private val idCounter = AtomicLong(1L)
    private val _snapshot = MutableStateFlow(DiagnosticSnapshot())
    val snapshot: StateFlow<DiagnosticSnapshot> = _snapshot.asStateFlow()

    fun setServiceConnected(connected: Boolean) {
        _snapshot.update {
            it.copy(
                serviceConnected = connected,
                detectorStatus = if (connected) "Active & listening (scoped packages)" else "Accessibility service inactive"
            )
        }
    }

    fun recordEvent(
        packageName: String,
        detectorName: String,
        screenClassification: ScreenClassification,
        inShortVideoFeed: Boolean,
        eventTypeName: String,
        transitionDetected: Boolean,
        transitionSummary: String,
        countIncremented: Boolean,
        confidence: ConfidenceLevel,
        deduplicationStatus: String,
        detailNote: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        val entry = DiagnosticLogEntry(
            id = idCounter.getAndIncrement(),
            timestampMillis = timestampMillis,
            packageName = packageName,
            detectorName = detectorName,
            screenClassification = screenClassification,
            eventTypeName = eventTypeName,
            transitionDetected = transitionDetected,
            countIncremented = countIncremented,
            confidence = confidence,
            deduplicationStatus = deduplicationStatus,
            detailNote = detailNote
        )

        _snapshot.update { current ->
            val updatedLogs = (listOf(entry) + current.recentLogs).take(maxEntries)
            current.copy(
                foregroundPackage = packageName,
                activeDetector = detectorName,
                detectedScreen = screenClassification,
                inShortVideoFeed = inShortVideoFeed,
                lastEventType = eventTypeName,
                lastTransitionSummary = transitionSummary,
                lastCountIncrementMillis = if (countIncremented) timestampMillis else current.lastCountIncrementMillis,
                lastConfidence = confidence,
                lastDeduplicationResult = deduplicationStatus,
                detectorStatus = if (inShortVideoFeed) "Tracking ${screenClassification.label}" else "Standby (${screenClassification.label})",
                recentLogs = updatedLogs
            )
        }
    }

    fun clearLogs() {
        _snapshot.update { it.copy(recentLogs = emptyList(), lastTransitionSummary = "Cleared") }
    }
}
