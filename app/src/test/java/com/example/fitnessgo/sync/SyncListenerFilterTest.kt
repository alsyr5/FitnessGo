package com.example.fitnessgo.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncListenerFilterTest {
    private val path = "users/owner/programs"

    @Test
    fun fingerprintIgnoresMapOrderAndNumericType() {
        val written = linkedMapOf<String, Any?>(
            "name" to "Push",
            "sets" to listOf(mapOf("target" to 3, "weight" to 60.0))
        )
        val returned = mapOf<String, Any?>(
            "sets" to listOf(mapOf("weight" to 60, "target" to 3L)),
            "name" to "Push"
        )

        assertEquals(RemoteFingerprint.of(written), RemoteFingerprint.of(returned))
        assertNotEquals(
            RemoteFingerprint.of(written),
            RemoteFingerprint.of(written + ("name" to "Pull"))
        )
    }

    @Test
    fun initialAndUnchangedServerViewsDoNotRequestSync() {
        val filter = RemoteSnapshotFilter()
        val recent = RecentRemoteWrites()
        val first = view("p1" to mapOf("name" to "Push"))

        assertFalse(filter.onServerSnapshot(path, first, recent))
        assertFalse(filter.onServerSnapshot(path, first, recent))
    }

    @Test
    fun remoteAddEditAndDeleteEachRequestSync() {
        val recent = RecentRemoteWrites()
        val filter = RemoteSnapshotFilter()
        val original = mapOf("name" to "Push")

        assertFalse(filter.onServerSnapshot(path, view("p1" to original), recent))
        assertTrue(filter.onServerSnapshot(path, view("p1" to original, "p2" to mapOf("name" to "Pull")), recent))
        assertTrue(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Upper"), "p2" to mapOf("name" to "Pull")), recent))
        assertTrue(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Upper")), recent))
    }

    @Test
    fun cacheBaselineRevealsChangesMadeWhileTheAppWasClosed() {
        val recent = RecentRemoteWrites()
        val filter = RemoteSnapshotFilter()
        val cached = view("p1" to mapOf("name" to "Push"))
        filter.onCacheSnapshot(cached)

        assertFalse(filter.onServerSnapshot(path, cached, recent))

        val changedWhileClosed = view(
            "p1" to mapOf("name" to "Push"),
            "p2" to mapOf("name" to "Pull")
        )
        assertTrue(filter.onServerSnapshot(path, changedWhileClosed, recent))
    }

    @Test
    fun emptyCacheStillDetectsFirstServerDocuments() {
        val recent = RecentRemoteWrites()
        val filter = RemoteSnapshotFilter()
        filter.onCacheSnapshot(emptyMap())

        assertTrue(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Push")), recent))
    }

    @Test
    fun serverEchoOfOwnUpsertDoesNotRetriggerSync() {
        val recent = RecentRemoteWrites()
        val filter = RemoteSnapshotFilter()
        assertFalse(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Push", "sets" to 3)), recent))

        val written = mapOf<String, Any?>("name" to "Push", "sets" to 3)
        recent.recordUpsert(path, "p1", written)
        // Firestore returns integral numbers as Long after the write is acknowledged.
        assertFalse(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Push", "sets" to 3L)), recent))

        assertTrue(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Pull", "sets" to 3L)), recent))
    }

    @Test
    fun serverEchoOfOwnDeleteDoesNotRetriggerSync() {
        val recent = RecentRemoteWrites()
        val filter = RemoteSnapshotFilter()
        assertFalse(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Push")), recent))

        recent.recordDelete(path, "p1")
        assertFalse(filter.onServerSnapshot(path, emptyMap(), recent))

        assertTrue(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Created elsewhere")), recent))
    }

    @Test
    fun remoteChangeAlongsideOwnEchoStillRequestsSync() {
        val recent = RecentRemoteWrites()
        val filter = RemoteSnapshotFilter()
        assertFalse(filter.onServerSnapshot(path, view("p1" to mapOf("name" to "Old")), recent))

        recent.recordUpsert(path, "p1", mapOf("name" to "Local edit"))
        val withRemoteAdd = view(
            "p1" to mapOf("name" to "Local edit"),
            "p2" to mapOf("name" to "Created on another device")
        )
        assertTrue(filter.onServerSnapshot(path, withRemoteAdd, recent))
    }

    private fun view(vararg documents: Pair<String, Any?>): Map<String, String> =
        documents.associate { (id, data) -> id to RemoteFingerprint.of(data) }
}
