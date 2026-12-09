package com.noscroller.app.tabs

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.noscroller.app.MainActivity
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.ui.formatClock
import com.noscroller.app.util.networkLabel

/**
 * Notifications for a browser tab opened from No-Scroller.
 *
 * The countdown notification is the foreground-service notification, so it only
 * appears when the user granted POST_NOTIFICATIONS on Android 13+. The limit
 * alert uses its own high-importance channel.
 */
object TabNotifications {
    const val TIMER_CHANNEL = "noscroller_timer"
    const val LIMIT_CHANNEL = "noscroller_limit"
    const val TIMER_ID = 4101
    const val LIMIT_ID = 4102

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val timer = NotificationChannel(
            TIMER_CHANNEL,
            context.getString(R.string.notif_channel_timer),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { setShowBadge(false) }
        manager.createNotificationChannel(timer)
        val limit = NotificationChannel(
            LIMIT_CHANNEL,
            context.getString(R.string.notif_channel_limit),
            NotificationManager.IMPORTANCE_HIGH,
        )
        manager.createNotificationChannel(limit)
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun countdown(context: Context, network: SocialNetwork, remainingMillis: Long): Notification =
        NotificationCompat.Builder(context, TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(
                context.getString(R.string.notif_timer_title, networkLabel(context, network)),
            )
            .setContentText(
                context.getString(R.string.notif_timer_body, formatClock(remainingMillis)),
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent(context))
            .build()

    fun updateTimer(context: Context, network: SocialNetwork, remainingMillis: Long) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.notify(TIMER_ID, countdown(context, network, remainingMillis))
        }
    }

    fun showLimit(context: Context, network: SocialNetwork) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(context, LIMIT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(
                context.getString(R.string.notif_limit_title, networkLabel(context, network)),
            )
            .setContentText(context.getString(R.string.notif_limit_body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent(context))
            .build()
        runCatching { manager.notify(LIMIT_ID, notification) }
    }

    fun cancelAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(TIMER_ID) }
        runCatching { manager.cancel(LIMIT_ID) }
    }
}
