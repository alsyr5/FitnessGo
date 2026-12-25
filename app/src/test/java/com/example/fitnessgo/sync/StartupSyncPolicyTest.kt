package com.example.fitnessgo.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupSyncPolicyTest {
    private val now = 1_000_000_000L

    @Test
    fun recentCleanSyncSkipsStartupPull() {
        assertFalse(StartupSyncPolicy.isDue(pendingCount = 0, lastSyncedAt = now - 30_000L, now = now))
    }

    @Test
    fun pendingChangesAlwaysSyncOnStartup() {
        assertTrue(StartupSyncPolicy.isDue(pendingCount = 1, lastSyncedAt = now - 1_000L, now = now))
    }

    @Test
    fun missingOrOldSyncIsDue() {
        assertTrue(StartupSyncPolicy.isDue(pendingCount = 0, lastSyncedAt = null, now = now))
        assertTrue(StartupSyncPolicy.isDue(
            pendingCount = 0, lastSyncedAt = now - StartupSyncPolicy.FRESH_FOR_MS, now = now
        ))
    }

    @Test
    fun clockMovingBackwardsDoesNotHidePendingCloudWork() {
        assertTrue(StartupSyncPolicy.isDue(pendingCount = 0, lastSyncedAt = now + 1L, now = now))
    }
}
