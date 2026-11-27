package com.noscroller.app.usage

import com.noscroller.app.data.SocialNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTrackerTest {
    private var now = 0L
    private var recorded = 0L

    private fun tracker(
        budget: Long = 10_000L,
        initialUsed: Long = 0L,
        idle: Long = 5_000L,
    ) = UsageTracker(
        network = SocialNetwork.TIKTOK,
        budgetMillis = budget,
        initialUsedMillis = initialUsed,
        idleMillis = idle,
        recordUsage = { _, millis -> recorded = millis },
        clock = { now },
    )

    @Test
    fun countsOnlyWhileActiveAndPersistsOnPause() {
        val tracker = tracker()
        tracker.setResumed(true)
        tracker.markActivity()
        tracker.tick()
        tracker.tick()
        tracker.tick()
        assertEquals(3_000L, tracker.usedMillis)
        assertTrue(tracker.running)

        tracker.setResumed(false)
        assertEquals(3_000L, recorded)
        assertFalse(tracker.running)
    }

    @Test
    fun pausesAfterIdleTimeout() {
        val tracker = tracker()
        tracker.setResumed(true)
        tracker.markActivity()
        now = 6_000L
        tracker.tick()
        assertEquals(0L, tracker.usedMillis)
        assertFalse(tracker.running)
    }

    @Test
    fun stopsAtBudgetAndBlocks() {
        val tracker = tracker(budget = 2_000L)
        tracker.setResumed(true)
        tracker.markActivity()
        tracker.tick()
        tracker.tick()
        assertTrue(tracker.blocked)
        assertEquals(2_000L, tracker.usedMillis)
        assertEquals(0L, tracker.remainingMillis)
        assertEquals(2_000L, recorded)
        tracker.tick()
        assertEquals(2_000L, tracker.usedMillis)
    }

    @Test
    fun startsBlockedWhenBudgetAlreadyUsed() {
        val tracker = tracker(budget = 1_000L, initialUsed = 1_000L)
        assertTrue(tracker.blocked)
        assertEquals(0L, tracker.remainingMillis)
    }
}
