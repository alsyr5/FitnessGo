package com.example.fitnessgo.gateway

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The files considered before deciding to rebuild; stored in the manifest as "what's new". */
data class LibraryChanges(
    val exerciseFiles: List<String> = emptyList(), val imageFiles: List<String> = emptyList(),
    val datasetBundleChanged: Boolean = false, val otherFiles: List<String> = emptyList()
) {
    val hasChanges get() = exerciseFiles.isNotEmpty() || imageFiles.isNotEmpty() || datasetBundleChanged || otherFiles.isNotEmpty()

    fun toJson() = JSONObject().apply {
        put("exerciseFiles", JSONArray(exerciseFiles)); put("imageFiles", JSONArray(imageFiles))
        put("datasetBundleChanged", datasetBundleChanged); put("otherFiles", JSONArray(otherFiles))
    }

    companion object {
        fun from(classification: ChangeClassification) = LibraryChanges(
            classification.exerciseFiles.map { it.filename }, classification.imageFiles.map { it.filename },
            classification.datasetBundleChanged, classification.otherFiles.map { it.filename }
        )
        fun fromJson(json: JSONObject?) = if (json == null) LibraryChanges() else LibraryChanges(
            json.optJSONArray("exerciseFiles").strings(), json.optJSONArray("imageFiles").strings(),
            json.optBoolean("datasetBundleChanged", false), json.optJSONArray("otherFiles").strings()
        )
    }
}

/** Local publication record: version, schema, source commit, checksum, and changed files. */
data class LibraryManifest(
    val manifestVersion: Int = 1, val libraryVersion: Int, val schemaVersion: Int, val sourceRepo: String,
    val sourceCommit: String, val sourceCommitMessage: String, val sourceCommittedAt: String?, val sourceHtmlUrl: String?,
    val checksum: String, val databaseFile: String, val sizeBytes: Long, val exerciseCount: Int, val publishedAt: String,
    val changes: LibraryChanges
) {
    fun toJson() = JSONObject().apply {
        put("manifestVersion", manifestVersion); put("libraryVersion", libraryVersion); put("schemaVersion", schemaVersion)
        put("sourceRepo", sourceRepo); put("sourceCommit", sourceCommit); put("sourceCommitMessage", sourceCommitMessage)
        put("sourceCommittedAt", sourceCommittedAt ?: JSONObject.NULL); put("sourceHtmlUrl", sourceHtmlUrl ?: JSONObject.NULL)
        put("checksum", checksum); put("databaseFile", databaseFile); put("sizeBytes", sizeBytes)
        put("exerciseCount", exerciseCount); put("publishedAt", publishedAt); put("changes", changes.toJson())
    }

    fun toJsonString(): String = toJson().toString(2)

    companion object {
        private val DATABASE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,80}\\.db$")
        private val SHA256_HEX = Regex("^[0-9a-f]{64}$")
        fun isSafeDatabaseName(name: String): Boolean = DATABASE_NAME.matches(name)
        fun fromJson(text: String): LibraryManifest? = try { fromJson(JSONObject(text)) } catch (e: JSONException) { null }

        fun fromJson(json: JSONObject): LibraryManifest? {
            val manifestVersion = json.optInt("manifestVersion", -1)
            val libraryVersion = json.optInt("libraryVersion", 0)
            val schemaVersion = json.optInt("schemaVersion", 0)
            val sourceRepo = json.optString("sourceRepo").takeIf { it.isNotBlank() } ?: return null
            val sourceCommit = json.optString("sourceCommit").takeIf { it.isNotBlank() } ?: return null
            val checksum = json.optString("checksum")
            val databaseFile = json.optString("databaseFile")
            val sizeBytes = json.optLong("sizeBytes", 0)
            val exerciseCount = json.optInt("exerciseCount", 0)
            val publishedAt = json.optString("publishedAt").takeIf { it.isNotBlank() } ?: return null
            if (!SHA256_HEX.matches(checksum) || !isSafeDatabaseName(databaseFile) || manifestVersion != 1 ||
                libraryVersion < 1 || schemaVersion < 1 || sizeBytes <= 0 || exerciseCount <= 0
            ) return null
            return LibraryManifest(manifestVersion, libraryVersion, schemaVersion, sourceRepo, sourceCommit,
                json.optString("sourceCommitMessage"), json.optString("sourceCommittedAt").takeIf { it.isNotBlank() },
                json.optString("sourceHtmlUrl").takeIf { it.isNotBlank() }, checksum, databaseFile, sizeBytes, exerciseCount,
                publishedAt, LibraryChanges.fromJson(json.optJSONObject("changes")))
        }
    }
}

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { opt(it) as? String }
