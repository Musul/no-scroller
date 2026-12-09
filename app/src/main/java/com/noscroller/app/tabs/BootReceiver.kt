package com.noscroller.app.tabs

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A reboot empties the alarm queue and invalidates the monotonic clock, so a
 * tab session cannot survive one. Clear it instead of charging the user for
 * time they did not spend.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            TabSession.abandon(context.applicationContext)
        }
    }
}
