package com.example.fitnessgo.data.exercises

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.fitnessgo.gateway.GatewayConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val BUNDLED_ASSET = "databases/fitnessgo.db"
private const val PREFS_NAME = "exercise_library_state"
private const val KEY_FILE = "active_database_file"
private const val KEY_VERSION = "active_library_version"
private const val KEY_COMMIT = "active_source_commit"
private const val KEY_REPO = "active_source_repo"
private const val KEY_SCHEMA = "active_schema_version"

/** The published library currently opened by Room. Null while the bundled library is active. */
data class ActiveLibraryInfo(
    val databaseFile: String,
    val libraryVersion: Int,
    val sourceRepo: String,
    val sourceCommit: String,
    val schemaVersion: Int
)

/** The commit and database the current library is built from. */
data class LibraryBaseline(
    val sourceRepo: String,
    val sourceCommit: String,
    val databaseFile: String,
    val libraryVersion: Int
)

/**
 * Owns the read-only exercise library that every screen queries.
 *
 * The bundled asset is the offline fallback. When the local gateway publishes a verified
 * update, [activate] opens the versioned database, checks its row count through Room and only
 * then swaps the StateFlow. Existing search flows switch to the new DAO automatically; the user
 * database is never part of this holder or of the update flow.
 */
class ExerciseHolder(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val activateMutex = Mutex()
    private val current = MutableStateFlow(openInitial())
    private var retired: ExerciseDatabase? = null

    @Volatile
    var activeInfo: ActiveLibraryInfo? = null
        private set

    val dao: Flow<ExerciseDao> = current.map { it.exerciseDao() }

    private fun openInitial(): ExerciseDatabase {
        val info = readActiveInfo()
        if (info != null && info.schemaVersion == EXERCISE_SCHEMA_VERSION) {
            val file = context.getDatabasePath(info.databaseFile)
            if (file.exists()) {
                try {
                    val database = Room.databaseBuilder(
                        context.applicationContext,
                        ExerciseDatabase::class.java,
                        info.databaseFile
                    )
                        // The library is read-only. Avoiding WAL keeps the published file byte-for-byte
                        // identical to the checksum written in the manifest, even after Room opens it.
                        .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                        .build()
                    activeInfo = info
                    return database
                } catch (e: Exception) {
                    Log.w(TAG, "Could not open published library ${info.databaseFile}; using bundled library", e)
                }
            }
        }
        clearActiveInfo()
        return openBundled()
    }

    private fun openBundled(): ExerciseDatabase =
        Room.databaseBuilder(
            context.applicationContext,
            ExerciseDatabase::class.java,
            GatewayConfig.BUNDLED_DATABASE_FILE
        )
            .createFromAsset(BUNDLED_ASSET)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()

    /** Number of exercises in whichever library is active right now. */
    suspend fun currentCount(): Int = current.value.exerciseDao().count()

    /**
     * The source commit for an incremental update: the commit recorded by the active published
     * library, or the upstream commit the bundled asset was generated from.
     */
    fun baseline(): LibraryBaseline {
        val info = activeInfo
        return if (info != null) {
            LibraryBaseline(info.sourceRepo, info.sourceCommit, info.databaseFile, info.libraryVersion)
        } else {
            LibraryBaseline(
                sourceRepo = GatewayConfig.BUNDLED_SOURCE_REPO,
                sourceCommit = GatewayConfig.BUNDLED_SOURCE_COMMIT,
                databaseFile = GatewayConfig.BUNDLED_DATABASE_FILE,
                libraryVersion = 0
            )
        }
    }

    /**
     * Opens [databaseName], verifies it through Room and swaps it in only if it contains
     * [expectedCount] exercises. Throws (leaving the current library active) on any failure.
     */
    suspend fun activate(
        databaseName: String,
        libraryVersion: Int,
        sourceRepo: String,
        sourceCommit: String,
        schemaVersion: Int,
        expectedCount: Int
    ): ActiveLibraryInfo = activateMutex.withLock {
        withContext(Dispatchers.IO) {
            require(schemaVersion == EXERCISE_SCHEMA_VERSION) {
                "Library schema v$schemaVersion does not match app schema v$EXERCISE_SCHEMA_VERSION"
            }
            val file = context.getDatabasePath(databaseName)
            require(file.exists()) { "Library database $databaseName does not exist" }

            val next = Room.databaseBuilder(
                context.applicationContext,
                ExerciseDatabase::class.java,
                databaseName
            )
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .build()
            val count = try {
                next.exerciseDao().count()
            } catch (e: Exception) {
                next.close()
                throw e
            }
            if (count != expectedCount) {
                next.close()
                throw IllegalStateException(
                    "Updated library contains $count exercises; the manifest promised $expectedCount."
                )
            }

            val info = ActiveLibraryInfo(databaseName, libraryVersion, sourceRepo, sourceCommit, schemaVersion)
            val previous = current.value
            current.value = next
            activeInfo = info
            prefs.edit()
                .putString(KEY_FILE, info.databaseFile)
                .putInt(KEY_VERSION, info.libraryVersion)
                .putString(KEY_REPO, info.sourceRepo)
                .putString(KEY_COMMIT, info.sourceCommit)
                .putInt(KEY_SCHEMA, info.schemaVersion)
                .commit()

            // Keep the previous connection open until the next swap so in-flight Room flows
            // that are being cancelled by flatMapLatest never observe a closed connection pool.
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
        if (version <= 0 || schema <= 0) return null
        return ActiveLibraryInfo(file, version, repo, commit, schema)
    }

    private fun clearActiveInfo() {
        prefs.edit()
            .remove(KEY_FILE)
            .remove(KEY_VERSION)
            .remove(KEY_REPO)
            .remove(KEY_COMMIT)
            .remove(KEY_SCHEMA)
            .commit()
    }

    companion object {
        private const val TAG = "FitnessGO-Library"
    }
}
