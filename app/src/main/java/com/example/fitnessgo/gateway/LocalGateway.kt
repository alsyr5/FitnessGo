package com.example.fitnessgo.gateway

import android.content.Context
import com.example.fitnessgo.data.exercises.EXERCISE_SCHEMA_VERSION
import com.example.fitnessgo.data.exercises.LibraryBaseline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

class DatasetValidationException(val errors: List<String>) :
    Exception("Dataset validation failed: ${errors.firstOrNull() ?: "unknown error"}")

data class UpdateCheck(
    val updateAvailable: Boolean,
    val latest: RemoteCommit,
    val classification: ChangeClassification?,
    val message: String
)

sealed interface SyncOutcome {
    data class AlreadyUpToDate(val manifest: LibraryManifest?) : SyncOutcome
    data class NoExerciseChanges(
        val remote: RemoteCommit,
        val classification: ChangeClassification
    ) : SyncOutcome
    data class Published(
        val manifest: LibraryManifest,
        val remote: RemoteCommit,
        val classification: ChangeClassification
    ) : SyncOutcome
}

/**
 * The integration gateway, running entirely inside the user's app (no server, no listening port).
 *
 *   GitHubPoller -> compare base...head -> ChangeClassifier -> ExerciseDeltaPlanner
 *                -> per-file download + DatasetValidator -> incremental DatabaseGenerator
 *                -> ManifestPublisher -> local manifest + versioned database file + local log
 *
 * Only exercises changed between the current library's source commit and GitHub's latest commit
 * are fetched and patched. No full database is rebuilt on the device. The repository layer talks
 * only to this facade; this class is the only code that knows how GitHub data becomes a library.
 */
