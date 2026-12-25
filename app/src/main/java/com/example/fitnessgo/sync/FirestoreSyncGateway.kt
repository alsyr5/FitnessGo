package com.example.fitnessgo.sync

import android.content.Context
import android.util.Log
import com.example.fitnessgo.auth.GoogleAuthConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Client-only Cloud Firestore gateway. Every path is below users/{authenticated uid}. */
class FirestoreSyncGateway(private val firestore: FirebaseFirestore) : SyncRemoteGateway {
    private fun user(uid: String): DocumentReference = firestore.collection("users").document(uid)
    private fun programs(uid: String) = user(uid).collection("programs")
    private fun history(uid: String) = user(uid).collection("history")
    private fun state(uid: String) = user(uid).collection("state")

    override suspend fun fetchAll(uid: String): RemoteSnapshot {
        try {
            val programs = programs(uid).get(Source.SERVER).await()
            val history = history(uid).get(Source.SERVER).await()
            val profile = state(uid).document("profile").get(Source.SERVER).await()
            val current = state(uid).document("currentProgram").get(Source.SERVER).await()
            val active = state(uid).document("activeWorkout").get(Source.SERVER).await()
            return RemoteSnapshot(
                programs = programs.documents.mapNotNull { snapshot ->
                    snapshot.data?.let { FirestoreMappings.programFromMap(it) }
                        ?.let { snapshot.id to it }
                },
                history = history.documents.mapNotNull { snapshot ->
                    snapshot.data?.let { FirestoreMappings.historyFromMap(it) }
                        ?.let { snapshot.id to it }
                },
                profile = profile.data?.let { FirestoreMappings.profileFromMap(it) },
                currentProgram = current.data?.let { FirestoreMappings.currentProgramFromMap(it) },
                activeWorkout = active.data?.let { FirestoreMappings.activeWorkoutFromMap(it) }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firestore fetch failed", e)
            throw SyncException.Failed(SYNC_FAILED, e)
        }
    }

    override suspend fun push(uid: String, write: RemoteWrite) {
        try {
            when (write) {
                is RemoteWrite.UpsertProgram ->
                    programs(uid).document(write.syncId).set(FirestoreMappings.programToMap(write.document)).await()
                is RemoteWrite.DeleteProgram ->
                    programs(uid).document(write.syncId).delete().await()
                is RemoteWrite.UpsertHistory ->
                    history(uid).document(write.syncId).set(FirestoreMappings.historyToMap(write.document)).await()
                is RemoteWrite.UpsertProfile ->
                    state(uid).document("profile").set(FirestoreMappings.profileToMap(write.document)).await()
                is RemoteWrite.UpsertCurrentProgram ->
                    state(uid).document("currentProgram").set(FirestoreMappings.currentProgramToMap(write.document)).await()
                is RemoteWrite.UpsertActiveWorkout ->
                    state(uid).document("activeWorkout").set(FirestoreMappings.activeWorkoutToMap(write.document)).await()
                is RemoteWrite.DeleteActiveWorkout ->
                    state(uid).document("activeWorkout").delete().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firestore write failed", e)
            throw SyncException.Failed(SYNC_FAILED, e)
        }
    }

    override fun observeChanges(uid: String, onChange: () -> Unit): Closeable {
        val registrations = mutableListOf<ListenerRegistration>()
        fun listen(registration: ListenerRegistration) {
            registrations += registration
        }
        listen(programs(uid).addSnapshotListener { _, error -> if (error == null) onChange() })
        listen(history(uid).addSnapshotListener { _, error -> if (error == null) onChange() })
        listen(state(uid).addSnapshotListener { _, error -> if (error == null) onChange() })
        return Closeable { registrations.forEach { it.remove() } }
    }

    companion object {
        private const val TAG = "FirestoreSyncGateway"
        const val SYNC_FAILED = "Cloud sync couldn't finish. Check your connection and try again."

        fun create(context: Context): SyncRemoteGateway? {
            if (!GoogleAuthConfig.hasFirebaseOptions(context)) return null
            return runCatching {
                val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
                app?.let { FirestoreSyncGateway(FirebaseFirestore.getInstance(it)) }
            }.onFailure { Log.w(TAG, "Cloud Firestore is not available", it) }.getOrNull()
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        val exception = task.exception
        if (exception != null) continuation.resumeWithException(exception)
        else continuation.resume(task.result)
    }
}
