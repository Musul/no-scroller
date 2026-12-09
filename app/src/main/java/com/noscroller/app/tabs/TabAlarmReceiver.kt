package com.noscroller.app.tabs

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Enforces the daily budget while a browser tab is open.
 *
 * Both alarms funnel into [TabSession.refresh], which derives the elapsed time
 * from the stored start instant, so nothing is lost if the process was killed.
 */
class TabAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        TabSession.refresh(context.applicationContext)
    }
}
