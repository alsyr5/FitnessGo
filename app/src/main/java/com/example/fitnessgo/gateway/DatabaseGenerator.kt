package com.example.fitnessgo.gateway

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.fitnessgo.data.exercises.EXERCISE_SCHEMA_VERSION
import com.example.fitnessgo.data.exercises.ExerciseDao
import com.example.fitnessgo.data.exercises.ExerciseDatabase
import com.example.fitnessgo.data.exercises.ExerciseEntity
import com.example.fitnessgo.data.exercises.ExerciseImageEntity
import com.example.fitnessgo.data.exercises.ExerciseInstructionEntity
import com.example.fitnessgo.data.exercises.ExerciseMuscleEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Incremental on-device database builder.
 *
 * It never regenerates the library from the full dataset. The currently active database is
 * snapshotted into a staging file, only the exercises in the commit delta are removed and/or
 * re-inserted in one Room transaction, the result is checked, and the staging file is moved to
 * its versioned name. Room creates no new schema here: the copied file already has the exact
 * schema and identity hash of the bundled library. The only schema-related code is the handful
 * of existing DAO insert/delete statements reused from the app's own generated DAO.
 */
class DatabaseGenerator(
    private val context: Context,
    private val schemaVersion: Int = EXERCISE_SCHEMA_VERSION
) {

    data class GeneratedDatabase(
        val databaseName: String,
        val exerciseCount: Int,
        val sizeBytes: Long,
        val checksum: String
    )

    /**
     * @param sourceDatabaseName the database currently active in the app (or the bundled asset DB)
     * @param targetName new versioned database file to produce
     * @param upserts validated exercises to insert/replace
     * @param removals exercise ids to delete
     */
    suspend fun applyDelta(
        sourceDatabaseName: String,
        targetName: String,
        upserts: List<SourceExercise>,
        removals: List<String>,
        onStage: (String) -> Unit = {}
    ): GeneratedDatabase = withContext(Dispatchers.IO) {
        require(LibraryManifest.isSafeDatabaseName(sourceDatabaseName)) {
            "Unsafe source database name: $sourceDatabaseName"
        }
        require(LibraryManifest.isSafeDatabaseName(targetName)) { "Unsafe target database name: $targetName" }
        require(schemaVersion == EXERCISE_SCHEMA_VERSION) { "Generator schema does not match the app schema." }
        require(sourceDatabaseName != targetName) { "The incremental target must be a new database file." }
        require(upserts.isNotEmpty() || removals.isNotEmpty()) { "Refusing to publish an empty delta." }

        val sourceFile = context.getDatabasePath(sourceDatabaseName)
        if (!sourceFile.exists()) {
            throw IOException("Current library database $sourceDatabaseName is missing; cannot apply an incremental update.")
        }
        val stagingName = "library_staging_${System.nanoTime()}.db"
        context.deleteDatabase(stagingName)
        val stagingFile = context.getDatabasePath(stagingName)
        val targetFile = context.getDatabasePath(targetName)
        var stagingDb: ExerciseDatabase? = null

        try {
            onStage("Snapshotting current library")
            flushWal(sourceDatabaseName)
            stagingFile.parentFile?.mkdirs()
            sourceFile.copyTo(stagingFile, overwrite = true)
            // If a WAL could not be fully checkpointed (for example a reader was active), copy it
            // too: SQLite will replay the remaining frames when the staging database opens.
            val sourceWal = File(sourceFile.path + "-wal")
            if (sourceWal.exists() && sourceWal.length() > 0L) {
                sourceWal.copyTo(File(stagingFile.path + "-wal"), overwrite = true)
            }
            deleteSidecar(stagingFile, "-shm")
            deleteSidecar(stagingFile, "-journal")

            val database = Room.databaseBuilder(
                context.applicationContext,
                ExerciseDatabase::class.java,
                stagingName
            )
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .build()
            stagingDb = database
            val dao = database.exerciseDao()
            var afterCount = 0

            database.withTransaction {
                var expected = dao.count()
                for (id in removals) {
                    if (dao.countExercise(id) == 0) {
                        throw IOException(
                            "Incremental update expected exercise '$id' in the current library, but it is missing. " +
                                "The library no longer matches its source commit."
                        )
                    }
                    deleteExerciseRows(dao, id)
                    expected -= 1
                }
                for (exercise in upserts) {
                    val existed = dao.countExercise(exercise.id) > 0
                    if (existed) deleteExerciseRows(dao, exercise.id) else expected += 1
                    insertExercise(dao, exercise)
                }
                afterCount = dao.count()
                if (afterCount != expected) {
                    throw IOException("Incremental update produced $afterCount exercises; expected $expected.")
                }
            }

            onStage("Checking database integrity")
            val sqlite = database.openHelper.readableDatabase
            val integrity = sqlite.query("PRAGMA integrity_check").use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else "no result"
            }
            if (integrity != "ok") throw IOException("SQLite integrity check failed: $integrity")
            val foreignKeyViolations = sqlite.query("PRAGMA foreign_key_check").use { it.count }
            if (foreignKeyViolations != 0) {
                throw IOException("SQLite foreign key check found $foreignKeyViolations violation(s).")
            }

            database.close()
            stagingDb = null
            onStage("Finalizing database file")
            targetFile.parentFile?.mkdirs()
            try {
                Files.move(
                    stagingFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(stagingFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            deleteSidecar(stagingFile, "-wal")
            deleteSidecar(stagingFile, "-journal")
            deleteSidecar(targetFile, "-wal")
            deleteSidecar(targetFile, "-journal")
            deleteSidecar(targetFile, "-shm")
            val checksum = Hashing.sha256(targetFile)
            GeneratedDatabase(targetName, afterCount, targetFile.length(), checksum)
        } catch (e: CancellationException) {
            throw e
        } finally {
            if (stagingDb?.isOpen == true) runCatching { stagingDb?.close() }
            context.deleteDatabase(stagingName)
            deleteSidecar(stagingFile, "-wal")
            deleteSidecar(stagingFile, "-journal")
            deleteSidecar(stagingFile, "-shm")
        }
    }

    /**
     * Flushes the active library's write-ahead log through a second read-only-purpose connection.
     * The library only serves reads, so this is a short checkpoint and never changes its contents.
     */
    private fun flushWal(databaseName: String) {
        val connection = try {
            Room.databaseBuilder(
                context.applicationContext,
                ExerciseDatabase::class.java,
                databaseName
            )
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .build()
        } catch (e: Exception) {
            return
        }
        try {
            connection.openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(TRUNCATE)")
                .use { it.moveToFirst() }
        } catch (e: Exception) {
            // Not fatal: applyDelta copies any remaining -wal frames with the database file.
        } finally {
            runCatching { connection.close() }
        }
    }

    private suspend fun deleteExerciseRows(dao: ExerciseDao, exerciseId: String) {
        dao.deleteImagesFor(exerciseId)
        dao.deleteInstructionsFor(exerciseId)
        dao.deleteMusclesFor(exerciseId)
        dao.deleteExercise(exerciseId)
    }

    private suspend fun insertExercise(dao: ExerciseDao, exercise: SourceExercise) {
        dao.insertExercises(
            listOf(
                ExerciseEntity(
                    id = exercise.id,
                    name = exercise.name,
                    level = exercise.level ?: "unknown",
                    category = exercise.category ?: "unknown",
                    force = exercise.force,
                    mechanic = exercise.mechanic,
                    equipment = exercise.equipment
                )
            )
        )
        dao.insertMuscles(
            exercise.primaryMuscles.map {
                ExerciseMuscleEntity(exerciseId = exercise.id, muscle = it, isPrimary = true)
            } + exercise.secondaryMuscles.map {
                ExerciseMuscleEntity(exerciseId = exercise.id, muscle = it, isPrimary = false)
            }
        )
        dao.insertInstructions(
            exercise.instructions.mapIndexed { index, text ->
                ExerciseInstructionEntity(exerciseId = exercise.id, stepIndex = index, text = text)
            }
        )
        dao.insertImages(
            exercise.images.mapIndexed { index, path ->
                ExerciseImageEntity(exerciseId = exercise.id, position = index, path = path)
            }
        )
    }

    private fun deleteSidecar(file: File, suffix: String) {
        File(file.path + suffix).delete()
    }
}
