package com.example.fitnessgo.gateway

import android.content.Context

/** Small persistent state that belongs to the gateway, not to the user databases. */
class GatewayStateStore(context: Context) {
    private val prefs = context.getSharedPreferences("local_gateway_state", Context.MODE_PRIVATE)

    var sourceRepo: String
        get() = prefs.getString(KEY_REPO, GatewayConfig.DEFAULT_REPO) ?: GatewayConfig.DEFAULT_REPO
        set(value) {
            prefs.edit().putString(KEY_REPO, value).commit()
        }

    fun recordChecked(repo: String, sha: String, checkedAt: String) {
        prefs.edit()
            .putString(KEY_CHECKED_REPO, repo)
            .putString(KEY_CHECKED_COMMIT, sha)
            .putString(KEY_CHECKED_AT, checkedAt)
            .commit()
    }

    fun lastCheckedAt(): String? = prefs.getString(KEY_CHECKED_AT, null)
    fun lastCheckedRepo(): String? = prefs.getString(KEY_CHECKED_REPO, null)

    companion object {
        private const val KEY_REPO = "source_repo"
        private const val KEY_CHECKED_REPO = "checked_repo"
        private const val KEY_CHECKED_COMMIT = "checked_commit"
        private const val KEY_CHECKED_AT = "checked_at"
    }
}
