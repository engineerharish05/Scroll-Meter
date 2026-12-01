package com.example.services.recovery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ScrollMeterApp
import com.example.services.overlay.FloatingCounterService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles honest recovery after device restart or app update:
 * - Completes expired detox sessions instead of freezing them.
 * - Restores user-enabled floating overlay if overlay permission is still granted.
 * - Bounds async broadcast work with a strict timeout so goAsync() always finishes cleanly.
 */
class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    val app = context.applicationContext as? ScrollMeterApp ?: return@withTimeoutOrNull
                    val container = app.container
                    val activeDetox = container.repository.getActiveDetox()
                    val now = System.currentTimeMillis()
                    if (activeDetox != null && activeDetox.isActive && now >= activeDetox.endTime) {
                        container.endDetoxUseCase(
                            reason = "Completed while device was restarted",
                            forceCompleted = true
                        )
                    }
                    val settings = container.repository.settingsFlow.first()
                    if (settings.overlayEnabled && container.permissionManager.canDrawOverlays()) {
                        FloatingCounterService.start(context.applicationContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
