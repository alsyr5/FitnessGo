package com.example.fitnessgo.sync

import android.content.Context
import android.util.Log
import com.example.fitnessgo.auth.GoogleAuthConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.*
import kotlinx.coroutines.*
import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Client-only Cloud Firestore gateway. Every path is below users/{authenticated uid}. */
class FirestoreSyncGateway(private val firestore: FirebaseFirestore) : SyncRemoteGateway {
    private val recentWrites = RecentRemoteWrites()

    private fun user(uid: String): DocumentReference = firestore.collection("users").document(uid)
    private fun programsPath(uid: String) = "users/$uid/programs"
    private fun historyPath(uid: String) = "users/$uid/history"
    private fun statePath(uid: String) = "users/$uid/state"
    private fun programs(uid: String) = user(uid).collection("programs")
    private fun history(uid: String) = user(uid).collection("history")
    private fun state(uid: String) = user(uid).collection("state")

    override suspend fun fetchAll(uid: String): RemoteSnapshot {
        try {
            return coroutineScope {
                // These reads are independent; launching them together removes four round trips.
                val programsRead = async { programs(uid).get(Source.SERVER).await() }
                val historyRead = async { history(uid).get(Source.SERVER).await() }
                val profileRead = async { state(uid).document("profile").get(Source.SERVER).await() }
                val currentRead = async { state(uid).document("currentProgram").get(Source.SERVER).await() }
                val activeRead = async { state(uid).document("activeWorkout").get(Source.SERVER).await() }
                val programs = programsRead.await()
                val history = historyRead.await()
                val profile = profileRead.await()
                val current = currentRead.await()
                val active = activeRead.await()
                RemoteSnapshot(
                    programs.documents.mapNotNull { s -> s.data?.let { FirestoreMappings.programFromMap(it) }?.let { s.id to it } },
                    history.documents.mapNotNull { s -> s.data?.let { FirestoreMappings.historyFromMap(it) }?.let { s.id to it } },
                    profile.data?.let { FirestoreMappings.profileFromMap(it) },
                    current.data?.let { FirestoreMappings.currentProgramFromMap(it) },
                    active.data?.let { FirestoreMappings.activeWorkoutFromMap(it) }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firestore fetch failed", e); throw SyncException.Failed(SYNC_FAILED, e)
        }
    }

    override suspend fun push(uid: String, write: RemoteWrite) {
        try {
            when (write) {
                is RemoteWrite.UpsertProgram -> set(programsPath(uid), programs(uid).document(write.syncId), FirestoreMappings.programToMap(write.document))
                is RemoteWrite.DeleteProgram -> delete(programsPath(uid), programs(uid).document(write.syncId))
                is RemoteWrite.UpsertHistory -> set(historyPath(uid), history(uid).document(write.syncId), FirestoreMappings.historyToMap(write.document))
                is RemoteWrite.UpsertProfile -> set(statePath(uid), state(uid).document("profile"), FirestoreMappings.profileToMap(write.document))
                is RemoteWrite.UpsertCurrentProgram -> set(statePath(uid), state(uid).document("currentProgram"), FirestoreMappings.currentProgramToMap(write.document))
                is RemoteWrite.UpsertActiveWorkout -> set(statePath(uid), state(uid).document("activeWorkout"), FirestoreMappings.activeWorkoutToMap(write.document))
                is RemoteWrite.DeleteActiveWorkout -> delete(statePath(uid), state(uid).document("activeWorkout"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firestore write failed", e); throw SyncException.Failed(SYNC_FAILED, e)
        }
    }

    override fun observeChanges(uid: String, onChange: () -> Unit): Closeable {
        val registrations = mutableListOf<ListenerRegistration>()
        registrations += observeCollection(programs(uid), programsPath(uid), onChange)
        registrations += observeCollection(history(uid), historyPath(uid), onChange)
        registrations += observeCollection(state(uid), statePath(uid), onChange)
        return Closeable { registrations.forEach { it.remove() } }
    }

    private suspend fun set(path: String, document: DocumentReference, data: Map<String, Any?>) {
        document.set(data).await()
        recentWrites.recordUpsert(path, document.id, data)
    }

    private suspend fun delete(path: String, document: DocumentReference) {
        document.delete().await()
        recentWrites.recordDelete(path, document.id)
    }

    private fun observeCollection(collection: Query, path: String, onChange: () -> Unit): ListenerRegistration {
        val filter = RemoteSnapshotFilter()
        return collection.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            if (snapshot.metadata.hasPendingWrites()) return@addSnapshotListener
            val view = snapshot.documents.associate { it.id to RemoteFingerprint.of(it.data) }
            // A cache snapshot never triggers sync, but it lets the first server view be compared
            // against what this device saw last. Without a cache, that first server view is baseline.
            if (snapshot.metadata.isFromCache) {
                filter.onCacheSnapshot(view)
                return@addSnapshotListener
            }
            if (filter.onServerSnapshot(path, view, recentWrites)) onChange()
        }
    }

    companion object {
        private const val TAG = "FirestoreSyncGateway"
        const val SYNC_FAILED = "Cloud sync couldn't finish. Check your connection and try again."

        fun create(context: Context): SyncRemoteGateway? {
            if (!GoogleAuthConfig.hasFirebaseOptions(context)) return null
            return runCatching {
                (FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context))
                    ?.let { FirestoreSyncGateway(FirebaseFirestore.getInstance(it)) }
            }.onFailure { Log.w(TAG, "Cloud Firestore is not available", it) }.getOrNull()
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        task.exception?.let { continuation.resumeWithException(it) } ?: continuation.resume(task.result)
    }
}
