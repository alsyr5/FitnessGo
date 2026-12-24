package com.example.fitnessgo.gateway

data class CommitInspection(
    val comparison: CommitComparison,
    val classification: ChangeClassification
)

/**
 * Domain-facing side of the GitHub API: asks which commit last touched `exercises/`,
 * compares it with the commit the current library was built from, and downloads only the
 * individual exercise files that changed.
 */
class GitHubPoller(private val api: GitHubApiClient, private val log: GatewayLog) {

    suspend fun latestCommit(repo: String): RemoteCommit = api.latestCommit(repo)

    suspend fun compareCommits(repo: String, baseSha: String, headSha: String): CommitInspection {
        val comparison = api.compareCommits(repo, baseSha, headSha)
        if (comparison.status != "ahead") {
            throw GitHubApiException(
                "Cannot apply an incremental update: the target repository is '${comparison.status.ifBlank { "unknown" }}' " +
                    "relative to the library's source commit ${GatewayConfig.shortSha(baseSha)} " +
                    "(${comparison.aheadBy} ahead, ${comparison.behindBy} behind). " +
                    "Use a repository or fork that contains the current library's source commit in its history."
            )
        }
        val classification = ChangeClassifier.classify(comparison.files)
        log.info(
            "classify",
            "Compare ${GatewayConfig.shortSha(baseSha)}...${GatewayConfig.shortSha(headSha)}: " +
                "${comparison.aheadBy} commit(s), ${comparison.files.size} changed file(s): " +
                "${classification.describe()}; rebuildNeeded=${classification.needsRebuild}"
        )
        if (comparison.filesTruncated || comparison.files.size >= 300) {
            throw GitHubApiException(
                "GitHub's commit comparison is limited to 300 files. " +
                    "The library is too far behind for an incremental update."
            )
        }
        return CommitInspection(comparison, classification)
    }

    suspend fun downloadExerciseFile(repo: String, sha: String, path: String): ByteArray =
        api.downloadRawFile(repo, sha, path, GatewayConfig.MAX_EXERCISE_FILE_BYTES)
}
