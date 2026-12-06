package com.rishinnovations.scrollmeter.service

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

object ServiceState {
    /** True while Android has the service connected to this process. */
    @Volatile var connected = false

    fun switchedOn(context: Context): Boolean {
        val me = ComponentName(context, ReelService::class.java)
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabled.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}
