package com.noscroller.app.tabs

import android.content.Context
import android.os.SystemClock
import com.noscroller.app.data.AppRepository
import com.noscroller.app.data.SocialNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * State of the browser tab No-Scroller opened.
 *
 * The tab lives in the user's browser, so No-Scroller cannot close it. What it
 * can do is count the time the tab stays open, notify, cover it with an overlay
 * when the budget runs out, and refuse to open anything else.
 *
 * The state lives in SharedPreferences and is enforced by alarms, not by a
 * long-running service: a background service of an idle app is killed by the
 * system after about a minute, which would silently stop the counter. Alarms
 * survive that, and the elapsed time is always derived from the stored start
 * instant, so a killed process loses nothing.
 */
object TabSession {
    private const val PREFS = "noscroller_tab"
    private const val KEY_ACTIVE = "active"
    private const val KEY_NETWORK = "network"
    private const val KEY_START = "start_elapsed"
    private const val KEY_USED = "used_at_start"
    private const val KEY_BUDGET = "budget"
    private const val KEY_HARD = "hard"
    private const val KEY_NOTIFY = "notify"
    private const val KEY_OVERLAY = "overlay"
    private const val KEY_EXHAUSTED = "exhausted"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun start(
        context: Context,
        network: SocialNetwork,
        startElapsed: Long,
        usedAtStartMillis: Long,
        budgetMillis: Long,
        hardLimits: Boolean,
        notifications: Boolean,
        overlay: Boolean,
    ) {
        prefs(context).edit()
            .putBoolean(KEY_ACTIVE, true)
            .putString(KEY_NETWORK, network.key)
            .putLong(KEY_START, startElapsed)
            .putLong(KEY_USED, usedAtStartMillis)
            .putLong(KEY_BUDGET, budgetMillis)
            .putBoolean(KEY_HARD, hardLimits)
            .putBoolean(KEY_NOTIFY, notifications)
            .putBoolean(KEY_OVERLAY, overlay)
            .putBoolean(KEY_EXHAUSTED, false)
            .apply()

        val remaining = (budgetMillis - usedAtStartMillis).coerceAtLeast(0L)
        TabAlarms.schedule(context, startElapsed, remaining)
        if (notifications) {
            TabNotifications.updateTimer(context, network, remaining)
        }
    }

    /**
     * Ends the session: derives the elapsed time from the stored start instant,
     * persists it, clears the state and drops the overlay.
     */
    fun end(context: Context) {
        val store = prefs(context)
        if (!store.getBoolean(KEY_ACTIVE, false)) {
            BlockOverlay.hide(context)
            TabNotifications.cancelAll(context)
            TabAlarms.cancel(context)
            return
        }
        val network = SocialNetwork.fromKey(store.getString(KEY_NETWORK, null))
        val start = store.getLong(KEY_START, 0L)
        val usedAtStart = store.getLong(KEY_USED, 0L)
        val budget = store.getLong(KEY_BUDGET, 0L)
        val exhausted = store.getBoolean(KEY_EXHAUSTED, false)
        val now = SystemClock.elapsedRealtime()
        if (now < start) {
            // The monotonic clock reset (the device rebooted): there is no tab
            // to charge for any more.
            abandon(context)
            return
        }
        val elapsed = (now - start).coerceAtLeast(0L)
        val used = (usedAtStart + elapsed).coerceAtMost(budget)

        store.edit().clear().apply()
        TabAlarms.cancel(context)
        BlockOverlay.hide(context)
        TabNotifications.cancelAll(context)

        if (network != null && !exhausted) {
            persist(context, network, used)
        }
    }

    /** Clears an abandoned session without charging it. */
    fun abandon(context: Context) {
        prefs(context).edit().clear().apply()
        TabAlarms.cancel(context)
        BlockOverlay.hide(context)
        TabNotifications.cancelAll(context)
    }

    /**
     * Called by the alarm receiver. Enforces the limit when the budget is spent
     * and keeps the countdown notification fresh.
     */
    fun refresh(context: Context) {
        val store = prefs(context)
        if (!store.getBoolean(KEY_ACTIVE, false)) return
        val network = SocialNetwork.fromKey(store.getString(KEY_NETWORK, null)) ?: return
        val start = store.getLong(KEY_START, 0L)
        val usedAtStart = store.getLong(KEY_USED, 0L)
        val budget = store.getLong(KEY_BUDGET, 0L)
        val hard = store.getBoolean(KEY_HARD, true)
        val notify = store.getBoolean(KEY_NOTIFY, true)
        val overlay = store.getBoolean(KEY_OVERLAY, false)
        val exhausted = store.getBoolean(KEY_EXHAUSTED, false)

        val now = SystemClock.elapsedRealtime()
        if (now < start) {
            // The device rebooted during the session: the monotonic clock reset.
            abandon(context)
            return
        }
        val used = (usedAtStart + (now - start)).coerceAtMost(budget)
        val remaining = (budget - used).coerceAtLeast(0L)

        if (!exhausted && hard && remaining <= 0L) {
            store.edit().putBoolean(KEY_EXHAUSTED, true).apply()
            persist(context, network, used)
            TabNotifications.showLimit(context, network)
            if (overlay) BlockOverlay.show(context, network)
            return
        }
        if (notify && !exhausted) {
            TabNotifications.updateTimer(context, network, remaining)
        }
    }

    private fun persist(context: Context, network: SocialNetwork, used: Long) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                AppRepository(app).setUsed(network, LocalDate.now().toString(), used)
            }
        }
    }
}
