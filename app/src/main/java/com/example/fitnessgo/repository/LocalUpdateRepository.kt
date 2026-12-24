package com.example.fitnessgo.repository

import android.content.Context
import com.example.fitnessgo.data.exercises.EXERCISE_SCHEMA_VERSION
import com.example.fitnessgo.data.exercises.ExerciseHolder
import com.example.fitnessgo.gateway.DatasetValidationException
import com.example.fitnessgo.gateway.GatewayLog
import com.example.fitnessgo.gateway.Hashing
import com.example.fitnessgo.gateway.LibraryManifest
import com.example.fitnessgo.gateway.LocalGateway
import com.example.fitnessgo.gateway.SyncOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * App-side update flow:
 *   check -> ask the local gateway what GitHub has
 *   apply -> let the gateway publish, then verify the manifest checksum and switch [ExerciseHolder]
 *
 * The checksum is verified again here, independently of the publisher, before a published
 * database is allowed to become the active library. Any failure leaves the old library active.
 */
class LocalUpdateRepository(
    private val context: Context,
    private val gateway: LocalGateway,
    private val holder: ExerciseHolder,
    private val log: GatewayLog
) : UpdateRepository {
    private val mutex = Mutex()

    override suspend fun localState(): LocalLibraryState = withContext(Dispatchers.IO) {
        val manifest = gateway.readManifest()
        val active = holder.activeInfo
        val activeManifest = manifest?.takeIf {
            active != null &&
                it.libraryVersion == active.libraryVersion &&
                it.databaseFile == active.databaseFile
        }
        val baseline = holder.baseline()
        val count = runCatching { holder.currentCount() }
            .getOrDefault(activeManifest?.exerciseCount ?: 0)
        LocalLibraryState(
            configuredRepo = gateway.sourceRepo(),
            libraryVersion = active?.libraryVersion,
            displayName = active?.let { "Library v${it.libraryVersion}" } ?: "Bundled library",
            exerciseCount = count,
            sourceCommit = active?.sourceCommit ?: baseline.sourceCommit,
            sourceRepo = activeManifest?.sourceRepo ?: active?.sourceRepo ?: baseline.sourceRepo,
            publishedAt = activeManifest?.publishedAt,
            activeManifest = activeManifest,
            lastCheckedAt = gateway.lastCheckedAt()
        )
    }

    override suspend fun checkForUpdates(): CheckOutcome = mutex.withLock {
        withContext(Dispatchers.IO) {
            val repo = gateway.sourceRepo()
            try {
                val check = gateway.check(repo)
                val classification = check.classification
                when {
                    check.updateAvailable && classification != null ->
                        CheckOutcome.Available(repo, check.latest, classification)
                    classification != null ->
                        CheckOutcome.NoDataChange(repo, check.latest, classification, check.message)
                    else ->
                        CheckOutcome.UpToDate(repo, check.latest, check.message)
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

    override suspend fun applyUpdate(onStage: (String) -> Unit): ApplyOutcome = mutex.withLock {
        withContext(Dispatchers.IO) {
            val repo = gateway.sourceRepo()
            try {
                when (val outcome = gateway.sync(repo, onStage)) {
                    is SyncOutcome.AlreadyUpToDate -> {
                        val manifest = outcome.manifest
                        if (manifest == null) {
                            ApplyOutcome.NoUpdate("The library is already up to date.")
                        } else {
                            activate(manifest, alreadyPublished = true, onStage = onStage)
                        }
                    }
                    is SyncOutcome.NoExerciseChanges -> ApplyOutcome.NoUpdate(
                        "The latest commit does not change exercise data; the current library is unchanged."
                    )
                    is SyncOutcome.Published -> activate(outcome.manifest, alreadyPublished = false, onStage = onStage)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DatasetValidationException) {
                log.error("apply", "Update rejected: dataset validation failed; current library unchanged")
                ApplyOutcome.Failed(
                    message = "The new dataset failed validation, so nothing was published. The current library is unchanged.",
                    validationErrors = e.errors
                )
            } catch (e: Exception) {
                val message = friendlyError(e, "Update failed")
                log.error("apply", "Update failed: ${e.message ?: e.javaClass.simpleName}; current library unchanged")
                ApplyOutcome.Failed(message)
            }
        }
    }

    override suspend fun recoverPendingPublication(): ApplyOutcome? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val manifest = gateway.readManifest() ?: return@withContext null
            val active = holder.activeInfo
            if (active != null &&
                active.libraryVersion == manifest.libraryVersion &&
                active.databaseFile == manifest.databaseFile
            ) {
                return@withContext null
            }
            if (active != null && active.libraryVersion > manifest.libraryVersion) {
                return@withContext null
            }
            log.info(
                "recover",
                "Found published library v${manifest.libraryVersion} that is not active; verifying and activating it"
            )
            try {
                activate(manifest, alreadyPublished = true, onStage = {})
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("recover", "Recovery failed: ${e.message ?: e.javaClass.simpleName}")
                ApplyOutcome.Failed(friendlyError(e, "Recovery failed"))
            }
        }
    }

    override fun saveSourceRepo(input: String): String = gateway.setSourceRepo(input)

    override suspend fun recentLogs(maxLines: Int): List<String> = withContext(Dispatchers.IO) {
        gateway.recentLogs(maxLines)
    }

    private suspend fun activate(
        manifest: LibraryManifest,
        alreadyPublished: Boolean,
        onStage: (String) -> Unit
    ): ApplyOutcome {
        val active = holder.activeInfo
        if (alreadyPublished && active != null &&
            active.libraryVersion == manifest.libraryVersion &&
            active.databaseFile == manifest.databaseFile
        ) {
            log.info("apply", "Library v${manifest.libraryVersion} is already active")
            return ApplyOutcome.Applied(manifest, alreadyPublished = true)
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
            log.error(
                "verify",
                "Checksum mismatch for ${manifest.databaseFile}: expected ${manifest.checksum}, actual $actualChecksum"
            )
            gateway.invalidatePublication(manifest)
            return ApplyOutcome.Failed(
                "Checksum verification failed. The update was not applied and the current library is unchanged."
            )
        }
        log.info("verify", "Checksum verified for ${manifest.databaseFile}: sha256=$actualChecksum")

        if (manifest.schemaVersion != EXERCISE_SCHEMA_VERSION) {
            val message = "This update uses database schema v${manifest.schemaVersion}, " +
                "but the app supports v$EXERCISE_SCHEMA_VERSION."
            log.error("verify", message)
            return ApplyOutcome.Failed(message)
        }

        onStage("Switching library")
        return try {
            val info = holder.activate(
                databaseName = manifest.databaseFile,
                libraryVersion = manifest.libraryVersion,
                sourceRepo = manifest.sourceRepo,
                sourceCommit = manifest.sourceCommit,
                schemaVersion = manifest.schemaVersion,
                expectedCount = manifest.exerciseCount
            )
            log.info(
                "apply",
                "Activated library v${info.libraryVersion}: ${manifest.exerciseCount} exercises, " +
                    "sourceCommit=${manifest.sourceCommit}, databaseFile=${manifest.databaseFile}"
            )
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

    private fun friendlyError(error: Exception, prefix: String): String = when (error) {
        is IOException -> error.message ?: "$prefix: the network request failed."
        is IllegalArgumentException -> error.message ?: "$prefix: invalid input."
        else -> "$prefix: ${error.message ?: error.javaClass.simpleName}"
    }
}
