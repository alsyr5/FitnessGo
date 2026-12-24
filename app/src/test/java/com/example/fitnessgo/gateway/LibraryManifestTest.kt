package com.example.fitnessgo.gateway

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryManifestTest {
    private val checksum = "a".repeat(64)

    private fun manifest() = LibraryManifest(
        libraryVersion = 3,
        schemaVersion = 1,
        sourceRepo = "yuhonas/free-exercise-db",
        sourceCommit = "a304abf2afcf2d2e89db658431f2a1ae52b5ebf1",
        sourceCommitMessage = "Correct seated spinal twist title (#55)",
        sourceCommittedAt = "2026-12-20T03:49:39Z",
        sourceHtmlUrl = "https://github.com/yuhonas/free-exercise-db/commit/a304",
        checksum = checksum,
        databaseFile = "library_v3.db",
        sizeBytes = 493_568,
        exerciseCount = 897,
        publishedAt = "2026-12-25T00:00:00Z",
        changes = LibraryChanges(
            exerciseFiles = listOf("exercises/Dancers_Stretch.json"),
            imageFiles = emptyList(),
            datasetBundleChanged = true,
            otherFiles = listOf("README.md")
        )
    )

    @Test
    fun `manifest survives a json round trip`() {
        val original = manifest()
        val parsed = LibraryManifest.fromJson(original.toJsonString())
        assertNotNull(parsed)
        assertEquals(original, parsed)
    }

    @Test
    fun `invalid manifest fields are rejected`() {
        assertNull(LibraryManifest.fromJson(manifest().toJson().put("checksum", "not-a-hash").toString()))
        assertNull(LibraryManifest.fromJson(manifest().toJson().put("databaseFile", "../escape.db").toString()))
        assertNull(LibraryManifest.fromJson(manifest().toJson().put("libraryVersion", 0).toString()))
        assertNull(LibraryManifest.fromJson(manifest().toJson().put("exerciseCount", 0).toString()))
        assertNull(LibraryManifest.fromJson(manifest().toJson().put("schemaVersion", 0).toString()))
        assertNull(LibraryManifest.fromJson("not json"))
    }

    @Test
    fun `safe database names only`() {
        assertTrue(LibraryManifest.isSafeDatabaseName("library_v1.db"))
        assertTrue(LibraryManifest.isSafeDatabaseName("exercises_v1.db"))
        assertFalse(LibraryManifest.isSafeDatabaseName("../library_v1.db"))
        assertFalse(LibraryManifest.isSafeDatabaseName("sub/library_v1.db"))
        assertFalse(LibraryManifest.isSafeDatabaseName("library.sqlite"))
        assertFalse(LibraryManifest.isSafeDatabaseName("library_v1.db-wal"))
    }

    @Test
    fun `manifest with missing changes still parses with empty changes`() {
        val json = manifest().toJson()
        json.remove("changes")
        val parsed = LibraryManifest.fromJson(json.toString())
        assertNotNull(parsed)
        assertFalse(parsed!!.changes.hasChanges)
    }
}
