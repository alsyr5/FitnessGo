package com.example.fitnessgo.sync

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Device-wide cloud-sync ownership and bookkeeping. It deliberately contains no tokens:
 * Firebase Authentication owns credentials.
 */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val id: Int = 1,
    val ownerUid: String? = null,
    val unresolvedProgramSyncId: String? = null,
    val lastSyncedAt: Long? = null
)

/**
 * Dirty/tombstone metadata for each aggregate. The aggregate itself remains in its normal table.
 * Keys are "program:<uuid>", "history:<uuid>", "profile", "selection", or "active".
 */
@Entity(tableName = "sync_record", indices = [Index("dirty")])
data class SyncRecordEntity(
    @PrimaryKey val key: String,
    val syncId: String,
    val localId: Long? = null,
    val revision: Long = 0,
    val dirty: Boolean = false,
    val deleted: Boolean = false,
    val syncedAt: Long? = null
)
