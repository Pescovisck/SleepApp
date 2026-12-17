package com.sleepapp.rhythm.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Resumes tracking after a restart or an app update; the service stops itself if onboarding is not done. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            NightMonitorService.start(context)
        }
    }
}