class LocalGateway(
    private val context: Context,
    private val poller: GitHubPoller,
    private val validator: DatasetValidator,
    private val generator: DatabaseGenerator,
    private val publisher: ManifestPublisher,
    private val state: GatewayStateStore,
    private val log: GatewayLog,
    private val baselineProvider: () -> LibraryBaseline
) {
    private val mutex = Mutex()

    fun sourceRepo(): String = state.sourceRepo

    fun setSourceRepo(input: String): String {
        val repo = GatewayConfig.normalizeRepo(input)
            ?: throw IllegalArgumentException("Use owner/name, for example yuhonas/free-exercise-db.")
        if (repo != state.sourceRepo) {
            state.sourceRepo = repo
            log.info("config", "Source repository set to $repo")
        }
        return repo
    }

    fun lastCheckedAt(): String? =
        state.lastCheckedAt()?.takeIf { state.lastCheckedRepo() == state.sourceRepo }

    fun readManifest(): LibraryManifest? {
        val manifest = publisher.read()
        if (manifest == null && publisher.manifestFile.exists()) {
            log.warn("manifest", "A manifest file exists at ${publisher.manifestFile.absolutePath} but could not be parsed")
        }
        return manifest
    }

    fun recentLogs(maxLines: Int): List<String> = log.tail(maxLines)

    /**
     * Polls GitHub, then compares the current library's source commit with GitHub's latest
     * commit touching `exercises/`. It never changes the published or active library.
     */
    suspend fun check(repoInput: String): UpdateCheck = mutex.withLock {
        val repo = GatewayConfig.normalizeRepo(repoInput)
            ?: throw IllegalArgumentException("Invalid repository. Use owner/name.")
        withContext(Dispatchers.IO) {
            log.info("check", "Checking GitHub for the latest commit touching ${GatewayConfig.EXERCISES_PATH}/ in $repo")
            val remote = poller.latestCommit(repo)
            val published = readManifest()
            val baseline = baselineProvider()

            if (published != null && published.sourceRepo == repo && published.sourceCommit == remote.sha) {
                state.recordChecked(repo, remote.sha, Instant.now().toString())
                log.info(
                    "check",
                    "Already up to date: published library v${published.libraryVersion} was built from " +
                        GatewayConfig.shortSha(remote.sha)
                )
                return@withContext UpdateCheck(
                    updateAvailable = false,
                    latest = remote,
                    classification = null,
                    message = "Already up to date with the latest exercise data."
                )
            }

            if (remote.sha == baseline.sourceCommit) {
                state.recordChecked(repo, remote.sha, Instant.now().toString())
                log.info(
                    "check",
                    "Already up to date: the active library already comes from ${GatewayConfig.shortSha(remote.sha)}"
                )
                return@withContext UpdateCheck(
                    updateAvailable = false,
                    latest = remote,
                    classification = null,
                    message = "Already up to date with the latest exercise data."
                )
            }

            val inspection = poller.compareCommits(repo, baseline.sourceCommit, remote.sha)
            val classification = inspection.classification
            state.recordChecked(repo, remote.sha, Instant.now().toString())
            if (classification.needsRebuild) {
                val plan = ExerciseDeltaPlanner.plan(classification.exerciseFiles)
                log.info(
                    "check",
                    "Update available at ${GatewayConfig.shortSha(remote.sha)}: " +
                        "${inspection.comparison.aheadBy} new commit(s), ${classification.describe()}; " +
                        "delta upserts=${plan.upserts.size}, removals=${plan.removals.size}"
                )
                UpdateCheck(
                    updateAvailable = true,
                    latest = remote,
                    classification = classification,
                    message = "New exercise data is available."
                )
            } else {
                log.info(
                    "check",
                    "Commits up to ${GatewayConfig.shortSha(remote.sha)} do not change exercise files " +
                        "(${classification.describe()}); no rebuild needed"
                )
                UpdateCheck(
                    updateAvailable = false,
                    latest = remote,
                    classification = classification,
                    message = "The latest commits do not change exercise data."
                )
            }
        }
    }

    /**
     * Runs the local middleware pipeline. Only exercises changed between base and head are fetched
     * and patched into a copy of the active database. The manifest is written last and atomically,
     * so a failure before that point leaves the previous publication as the only one the app sees.
     */
    suspend fun sync(repoInput: String, onStage: (String) -> Unit = {}): SyncOutcome = mutex.withLock {
        val repo = GatewayConfig.normalizeRepo(repoInput)
            ?: throw IllegalArgumentException("Invalid repository. Use owner/name.")
        withContext(Dispatchers.IO) {
            val startedAt = Instant.now()
            log.info("sync", "Starting local gateway sync for $repo")
            var manifestPublished = false
            try {
                onStage("Contacting GitHub")
                val remote = poller.latestCommit(repo)
                val existing = readManifest()
                if (existing != null && existing.sourceRepo == repo && existing.sourceCommit == remote.sha) {
                    log.info(
                        "sync",
                        "Nothing to do: library v${existing.libraryVersion} was already built from " +
                            GatewayConfig.shortSha(remote.sha)
                    )
                    return@withContext SyncOutcome.AlreadyUpToDate(existing)
                }

                val baseline = baselineProvider()
                if (remote.sha == baseline.sourceCommit) {
                    state.recordChecked(repo, remote.sha, Instant.now().toString())
                    log.info(
                        "sync",
                        "Nothing to do: the active library already comes from ${GatewayConfig.shortSha(remote.sha)}"
                    )
                    return@withContext SyncOutcome.AlreadyUpToDate(null)
                }

                onStage("Comparing commits")
                val inspection = poller.compareCommits(repo, baseline.sourceCommit, remote.sha)
                val classification = inspection.classification
                if (!classification.needsRebuild) {
                    state.recordChecked(repo, remote.sha, Instant.now().toString())
                    log.info(
                        "sync",
                        "Commits up to ${GatewayConfig.shortSha(remote.sha)} do not change exercise files " +
                            "(${classification.describe()}); nothing to publish"
                    )
                    return@withContext SyncOutcome.NoExerciseChanges(remote, classification)
                }

                val plan = ExerciseDeltaPlanner.plan(classification.exerciseFiles)
                if (plan.upserts.isEmpty() && plan.removals.isEmpty()) {
                    throw java.io.IOException("The commit comparison changed exercise files but produced an empty delta.")
                }
                log.info(
                    "delta",
                    "Incremental delta ${GatewayConfig.shortSha(baseline.sourceCommit)}...${GatewayConfig.shortSha(remote.sha)}: " +
                        "upserts=${plan.upserts.size} [${plan.upserts.joinToString(",")}], " +
                        "removals=${plan.removals.size} [${plan.removals.joinToString(",")}]"
                )

                val changedExercises = ArrayList<SourceExercise>(plan.upserts.size)
                val validationErrors = ArrayList<String>()
                for ((index, exerciseFileId) in plan.upserts.withIndex()) {
                    val path = "exercises/$exerciseFileId.json"
                    onStage("Downloading changed exercise ${index + 1}/${plan.upserts.size}")
                    val raw = poller.downloadExerciseFile(repo, remote.sha, path)
                    onStage("Validating changed exercise ${index + 1}/${plan.upserts.size}")
                    val validation = validator.validateExercise(String(raw, Charsets.UTF_8), path)
                    if (validation.isValid) {
                        changedExercises += validation.exercises
                    } else {
                        validationErrors += validation.errors
                    }
                }
                if (validationErrors.isNotEmpty()) {
                    log.error(
                        "validate",
                        "Changed exercise validation failed with ${validationErrors.size} error(s): " +
                            validationErrors.joinToString(" | ")
                    )
                    throw DatasetValidationException(validationErrors)
                }
                log.info(
                    "validate",
                    "Changed exercise files accepted: ${changedExercises.size} to insert/replace, " +
                        "${plan.removals.size} to remove; unchanged exercises are not downloaded or rewritten"
                )

                val nextVersion = maxOf(existing?.libraryVersion ?: 0, baseline.libraryVersion) + 1
                val targetName = "library_v$nextVersion.db"
                onStage("Patching exercise database")
                val generated = generator.applyDelta(
                    sourceDatabaseName = baseline.databaseFile,
                    targetName = targetName,
                    upserts = changedExercises,
                    removals = plan.removals
                ) { stage -> onStage(stage) }
                val targetFile = context.getDatabasePath(targetName)
                val hashAfterBuild = Hashing.sha256(targetFile)
                if (hashAfterBuild != generated.checksum) {
                    throw java.io.IOException("Database checksum changed immediately after it was built.")
                }

                val manifest = LibraryManifest(
                    libraryVersion = nextVersion,
                    schemaVersion = EXERCISE_SCHEMA_VERSION,
                    sourceRepo = repo,
                    sourceCommit = remote.sha,
                    sourceCommitMessage = remote.message,
                    sourceCommittedAt = remote.committedAt,
                    sourceHtmlUrl = remote.htmlUrl,
                    checksum = generated.checksum,
                    databaseFile = targetName,
                    sizeBytes = generated.sizeBytes,
                    exerciseCount = generated.exerciseCount,
                    publishedAt = Instant.now().toString(),
                    changes = LibraryChanges.from(classification)
                )

                onStage("Publishing manifest")
                publisher.publish(manifest)
                manifestPublished = true
                state.recordChecked(repo, remote.sha, manifest.publishedAt)
                log.info(
                    "publish",
                    "Published manifest: libraryVersion=$nextVersion schemaVersion=${manifest.schemaVersion} " +
                        "sourceRepo=$repo sourceCommit=${remote.sha} databaseFile=$targetName " +
                        "sizeBytes=${manifest.sizeBytes} checksum=${manifest.checksum} " +
                        "upserts=${changedExercises.size} removals=${plan.removals.size}"
                )
                log.info(
                    "sync",
                    "Sync finished in ${Duration.between(startedAt, Instant.now()).toMillis()} ms; " +
                        "unchanged exercises kept as-is"
                )
                SyncOutcome.Published(manifest, remote, classification)
            } catch (e: CancellationException) {
                log.warn("sync", "Sync cancelled; current library was not switched")
                throw e
            } catch (e: Exception) {
                val note = if (manifestPublished) {
                    "Manifest was published; the app still has to verify and activate it."
                } else {
                    "No manifest was published and the current library was not changed."
                }
                log.error("sync", "Sync aborted: ${e.javaClass.simpleName}: ${e.message ?: "no message"}. $note")
                throw e
            }
        }
    }

    /**
     * Called by the app-side repository when a published database fails checksum verification.
     * Removes the invalid publication so the next sync rebuilds it instead of reusing it.
     */
    fun invalidatePublication(manifest: LibraryManifest) {
        val current = publisher.read() ?: return
        if (current.libraryVersion != manifest.libraryVersion || current.checksum != manifest.checksum) return
        publisher.delete()
        context.getDatabasePath(manifest.databaseFile).delete()
        log.warn(
            "publish",
            "Invalidated publication libraryVersion=${manifest.libraryVersion}: its database did not match the manifest checksum"
        )
    }
}
