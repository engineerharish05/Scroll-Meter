package com.example.tracking.detection

import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.DiagnosticLogEntry
import com.example.domain.model.DiagnosticSnapshot
import com.example.domain.model.ScreenClassification
import com.example.domain.model.TransitionMachineState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Local bounded diagnostics ring buffer.
 * Stores ONLY structural detection metadata (package, detector name, event type, classification,
 * confidence, state machine state, reason code, dedup status).
 * Never captures or displays private text, usernames, captions, comments, or messages.
 */
class DetectionDiagnosticsLogger(
    private val maxEntries: Int = 80
) {
    private val idCounter = AtomicLong(1L)
    private val loggingEnabled = AtomicBoolean(true)
    private val _snapshot = MutableStateFlow(DiagnosticSnapshot())
    val snapshot: StateFlow<DiagnosticSnapshot> = _snapshot.asStateFlow()

    fun setLoggingEnabled(enabled: Boolean) {
        loggingEnabled.set(enabled)
    }

    fun isLoggingEnabled(): Boolean = loggingEnabled.get()

    fun setServiceConnected(connected: Boolean) {
        _snapshot.update {
            it.copy(
                serviceConnected = connected,
                stateMachineState = if (connected) {
                    TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART
                } else {
                    TransitionMachineState.OUTSIDE_FEED
                },
                detectorStatus = if (connected) {
                    "Active & listening (scoped social packages)"
                } else {
                    "Accessibility service inactive"
                }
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
        timestampMillis: Long = System.currentTimeMillis(),
        reasonCode: DecisionReasonCode = DecisionReasonCode.UNCERTAIN_FEED,
        stateMachineState: TransitionMachineState = TransitionMachineState.OUTSIDE_FEED
    ) {
        val safeNote = sanitizeNote(detailNote)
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
            detailNote = safeNote,
            reasonCode = reasonCode,
            stateMachineState = stateMachineState
        )

        _snapshot.update { current ->
            val updatedLogs = if (loggingEnabled.get()) {
                (listOf(entry) + current.recentLogs).take(maxEntries)
            } else {
                current.recentLogs
            }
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
                lastReasonCode = reasonCode,
                stateMachineState = stateMachineState,
                detectorStatus = if (inShortVideoFeed) {
                    "Confirmed: ${screenClassification.label} [${stateMachineState.label}]"
                } else {
                    "Standby (${screenClassification.label} • ${reasonCode.label})"
                },
                recentLogs = updatedLogs
            )
        }
    }

    /**
     * Generates a strictly local, privacy-safe plain-text debug report containing ONLY structural
     * diagnostic metadata (reason codes, states, event types) — zero user content.
     */
    fun exportSanitizedReport(): String {
        val snap = _snapshot.value
        val sb = StringBuilder()
        sb.appendLine("ScrollMeter Local Privacy-Safe Diagnostics Report")
        sb.appendLine("Service Connected: ${snap.serviceConnected}")
        sb.appendLine("Foreground Package: ${snap.foregroundPackage}")
        sb.appendLine("Active Detector: ${snap.activeDetector}")
        sb.appendLine("Screen Classification: ${snap.detectedScreen.label}")
        sb.appendLine("State Machine: ${snap.stateMachineState.name}")
        sb.appendLine("Last Reason Code: ${snap.lastReasonCode.name}")
        sb.appendLine("Last Confidence: ${snap.lastConfidence.label}")
        sb.appendLine("Entries (${snap.recentLogs.size}):")
        snap.recentLogs.forEach { e ->
            sb.appendLine(
                "[${e.timestampMillis}] pkg=${e.packageName} det=${e.detectorName} " +
                    "ev=${e.eventTypeName} cls=${e.screenClassification.name} " +
                    "state=${e.stateMachineState.name} reason=${e.reasonCode.name} " +
                    "conf=${e.confidence.name} counted=${e.countIncremented} " +
                    "dedup=${e.deduplicationStatus}"
            )
        }
        return sb.toString()
    }

    fun clearLogs() {
        _snapshot.update { it.copy(recentLogs = emptyList(), lastTransitionSummary = "Cleared") }
    }

    private fun sanitizeNote(raw: String): String {
        // Keep diagnostic notes concise and single-line, preventing oversized dumps
        return raw.replace('\n', ' ').replace('\r', ' ').take(180)
    }
}
