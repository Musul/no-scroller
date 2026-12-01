package com.noscroller.app.updates

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {
    @Test
    fun detectsNewerVersions() {
        assertTrue(UpdateManager.isNewer("v1.5.0", "1.4.1"))
        assertTrue(UpdateManager.isNewer("No-Scroller 1.5.0", "1.4.1"))
        assertTrue(UpdateManager.isNewer("v1.10.0", "1.9.9"))
        assertTrue(UpdateManager.isNewer("2.0", "1.9.9"))
        assertTrue(UpdateManager.isNewer("1.4.1.1", "1.4.1"))
    }

    @Test
    fun ignoresSameOrOlderVersions() {
        assertFalse(UpdateManager.isNewer("v1.4.1", "1.4.1"))
        assertFalse(UpdateManager.isNewer("1.4", "1.4.1"))
        assertFalse(UpdateManager.isNewer("v1.3.9", "1.4.0"))
        assertFalse(UpdateManager.isNewer("not-a-version", "1.4.1"))
    }
}
