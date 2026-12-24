package com.example.fitnessgo.gateway

/**
 * Fixed configuration for the on-device gateway. Nothing in here is secret:
 * the public GitHub API is used without a token, which keeps credentials out of the APK.
 */
object GatewayConfig {
    const val DEFAULT_REPO = "yuhonas/free-exercise-db"
    const val EXERCISES_PATH = "exercises"
    const val DATASET_PATH = "dist/exercises.json"
    const val API_BASE_URL = "https://api.github.com"
    const val RAW_BASE_URL = "https://raw.githubusercontent.com"
    const val USER_AGENT = "FitnessGO-Android-LocalGateway"
    const val API_VERSION = "2022-11-28"
    const val CONNECT_TIMEOUT_MS = 15_000
    const val READ_TIMEOUT_MS = 30_000
    const val MAX_API_RESPONSE_BYTES = 8 * 1024 * 1024
    const val MAX_EXERCISE_FILE_BYTES = 1024 * 1024
    const val MAX_EXERCISES = 10_000
    const val BUNDLED_SOURCE_REPO = "yuhonas/free-exercise-db"
    const val BUNDLED_SOURCE_COMMIT = "a304abf2afcf2d2e89db658431f2a1ae52b5ebf1"
    const val BUNDLED_DATABASE_FILE = "exercises_v1.db"

    private val REPO_PATTERN =
        Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})/[A-Za-z0-9._-]{1,100}$")

    /** Accepts `owner/name` only, so user input can never alter the API URL path. */
    fun normalizeRepo(input: String): String? {
        val repo = input.trim().trimEnd('/')
        val parts = repo.split('/')
        if (parts.size != 2 || parts.any { it == "." || it == ".." }) return null
        return repo.takeIf { REPO_PATTERN.matches(it) }
    }

    fun shortSha(sha: String): String = if (sha.length > 10) sha.take(10) else sha
}
