package com.noscroller.app.tabs

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * Two alarms per browser tab:
 *
 * - a precise one at the moment the budget runs out, which enforces the limit;
 * - a repeating one that refreshes the remaining-time notification.
 *
 * The limit alarm uses [AlarmManager.setAlarmClock]. It is the only API that is
 * guaranteed to fire at an exact time on every Android version: plain exact
 * alarms depend on the "Alarms & reminders" appop, and when that is missing the
 * system silently turns them into inexact alarms with a multi-minute window.
 * A tab that stays open past the limit is exactly the case that cannot afford
 * that delay. The cost is the small alarm icon in the status bar while the tab
 * is open, which is a fair trade for a hard limit.
 */
object TabAlarms {
    const val ACTION_LIMIT = "com.noscroller.app.tabs.LIMIT"
    const val ACTION_TICK = "com.noscroller.app.tabs.TICK"

    private const val LIMIT_REQUEST = 4101
    private const val TICK_REQUEST = 4102
    private const val TICK_INTERVAL_MS = 60_000L

    private fun alarmManager(context: Context): AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private fun pending(context: Context, action: String, request: Int): PendingIntent {
        val intent = Intent(context, TabAlarmReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            request,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, startElapsed: Long, remainingMillis: Long) {
        val manager = alarmManager(context) ?: return
        val limitElapsed = startElapsed + remainingMillis.coerceAtLeast(0L)
        val limitIntent = pending(context, ACTION_LIMIT, LIMIT_REQUEST)

        // AlarmClockInfo works in wall-clock time, so convert from elapsed time.
        val millisFromNow = (limitElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        val wallAt = System.currentTimeMillis() + millisFromNow
        val showIntent = PendingIntent.getActivity(
            context,
            4103,
            Intent(context, com.noscroller.app.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val scheduled = runCatching {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(wallAt, showIntent), limitIntent)
        }.isSuccess
        if (!scheduled) {
            runCatching {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    limitElapsed,
                    limitIntent,
                )
            }
        }

        runCatching {
            manager.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                startElapsed + TICK_INTERVAL_MS,
                TICK_INTERVAL_MS,
                pending(context, ACTION_TICK, TICK_REQUEST),
            )
        }
    }

    fun cancel(context: Context) {
        val manager = alarmManager(context) ?: return
        runCatching { manager.cancel(pending(context, ACTION_LIMIT, LIMIT_REQUEST)) }
        runCatching { manager.cancel(pending(context, ACTION_TICK, TICK_REQUEST)) }
    }
}
