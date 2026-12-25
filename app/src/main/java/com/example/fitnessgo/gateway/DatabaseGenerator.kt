package com.example.fitnessgo.gateway

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.fitnessgo.data.exercises.*
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Incremental on-device database builder: copy the active DB, apply one delta, verify, then move. */
class DatabaseGenerator(
    private val context: Context,
    private val schemaVersion: Int = EXERCISE_SCHEMA_VERSION
) {
    data class GeneratedDatabase(val databaseName: String, val exerciseCount: Int, val sizeBytes: Long, val checksum: String)

    suspend fun applyDelta(
        sourceDatabaseName: String, targetName: String, upserts: List<SourceExercise>,
        removals: List<String>, onStage: (String) -> Unit = {}
    ): GeneratedDatabase = withContext(Dispatchers.IO) {
        require(LibraryManifest.isSafeDatabaseName(sourceDatabaseName)) { "Unsafe source database name: $sourceDatabaseName" }
        require(LibraryManifest.isSafeDatabaseName(targetName)) { "Unsafe target database name: $targetName" }
        require(schemaVersion == EXERCISE_SCHEMA_VERSION) { "Generator schema does not match the app schema." }
        require(sourceDatabaseName != targetName) { "The incremental target must be a new database file." }
        require(upserts.isNotEmpty() || removals.isNotEmpty()) { "Refusing to publish an empty delta." }
        val sourceFile = context.getDatabasePath(sourceDatabaseName)
        if (!sourceFile.exists()) throw IOException("Current library database $sourceDatabaseName is missing; cannot apply an incremental update.")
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
            // If WAL was only partly checkpointed, SQLite replays copied frames when staging opens.
            val sourceWal = File(sourceFile.path + "-wal")
            if (sourceWal.exists() && sourceWal.length() > 0L) sourceWal.copyTo(File(stagingFile.path + "-wal"), overwrite = true)
            deleteSidecar(stagingFile, "-shm"); deleteSidecar(stagingFile, "-journal")
            val database = Room.databaseBuilder(context.applicationContext, ExerciseDatabase::class.java, stagingName)
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
            stagingDb = database
            val dao = database.exerciseDao()
            var afterCount = 0
            database.withTransaction {
                var expected = dao.count()
                for (id in removals) {
                    if (dao.countExercise(id) == 0) throw IOException(
                        "Incremental update expected exercise '$id' in the current library, but it is missing. " +
                            "The library no longer matches its source commit."
                    )
                    deleteExerciseRows(dao, id); expected -= 1
                }
                for (exercise in upserts) {
                    if (dao.countExercise(exercise.id) > 0) deleteExerciseRows(dao, exercise.id) else expected += 1
                    insertExercise(dao, exercise)
                }
                afterCount = dao.count()
                if (afterCount != expected) throw IOException("Incremental update produced $afterCount exercises; expected $expected.")
            }
            onStage("Checking database integrity")
            val sqlite = database.openHelper.readableDatabase
            val integrity = sqlite.query("PRAGMA integrity_check").use { if (it.moveToFirst()) it.getString(0) else "no result" }
            if (integrity != "ok") throw IOException("SQLite integrity check failed: $integrity")
            val foreignKeyViolations = sqlite.query("PRAGMA foreign_key_check").use { it.count }
            if (foreignKeyViolations != 0) throw IOException("SQLite foreign key check found $foreignKeyViolations violation(s).")
            database.close(); stagingDb = null
            onStage("Finalizing database file")
            targetFile.parentFile?.mkdirs()
            try {
                Files.move(stagingFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(stagingFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            deleteSidecar(stagingFile, "-wal"); deleteSidecar(stagingFile, "-journal")
            deleteSidecar(targetFile, "-wal"); deleteSidecar(targetFile, "-journal"); deleteSidecar(targetFile, "-shm")
            GeneratedDatabase(targetName, afterCount, targetFile.length(), Hashing.sha256(targetFile))
        } catch (e: CancellationException) {
            throw e
        } finally {
            if (stagingDb?.isOpen == true) runCatching { stagingDb?.close() }
            context.deleteDatabase(stagingName)
            deleteSidecar(stagingFile, "-wal"); deleteSidecar(stagingFile, "-journal"); deleteSidecar(stagingFile, "-shm")
        }
    }

    /** Flushes WAL through a short-lived connection; failures are non-fatal because applyDelta copies leftover WAL. */
    private fun flushWal(databaseName: String) {
        val connection = try {
            Room.databaseBuilder(context.applicationContext, ExerciseDatabase::class.java, databaseName)
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
        } catch (e: Exception) {
            return
        }
        try {
            connection.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } catch (e: Exception) {
            // Remaining frames are copied alongside the database file.
        } finally {
            runCatching { connection.close() }
        }
    }

    private suspend fun deleteExerciseRows(dao: ExerciseDao, exerciseId: String) {
        dao.deleteImagesFor(exerciseId); dao.deleteInstructionsFor(exerciseId)
        dao.deleteMusclesFor(exerciseId); dao.deleteExercise(exerciseId)
    }

    private suspend fun insertExercise(dao: ExerciseDao, e: SourceExercise) {
        dao.insertExercises(listOf(ExerciseEntity(e.id, e.name, e.level ?: "unknown", e.category ?: "unknown", e.force, e.mechanic, e.equipment)))
        dao.insertMuscles(
            e.primaryMuscles.map { ExerciseMuscleEntity(exerciseId = e.id, muscle = it, isPrimary = true) } +
                e.secondaryMuscles.map { ExerciseMuscleEntity(exerciseId = e.id, muscle = it, isPrimary = false) }
        )
        dao.insertInstructions(e.instructions.mapIndexed { i, text -> ExerciseInstructionEntity(exerciseId = e.id, stepIndex = i, text = text) })
        dao.insertImages(e.images.mapIndexed { i, path -> ExerciseImageEntity(exerciseId = e.id, position = i, path = path) })
    }

    private fun deleteSidecar(file: File, suffix: String) {
        File(file.path + suffix).delete()
    }
}
