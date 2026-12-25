package com.example.fitnessgo.data.exercises

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.fitnessgo.gateway.GatewayConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*

private const val BUNDLED_ASSET = "databases/fitnessgo.db"
private const val PREFS_NAME = "exercise_library_state"
private const val KEY_FILE = "active_database_file"
private const val KEY_VERSION = "active_library_version"
private const val KEY_COMMIT = "active_source_commit"
private const val KEY_REPO = "active_source_repo"
private const val KEY_SCHEMA = "active_schema_version"

data class ActiveLibraryInfo(
    val databaseFile: String, val libraryVersion: Int, val sourceRepo: String, val sourceCommit: String, val schemaVersion: Int
)
data class LibraryBaseline(val sourceRepo: String, val sourceCommit: String, val databaseFile: String, val libraryVersion: Int)

/** Owns the read-only exercise library; updates swap databases only after verify-and-activate. */
class ExerciseHolder(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val activateMutex = Mutex()
    private val current = MutableStateFlow(openInitial())
    private var retired: ExerciseDatabase? = null

    @Volatile var activeInfo: ActiveLibraryInfo? = null
        private set
    val dao: Flow<ExerciseDao> = current.map { it.exerciseDao() }

    private fun builder(name: String) = Room.databaseBuilder(context.applicationContext, ExerciseDatabase::class.java, name)
        // Read-only library: TRUNCATE keeps the published file byte-identical to its manifest checksum.
        .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)

    private fun openInitial(): ExerciseDatabase {
        val info = readActiveInfo()
        if (info != null && info.schemaVersion == EXERCISE_SCHEMA_VERSION && context.getDatabasePath(info.databaseFile).exists()) {
            try {
                return builder(info.databaseFile).build().also { activeInfo = info }
            } catch (e: Exception) {
                Log.w(TAG, "Could not open published library ${info.databaseFile}; using bundled library", e)
            }
        }
        clearActiveInfo()
        return builder(GatewayConfig.BUNDLED_DATABASE_FILE).createFromAsset(BUNDLED_ASSET).build()
    }

    suspend fun currentCount(): Int = current.value.exerciseDao().count()

    fun baseline(): LibraryBaseline {
        val info = activeInfo
        return if (info != null) LibraryBaseline(info.sourceRepo, info.sourceCommit, info.databaseFile, info.libraryVersion)
        else LibraryBaseline(GatewayConfig.BUNDLED_SOURCE_REPO, GatewayConfig.BUNDLED_SOURCE_COMMIT,
            GatewayConfig.BUNDLED_DATABASE_FILE, 0)
    }

    /** Opens [databaseName], verifies its row count through Room, and swaps it in only on success. */
    suspend fun activate(
        databaseName: String, libraryVersion: Int, sourceRepo: String, sourceCommit: String,
        schemaVersion: Int, expectedCount: Int
    ): ActiveLibraryInfo = activateMutex.withLock {
        withContext(Dispatchers.IO) {
            require(schemaVersion == EXERCISE_SCHEMA_VERSION) {
                "Library schema v$schemaVersion does not match app schema v$EXERCISE_SCHEMA_VERSION"
            }
            require(context.getDatabasePath(databaseName).exists()) { "Library database $databaseName does not exist" }
            val next = builder(databaseName).build()
            val count = try { next.exerciseDao().count() } catch (e: Exception) {
                next.close(); throw e
            }
            if (count != expectedCount) {
                next.close()
                throw IllegalStateException("Updated library contains $count exercises; the manifest promised $expectedCount.")
            }
            val info = ActiveLibraryInfo(databaseName, libraryVersion, sourceRepo, sourceCommit, schemaVersion)
            val previous = current.value
            current.value = next
            activeInfo = info
            prefs.edit().putString(KEY_FILE, info.databaseFile).putInt(KEY_VERSION, info.libraryVersion)
                .putString(KEY_REPO, info.sourceRepo).putString(KEY_COMMIT, info.sourceCommit)
                .putInt(KEY_SCHEMA, info.schemaVersion).commit()
            // Keep the old connection open until the next swap so cancelled Room flows never observe a closed pool.
            retired?.let { runCatching { it.close() } }
            retired = previous
            info
        }
    }

    private fun readActiveInfo(): ActiveLibraryInfo? {
        val file = prefs.getString(KEY_FILE, null) ?: return null
        val version = prefs.getInt(KEY_VERSION, 0)
        val repo = prefs.getString(KEY_REPO, null) ?: return null
        val commit = prefs.getString(KEY_COMMIT, null) ?: return null
        val schema = prefs.getInt(KEY_SCHEMA, 0)
        return if (version <= 0 || schema <= 0) null else ActiveLibraryInfo(file, version, repo, commit, schema)
    }

    private fun clearActiveInfo() {
        prefs.edit().remove(KEY_FILE).remove(KEY_VERSION).remove(KEY_REPO).remove(KEY_COMMIT).remove(KEY_SCHEMA).commit()
    }

    companion object {
        private const val TAG = "FitnessGO-Library"
    }
}
