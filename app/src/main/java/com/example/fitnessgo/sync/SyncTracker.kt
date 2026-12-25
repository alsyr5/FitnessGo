package com.example.fitnessgo.sync

/**
 * Keeps local dirty/tombstone metadata in step with user writes. Remote-applied writes must not
 * use this class, which is what prevents an observe -> apply -> upload loop.
 */
class SyncTracker(private val dao: SyncDao) {
    suspend fun markDirty(key: String, localId: Long?, syncId: String) {
        val previous = dao.getRecord(key)
        dao.upsertRecord(
            SyncRecordEntity(
                key = key,
                syncId = syncId,
                localId = localId,
                revision = (previous?.revision ?: 0L) + 1L,
                dirty = true,
                deleted = false
            )
        )
    }

    suspend fun markDeleted(key: String, syncId: String) {
        val previous = dao.getRecord(key)
        dao.upsertRecord(
            SyncRecordEntity(
                key = key,
                syncId = syncId,
                localId = null,
                revision = (previous?.revision ?: 0L) + 1L,
                dirty = true,
                deleted = true
            )
        )
    }

    suspend fun markSelection(localProgramId: Long?, programSyncId: String?) {
        val state = dao.getState()
        if (state?.unresolvedProgramSyncId != null) {
            dao.upsertState(state.copy(unresolvedProgramSyncId = null))
        }
        markDirty(KEY_SELECTION, localProgramId, programSyncId.orEmpty())
    }

    suspend fun markActive(localId: Long?, runId: String) =
        markDirty(KEY_ACTIVE, localId, runId)

    suspend fun markActiveDeleted(runId: String) = markDeleted(KEY_ACTIVE, runId)

    companion object {
        const val KEY_PROFILE = "profile"
        const val KEY_SELECTION = "selection"
        const val KEY_ACTIVE = "active"
        fun program(syncId: String) = "program:$syncId"
        fun history(syncId: String) = "history:$syncId"
    }
}
