package com.example.fitnessgo.repository

import android.content.Context
import com.example.fitnessgo.data.exercises.EXERCISE_SCHEMA_VERSION
import com.example.fitnessgo.data.exercises.ExerciseHolder
import com.example.fitnessgo.gateway.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*
import java.io.IOException

/** App-side update flow. The checksum is verified here again before a database becomes active. */
class UpdateRepository(
    private val context: Context,
    private val gateway: LocalGateway,
    private val holder: ExerciseHolder,
    private val log: GatewayLog
) {
    private val mutex = Mutex()

    suspend fun localState(): LocalLibraryState = withContext(Dispatchers.IO) {
        val manifest = gateway.readManifest()
        val active = holder.activeInfo
        val activeManifest = manifest?.takeIf(::isActive)
        val baseline = holder.baseline()
        val count = runCatching { holder.currentCount() }.getOrDefault(activeManifest?.exerciseCount ?: 0)
        LocalLibraryState(
            gateway.sourceRepo(), active?.libraryVersion, active?.let { "Library v${it.libraryVersion}" } ?: "Bundled library",
            count, active?.sourceCommit ?: baseline.sourceCommit,
            activeManifest?.sourceRepo ?: active?.sourceRepo ?: baseline.sourceRepo,
            activeManifest?.publishedAt, activeManifest, gateway.lastCheckedAt()
        )
    }

    suspend fun checkForUpdates(): CheckOutcome = mutex.withLock {
        withContext(Dispatchers.IO) {
            val repo = gateway.sourceRepo()
            try {
                val check = gateway.check(repo)
                val classification = check.classification
                when {
                    check.updateAvailable && classification != null -> CheckOutcome.Available(repo, check.latest, classification)
                    classification != null -> CheckOutcome.NoDataChange(repo, check.latest, classification, check.message)
                    else -> CheckOutcome.UpToDate(repo, check.latest, check.message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = friendlyError(e, "Update check failed")
                log.warn("check", "Update check failed: $message")
                CheckOutcome.Failed(message)
            }
        }
    }

    suspend fun applyUpdate(onStage: (String) -> Unit = {}): ApplyOutcome = mutex.withLock {
        withContext(Dispatchers.IO) {
            val repo = gateway.sourceRepo()
            try {
                when (val outcome = gateway.sync(repo, onStage)) {
                    is SyncOutcome.AlreadyUpToDate -> outcome.manifest?.let { activate(it, true, onStage) }
                        ?: ApplyOutcome.NoUpdate("The library is already up to date.")
                    is SyncOutcome.NoExerciseChanges ->
                        ApplyOutcome.NoUpdate("The latest commit does not change exercise data; the current library is unchanged.")
                    is SyncOutcome.Published -> activate(outcome.manifest, false, onStage)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DatasetValidationException) {
                log.error("apply", "Update rejected: dataset validation failed; current library unchanged")
                ApplyOutcome.Failed(
                    "The new dataset failed validation, so nothing was published. The current library is unchanged.", e.errors
                )
            } catch (e: Exception) {
                val message = friendlyError(e, "Update failed")
                log.error("apply", "Update failed: ${e.message ?: e.javaClass.simpleName}; current library unchanged")
                ApplyOutcome.Failed(message)
            }
        }
    }

    suspend fun recoverPendingPublication(): ApplyOutcome? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val manifest = gateway.readManifest() ?: return@withContext null
            val active = holder.activeInfo
            if (isActive(manifest) || (active != null && active.libraryVersion > manifest.libraryVersion)) return@withContext null
            log.info("recover", "Found published library v${manifest.libraryVersion} that is not active; verifying and activating it")
            try {
                activate(manifest, true) {}
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("recover", "Recovery failed: ${e.message ?: e.javaClass.simpleName}")
                ApplyOutcome.Failed(friendlyError(e, "Recovery failed"))
            }
        }
    }

    fun saveSourceRepo(input: String): String = gateway.setSourceRepo(input)

    suspend fun recentLogs(maxLines: Int = 40): List<String> = withContext(Dispatchers.IO) { gateway.recentLogs(maxLines) }

    private suspend fun activate(manifest: LibraryManifest, alreadyPublished: Boolean, onStage: (String) -> Unit): ApplyOutcome {
        if (alreadyPublished && isActive(manifest)) {
            log.info("apply", "Library v${manifest.libraryVersion} is already active")
            return ApplyOutcome.Applied(manifest, true)
        }
        onStage("Verifying checksum")
        val file = context.getDatabasePath(manifest.databaseFile)
        if (!file.exists()) {
            val message = "The published database ${manifest.databaseFile} is missing. Nothing was switched."
            log.error("verify", message)
            return ApplyOutcome.Failed(message)
        }
        val actualChecksum = Hashing.sha256(file)
        if (actualChecksum != manifest.checksum) {
            log.error("verify", "Checksum mismatch for ${manifest.databaseFile}: expected ${manifest.checksum}, actual $actualChecksum")
            gateway.invalidatePublication(manifest)
            return ApplyOutcome.Failed("Checksum verification failed. The update was not applied and the current library is unchanged.")
        }
        log.info("verify", "Checksum verified for ${manifest.databaseFile}: sha256=$actualChecksum")
        if (manifest.schemaVersion != EXERCISE_SCHEMA_VERSION) {
            val message = "This update uses database schema v${manifest.schemaVersion}, but the app supports v$EXERCISE_SCHEMA_VERSION."
            log.error("verify", message)
            return ApplyOutcome.Failed(message)
        }
        onStage("Switching library")
        return try {
            holder.activate(manifest.databaseFile, manifest.libraryVersion, manifest.sourceRepo, manifest.sourceCommit,
                manifest.schemaVersion, manifest.exerciseCount)
            log.info("apply", "Activated library v${manifest.libraryVersion}: ${manifest.exerciseCount} exercises, " +
                "sourceCommit=${manifest.sourceCommit}, databaseFile=${manifest.databaseFile}")
            ApplyOutcome.Applied(manifest, alreadyPublished)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = "The updated database could not be opened, so the current library is unchanged. " +
                (e.message ?: e.javaClass.simpleName)
            log.error("apply", message)
            ApplyOutcome.Failed(message)
        }
    }

    private fun isActive(manifest: LibraryManifest): Boolean {
        val active = holder.activeInfo ?: return false
        return active.libraryVersion == manifest.libraryVersion && active.databaseFile == manifest.databaseFile
    }

    private fun friendlyError(error: Exception, prefix: String): String = when (error) {
        is IOException -> error.message ?: "$prefix: the network request failed."
        is IllegalArgumentException -> error.message ?: "$prefix: invalid input."
        else -> "$prefix: ${error.message ?: error.javaClass.simpleName}"
    }
}
