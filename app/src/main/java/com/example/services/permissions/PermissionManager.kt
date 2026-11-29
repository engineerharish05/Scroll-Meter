package com.example.services.permissions

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.domain.model.PermissionStatusSnapshot
import com.example.tracking.accessibility.ScrollMeterAccessibilityService

class PermissionManager(private val context: Context) {

    fun getStatusSnapshot(): PermissionStatusSnapshot {
        val running = isAccessibilityServiceRunning()
        return PermissionStatusSnapshot(
            accessibilityEnabled = running || isAccessibilityServiceEnabled(),
            accessibilityServiceRunning = running,
            usageAccessGranted = isUsageStatsGranted(),
            overlayGranted = canDrawOverlays(),
            notificationsGranted = areNotificationsGranted()
        )
    }

    fun isAccessibilityServiceRunning(): Boolean {
        return ScrollMeterAccessibilityService.activeInstance != null
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        if (isAccessibilityServiceRunning()) return true

        // 1. Query AccessibilityManager directly (reliable across OEMs and short/full class paths)
        val accessibilityManager =
            context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val expectedClass = ScrollMeterAccessibilityService::class.java.name
        val enabledViaManager = runCatching {
            accessibilityManager
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { info ->
                    val serviceInfo = info.resolveInfo?.serviceInfo
                    serviceInfo != null &&
                        serviceInfo.packageName == context.packageName &&
                        (serviceInfo.name == expectedClass ||
                            serviceInfo.name.endsWith(".ScrollMeterAccessibilityService"))
                } == true
        }.getOrDefault(false)
        if (enabledViaManager) return true

        // 2. Fallback to Settings.Secure (handles both flattened and short component formats)
        val accessibilityOn = runCatching {
            Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        }.getOrDefault(0)
        if (accessibilityOn != 1) return false

        val component = ComponentName(context, ScrollMeterAccessibilityService::class.java)
        val fullFlat = component.flattenToString()
        val shortFlat = component.flattenToShortString()
        val enabledServices = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull().orEmpty()
        return enabledServices.split(':').any { entry ->
            entry.equals(fullFlat, ignoreCase = true) ||
                entry.equals(shortFlat, ignoreCase = true) ||
                (entry.startsWith("${context.packageName}/") &&
                    entry.endsWith("ScrollMeterAccessibilityService"))
        }
    }

    fun isUsageStatsGranted(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun canDrawOverlays(): Boolean {
        return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    fun areNotificationsGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
