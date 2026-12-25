package com.example.fitnessgo.sync

/**
 * Stable, order-independent document fingerprint. Firestore may return a different numeric type
 * or map iteration order than the map that was written, so raw toString() cannot identify echoes.
 */
internal object RemoteFingerprint {
    private const val DELETED = "deleted"

    fun deleted(): String = DELETED

    fun of(value: Any?): String = buildString { appendValue(value) }

    private fun StringBuilder.appendValue(value: Any?) {
        when (value) {
            null -> append('n')
            is Number -> {
                val number = value.toDouble()
                if (number.isFinite() && number == number.toLong().toDouble()) append("i:").append(number.toLong())
                else append("d:").append(number.toString())
            }
            is Boolean -> append("b:").append(value)
            is CharSequence -> append("s:").append(value.length).append(':').append(value)
            is Map<*, *> -> {
                append('{')
                value.entries.sortedBy { it.key.toString() }.forEach { (key, item) ->
                    appendValue(key?.toString())
                    append('=')
                    appendValue(item)
                    append(';')
                }
                append('}')
            }
            is Iterable<*> -> {
                append('[')
                value.forEach {
                    appendValue(it)
                    append(',')
                }
                append(']')
            }
            is Array<*> -> appendValue(value.asList())
            else -> append("o:").append(value.javaClass.name).append(':').append(value)
        }
    }
}

/** Remembers the document contents this device has just written and acknowledged. */
internal class RecentRemoteWrites {
    private val expected = mutableMapOf<String, String>()

    @Synchronized
    fun recordUpsert(path: String, documentId: String, data: Map<String, Any?>) {
        expected[key(path, documentId)] = RemoteFingerprint.of(data)
    }

    @Synchronized
    fun recordDelete(path: String, documentId: String) {
        expected[key(path, documentId)] = RemoteFingerprint.deleted()
    }

    @Synchronized
    fun consume(path: String, documentId: String, actualFingerprint: String): Boolean {
        val key = key(path, documentId)
        val expectedFingerprint = expected[key] ?: return false
        expected.remove(key)
        return expectedFingerprint == actualFingerprint
    }

    private fun key(path: String, documentId: String) = "$path/$documentId"
}

/**
 * Suppresses the first server view and server echoes of this device's own writes. Only a later
 * server-confirmed difference that this device did not write requests another sync.
 */
internal class RemoteSnapshotFilter {
    private var lastServerView: Map<String, String>? = null

    /** A cached view is a free baseline; a later differing server view is a remote change. */
    fun onCacheSnapshot(view: Map<String, String>) {
        if (lastServerView == null) lastServerView = view
    }

    fun onServerSnapshot(
        path: String,
        view: Map<String, String>,
        recentWrites: RecentRemoteWrites
    ): Boolean {
        val previous = lastServerView
        lastServerView = view
        if (previous == null || previous == view) return false

        var remoteChanged = false
        for (documentId in previous.keys + view.keys) {
            val before = previous[documentId] ?: RemoteFingerprint.deleted()
            val after = view[documentId] ?: RemoteFingerprint.deleted()
            if (before == after) continue
            if (!recentWrites.consume(path, documentId, after)) remoteChanged = true
        }
        return remoteChanged
    }
}
