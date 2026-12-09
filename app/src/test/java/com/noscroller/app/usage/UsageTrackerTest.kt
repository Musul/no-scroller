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
    ) = UsageTracker(
        network = SocialNetwork.TIKTOK,
        budgetMillis = budget,
        initialUsedMillis = initialUsed,
        recordUsage = { _, millis -> recorded = millis },
        clock = { now },
    )

    @Test
    fun countsWallClockWhileStarted() {
        val tracker = tracker()
        tracker.start()
        now = 3_000L
        tracker.tick()
        assertEquals(3_000L, tracker.usedMillis)
        assertTrue(tracker.running)

        tracker.stop()
        assertEquals(3_000L, recorded)
        assertFalse(tracker.running)
    }

    @Test
    fun doesNotCountWhileStopped() {
        val tracker = tracker()
        now = 5_000L
        tracker.tick()
        assertEquals(0L, tracker.usedMillis)
        assertFalse(tracker.running)
    }

    @Test
    fun stopsAtBudgetAndBlocks() {
        val tracker = tracker(budget = 2_000L)
        tracker.start()
        now = 5_000L
        tracker.tick()
        assertTrue(tracker.blocked)
        assertEquals(2_000L, tracker.usedMillis)
        assertEquals(0L, tracker.remainingMillis)
        assertEquals(2_000L, recorded)

        now = 9_000L
        tracker.tick()
        assertEquals(2_000L, tracker.usedMillis)
    }

    @Test
    fun startsBlockedWhenBudgetAlreadyUsed() {
        val tracker = tracker(budget = 1_000L, initialUsed = 1_000L)
        assertTrue(tracker.blocked)
        assertEquals(0L, tracker.remainingMillis)
    }

    @Test
    fun persistsEveryFiveSeconds() {
        val tracker = tracker()
        tracker.start()
        now = 6_000L
        tracker.tick()
        assertEquals(6_000L, recorded)
    }
}
