package com.example.fitnessgo.gateway

data class RemoteCommit(
    val sha: String,
    val message: String,
    val committedAt: String?,
    val htmlUrl: String?
)

data class ChangedFile(
    val filename: String,
    val status: String,
    val previousFilename: String? = null
)

/** Result of GitHub's compare endpoint for `base...head`, including every changed file. */
data class CommitComparison(
    val status: String,
    val aheadBy: Int,
    val behindBy: Int,
    val totalCommits: Int,
    val files: List<ChangedFile>,
    val filesTruncated: Boolean
)
