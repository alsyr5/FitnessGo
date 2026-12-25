package com.example.fitnessgo.sync

/** Decides whether a cold-start sync is useful or would just repeat recent work. */
internal object StartupSyncPolicy {
    const val FRESH_FOR_MS = 5 * 60_000L

    fun isDue(pendingCount: Int, lastSyncedAt: Long?, now: Long): Boolean =
        pendingCount > 0 || lastSyncedAt == null || now < lastSyncedAt || now - lastSyncedAt >= FRESH_FOR_MS
}
