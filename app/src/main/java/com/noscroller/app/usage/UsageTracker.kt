package com.noscroller.app.usage

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.noscroller.app.data.SocialNetwork

/**
 * Wall-clock usage counter for one network.
 *
 * Older builds only counted scroll/tap activity inside an in-app feed browser.
 * No-Scroller no longer has a feed browser and never logs in, so the budget now
 * counts the time the user actually spends on a network: the in-app
 * single-post viewer and the browser tab opened from the app.
 *
 * The counter is deliberately conservative: it counts while [start] has been
 * called and stops at the budget, so an abandoned tab can never over-count past
 * the daily limit.
 */
class UsageTracker(
    private val network: SocialNetwork,
    private val budgetMillis: Long,
    initialUsedMillis: Long,
    private val recordUsage: (SocialNetwork, Long) -> Unit,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    var usedMillis by mutableLongStateOf(initialUsedMillis.coerceIn(0L, budgetMillis))
        private set
    var blocked by mutableStateOf(budgetMillis <= 0L || initialUsedMillis >= budgetMillis)
        private set

    private var startedAt: Long? = null
    private var unpersistedMillis = 0L

    val remainingMillis: Long
        get() = (budgetMillis - usedMillis).coerceAtLeast(0L)

    val running: Boolean
        get() = startedAt != null && !blocked

    /** Starts counting. Does nothing when the budget is already spent. */
    fun start() {
        if (blocked || startedAt != null) return
        startedAt = clock()
    }

    /** Stops counting and persists the elapsed time. */
    fun stop() {
        tick()
        startedAt = null
        persistNow()
    }

    /** Folds the time elapsed since the last tick into the counter. */
    fun tick() {
        if (blocked) return
        val start = startedAt ?: return
        val now = clock()
        val delta = (now - start).coerceAtLeast(0L)
        if (delta <= 0L) return
        startedAt = now
        val updated = (usedMillis + delta).coerceAtMost(budgetMillis)
        unpersistedMillis += updated - usedMillis
        usedMillis = updated
        if (usedMillis >= budgetMillis) {
            blocked = true
            startedAt = null
            persistNow()
        } else if (unpersistedMillis >= 5_000L) {
            persistNow()
        }
    }

    fun persistNow() {
        if (unpersistedMillis <= 0L) return
        unpersistedMillis = 0L
        recordUsage(network, usedMillis)
    }
}
