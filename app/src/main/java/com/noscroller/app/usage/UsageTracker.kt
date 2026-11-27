package com.noscroller.app.usage

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.noscroller.app.data.SocialNetwork

class UsageTracker(
    private val network: SocialNetwork,
    private val budgetMillis: Long,
    initialUsedMillis: Long,
    private val idleMillis: Long,
    private val recordUsage: (SocialNetwork, Long) -> Unit,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    var usedMillis by mutableLongStateOf(initialUsedMillis.coerceIn(0L, budgetMillis))
        private set
    var running by mutableStateOf(false)
        private set
    var blocked by mutableStateOf(budgetMillis <= 0L || initialUsedMillis >= budgetMillis)
        private set

    private var resumed = false
    private var activeUntil = 0L
    private var unpersistedMillis = 0L

    val remainingMillis: Long
        get() = (budgetMillis - usedMillis).coerceAtLeast(0L)

    fun markActivity() {
        if (blocked) return
        activeUntil = clock() + idleMillis
        running = resumed
    }

    fun setResumed(value: Boolean) {
        resumed = value
        if (!value) {
            running = false
            activeUntil = 0L
            persistNow()
        }
    }

    fun tick() {
        if (!resumed || blocked) {
            running = false
            return
        }
        val now = clock()
        if (now >= activeUntil) {
            running = false
            return
        }
        running = true
        usedMillis = (usedMillis + 1_000L).coerceAtMost(budgetMillis)
        unpersistedMillis += 1_000L
        if (usedMillis >= budgetMillis) {
            blocked = true
            running = false
            persistNow()
        } else if (unpersistedMillis >= 5_000L) {
            persistNow()
        }
    }

    fun persistNow() {
        if (unpersistedMillis <= 0L && usedMillis == 0L) return
        unpersistedMillis = 0L
        recordUsage(network, usedMillis)
    }
}
