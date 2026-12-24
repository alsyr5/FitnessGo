package com.example.fitnessgo.gateway

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The files the gateway considered before deciding to rebuild. Stored in the manifest as "what's new". */
data class LibraryChanges(
    val exerciseFiles: List<String> = emptyList(),
    val imageFiles: List<String> = emptyList(),
    val datasetBundleChanged: Boolean = false,
    val otherFiles: List<String> = emptyList()
) {
    val hasChanges: Boolean
        get() = exerciseFiles.isNotEmpty() || imageFiles.isNotEmpty() || datasetBundleChanged || otherFiles.isNotEmpty()

    fun toJson(): JSONObject = JSONObject().apply {
        put("exerciseFiles", JSONArray(exerciseFiles))
        put("imageFiles", JSONArray(imageFiles))
        put("datasetBundleChanged", datasetBundleChanged)
        put("otherFiles", JSONArray(otherFiles))
    }

    companion object {
        fun from(classification: ChangeClassification) = LibraryChanges(
            exerciseFiles = classification.exerciseFiles.map { it.filename },
            imageFiles = classification.imageFiles.map { it.filename },
            datasetBundleChanged = classification.datasetBundleChanged,
            otherFiles = classification.otherFiles.map { it.filename }
        )

        fun fromJson(json: JSONObject?): LibraryChanges {
            if (json == null) return LibraryChanges()
            return LibraryChanges(
                exerciseFiles = json.optJSONArray("exerciseFiles").strings(),
                imageFiles = json.optJSONArray("imageFiles").strings(),
                datasetBundleChanged = json.optBoolean("datasetBundleChanged", false),
                otherFiles = json.optJSONArray("otherFiles").strings()
            )
        }
    }
}

/**
 * The local publication record. The same fields describe what a server-side gateway
 * manifest would contain: library version, schema version, source commit and checksum.
 */
data class LibraryManifest(
    val manifestVersion: Int = 1,
    val libraryVersion: Int,
    val schemaVersion: Int,
    val sourceRepo: String,
    val sourceCommit: String,
    val sourceCommitMessage: String,
    val sourceCommittedAt: String?,
    val sourceHtmlUrl: String?,
    val checksum: String,
    val databaseFile: String,
    val sizeBytes: Long,
    val exerciseCount: Int,
    val publishedAt: String,
    val changes: LibraryChanges
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("manifestVersion", manifestVersion)
        put("libraryVersion", libraryVersion)
        put("schemaVersion", schemaVersion)
        put("sourceRepo", sourceRepo)
        put("sourceCommit", sourceCommit)
        put("sourceCommitMessage", sourceCommitMessage)
        put("sourceCommittedAt", sourceCommittedAt ?: JSONObject.NULL)
        put("sourceHtmlUrl", sourceHtmlUrl ?: JSONObject.NULL)
        put("checksum", checksum)
        put("databaseFile", databaseFile)
        put("sizeBytes", sizeBytes)
        put("exerciseCount", exerciseCount)
        put("publishedAt", publishedAt)
        put("changes", changes.toJson())
    }

    fun toJsonString(): String = toJson().toString(2)

    companion object {
        private val DATABASE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,80}\\.db$")
        private val SHA256_HEX = Regex("^[0-9a-f]{64}$")

        fun isSafeDatabaseName(name: String): Boolean = DATABASE_NAME.matches(name)

        fun fromJson(text: String): LibraryManifest? = try {
            fromJson(JSONObject(text))
        } catch (e: JSONException) {
            null
        }

        fun fromJson(json: JSONObject): LibraryManifest? {
            val manifestVersion = json.optInt("manifestVersion", -1)
            val libraryVersion = json.optInt("libraryVersion", 0)
            val schemaVersion = json.optInt("schemaVersion", 0)
            val sourceRepo = json.optString("sourceRepo").takeIf { it.isNotBlank() } ?: return null
            val sourceCommit = json.optString("sourceCommit").takeIf { it.isNotBlank() } ?: return null
            val checksum = json.optString("checksum")
            if (!SHA256_HEX.matches(checksum)) return null
            val databaseFile = json.optString("databaseFile")
            if (!isSafeDatabaseName(databaseFile)) return null
            val sizeBytes = json.optLong("sizeBytes", 0)
            val exerciseCount = json.optInt("exerciseCount", 0)
            val publishedAt = json.optString("publishedAt").takeIf { it.isNotBlank() } ?: return null
            if (manifestVersion != 1 || libraryVersion < 1 || schemaVersion < 1 ||
                sizeBytes <= 0 || exerciseCount <= 0
            ) {
                return null
            }
            return LibraryManifest(
                manifestVersion = manifestVersion,
                libraryVersion = libraryVersion,
                schemaVersion = schemaVersion,
                sourceRepo = sourceRepo,
                sourceCommit = sourceCommit,
                sourceCommitMessage = json.optString("sourceCommitMessage"),
                sourceCommittedAt = json.optString("sourceCommittedAt").takeIf { it.isNotBlank() },
                sourceHtmlUrl = json.optString("sourceHtmlUrl").takeIf { it.isNotBlank() },
                checksum = checksum,
                databaseFile = databaseFile,
                sizeBytes = sizeBytes,
                exerciseCount = exerciseCount,
                publishedAt = publishedAt,
                changes = LibraryChanges.fromJson(json.optJSONObject("changes"))
            )
        }
    }
}

private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    val out = ArrayList<String>(length())
    for (i in 0 until length()) {
        val value = opt(i)
        if (value is String) out += value
    }
    return out
}
