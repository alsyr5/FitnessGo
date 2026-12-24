package com.example.fitnessgo.gateway

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A problem reported by GitHub (bad request, rate limit, missing repository, ...). */
class GitHubApiException(message: String) : IOException(message)

/** The device could not reach GitHub at all. */
class GatewayNetworkException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Thin GitHub REST API client for the local gateway.
 *
 * REST API (api.github.com):
 *   GET /repos/{owner}/{repo}/commits?path=exercises&per_page=1   -> latest data commit
 *   GET /repos/{owner}/{repo}/compare/{base}...{head}            -> files changed since base
 * Raw content (raw.githubusercontent.com):
 *   GET /{owner}/{repo}/{sha}/exercises/{id}.json                -> one changed exercise
 *
 * No token is embedded in the APK. The public API allows 60 requests per hour per IP.
 */
class GitHubApiClient(
    private val log: GatewayLog,
    private val apiBase: String = GatewayConfig.API_BASE_URL,
    private val rawBase: String = GatewayConfig.RAW_BASE_URL
) {

    suspend fun latestCommit(repo: String): RemoteCommit = withContext(Dispatchers.IO) {
        val normalized = requireRepo(repo)
        val url = URL(
            "${apiBase.trimEnd('/')}/repos/$normalized/commits" +
                "?path=${GatewayConfig.EXERCISES_PATH}&per_page=1"
        )
        val response = get(url, "application/vnd.github+json", GatewayConfig.MAX_API_RESPONSE_BYTES)
        val array = try {
            JSONArray(String(response.body, Charsets.UTF_8))
        } catch (e: JSONException) {
            throw GitHubApiException("GitHub returned an unexpected commits response.")
        }
        if (array.length() == 0) {
            throw GitHubApiException("No commits touch '${GatewayConfig.EXERCISES_PATH}' in $normalized yet.")
        }
        val item = array.optJSONObject(0)
            ?: throw GitHubApiException("GitHub returned an unexpected commits response.")
        val sha = item.optString("sha")
        if (sha.isBlank()) throw GitHubApiException("GitHub's response did not include a commit SHA.")
        val commit = parseCommit(item, sha)
        log.info(
            "github",
            "Latest commit touching ${GatewayConfig.EXERCISES_PATH}/ in $normalized: " +
                "${commit.sha} (${commit.committedAt ?: "date unknown"})"
        )
        commit
    }

    suspend fun compareCommits(repo: String, baseSha: String, headSha: String): CommitComparison =
        withContext(Dispatchers.IO) {
            val normalized = requireRepo(repo)
            requireSha(baseSha, "base")
            requireSha(headSha, "head")
            val url = URL("${apiBase.trimEnd('/')}/repos/$normalized/compare/$baseSha...$headSha")
            val response = get(url, "application/vnd.github+json", GatewayConfig.MAX_API_RESPONSE_BYTES)
            val json = try {
                JSONObject(String(response.body, Charsets.UTF_8))
            } catch (e: JSONException) {
                throw GitHubApiException("GitHub returned an unexpected comparison response.")
            }
            val filesJson = json.optJSONArray("files") ?: JSONArray()
            val files = ArrayList<ChangedFile>(filesJson.length())
            for (i in 0 until filesJson.length()) {
                val file = filesJson.optJSONObject(i) ?: continue
                val filename = file.optString("filename")
                if (filename.isBlank()) continue
                files += ChangedFile(
                    filename = filename,
                    status = file.optString("status").takeIf { it.isNotBlank() } ?: "modified",
                    previousFilename = nullableString(file, "previous_filename")
                )
            }
            val comparison = CommitComparison(
                status = json.optString("status"),
                aheadBy = json.optInt("ahead_by", 0),
                behindBy = json.optInt("behind_by", 0),
                totalCommits = json.optInt("total_commits", 0),
                files = files,
                filesTruncated = json.optBoolean("files_truncated", false)
            )
            log.info(
                "github",
                "Comparison ${GatewayConfig.shortSha(baseSha)}...${GatewayConfig.shortSha(headSha)}: " +
                    "status=${comparison.status.ifBlank { "unknown" }}, ahead_by=${comparison.aheadBy}, " +
                    "total_commits=${comparison.totalCommits}, files=${comparison.files.size}"
            )
            comparison
        }

    suspend fun downloadRawFile(repo: String, sha: String, path: String, maxBytes: Int): ByteArray =
        withContext(Dispatchers.IO) {
            val normalized = requireRepo(repo)
            requireSha(sha, "commit")
            if (!EXERCISE_PATH_PATTERN.matches(path)) {
                throw GitHubApiException("Unexpected exercise file path: $path")
            }
            val url = URL("${rawBase.trimEnd('/')}/$normalized/$sha/$path")
            val response = get(url, "application/json", maxBytes)
            val sha256 = Hashing.sha256(response.body)
            log.info(
                "github",
                "Downloaded $path at ${GatewayConfig.shortSha(sha)}: " +
                    "${response.body.size} bytes, sha256=$sha256"
            )
            response.body
        }

    private fun requireRepo(repo: String): String =
        GatewayConfig.normalizeRepo(repo)
            ?: throw GitHubApiException("Invalid GitHub repository. Use owner/name.")

    private fun requireSha(sha: String, label: String) {
        if (!SHA_PATTERN.matches(sha)) throw GitHubApiException("Invalid $label commit SHA.")
    }

    private fun parseCommit(json: JSONObject, sha: String): RemoteCommit {
        val commit = json.optJSONObject("commit")
        val message = nullableString(commit, "message") ?: "(no commit message)"
        val committer = commit?.optJSONObject("committer") ?: commit?.optJSONObject("author")
        return RemoteCommit(
            sha = sha,
            message = message,
            committedAt = nullableString(committer, "date"),
            htmlUrl = nullableString(json, "html_url")
        )
    }

    private fun nullableString(json: JSONObject?, key: String): String? {
        if (json == null || !json.has(key) || json.isNull(key)) return null
        return json.optString(key).takeIf { it.isNotBlank() }
    }

    private fun get(url: URL, accept: String, maxBytes: Int): HttpResult {
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = GatewayConfig.CONNECT_TIMEOUT_MS
            readTimeout = GatewayConfig.READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", GatewayConfig.USER_AGENT)
            if (url.host.equals("api.github.com", ignoreCase = true)) {
                setRequestProperty("X-GitHub-Api-Version", GatewayConfig.API_VERSION)
            }
        }
        try {
            val code = connection.responseCode
            val stream: InputStream? = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { readLimited(it, maxBytes) } ?: ByteArray(0)
            val remaining = connection.getHeaderField("X-RateLimit-Remaining")
            val reset = connection.getHeaderField("X-RateLimit-Reset")
            log.info(
                "http",
                "GET $url -> HTTP $code, ${body.size} bytes" +
                    (remaining?.let { ", rate-limit remaining $it" } ?: "")
            )
            if (code !in 200..299) {
                throw GitHubApiException(describeHttpError(code, body, remaining, reset))
            }
            return HttpResult(code, body)
        } catch (e: GatewayNetworkException) {
            log.warn("http", "GET $url failed: ${e.message}")
            throw e
        } catch (e: GitHubApiException) {
            throw e
        } catch (e: IOException) {
            log.warn("http", "GET $url failed: ${e.javaClass.simpleName}: ${e.message}")
            throw GatewayNetworkException(
                "Could not reach GitHub. Check your internet connection and try again.",
                e
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) {
                throw GatewayNetworkException(
                    "GitHub's response exceeded the ${limit / (1024 * 1024)} MB safety limit."
                )
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun describeHttpError(
        code: Int,
        body: ByteArray,
        remaining: String?,
        reset: String?
    ): String {
        val apiMessage = try {
            val text = String(body, Charsets.UTF_8)
            if (text.isBlank()) null else JSONObject(text).optString("message").takeIf { it.isNotBlank() }
        } catch (e: JSONException) {
            null
        }
        return when {
            (code == 403 || code == 429) && remaining == "0" -> {
                val whenText = reset?.toLongOrNull()?.let { epoch ->
                    val local = Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault())
                    " Try again after ${RESET_FORMAT.format(local)}."
                } ?: " Try again later."
                "GitHub API rate limit reached (60 requests per hour without a token).$whenText"
            }
            code == 404 -> "GitHub repository, commit or comparison was not found. " +
                "For a fork, make sure it still contains the current library's source commit."
            code == 401 -> "GitHub repository was not found (it may be private or renamed)."
            code == 409 -> "GitHub repository is empty."
            else -> {
                val detail = apiMessage?.take(180)?.let { ": $it" } ?: ""
                "GitHub request failed with HTTP $code$detail"
            }
        }
    }

    private data class HttpResult(val code: Int, val body: ByteArray)

    companion object {
        private val SHA_PATTERN = Regex("^[0-9a-fA-F]{7,64}$")
        private val EXERCISE_PATH_PATTERN =
            Regex("^exercises/[A-Za-z0-9][A-Za-z0-9_.-]*\\.json$")
        private val RESET_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
