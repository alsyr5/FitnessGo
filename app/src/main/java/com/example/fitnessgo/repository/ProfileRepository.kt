package com.example.fitnessgo.repository

import androidx.room.withTransaction
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.data.user.UserProfileEntity
import com.example.fitnessgo.sync.SyncTracker
import kotlinx.coroutines.flow.Flow

/** Height/weight storage shared by the Account profile card and cloud sync. */
class ProfileRepository(private val database: UserDatabase) {
    private val dao = database.profileDao()
    private val sync = SyncTracker(database.syncDao())

    fun observeProfile(): Flow<UserProfileEntity?> = dao.observeProfile()

    suspend fun save(heightCm: Double?, weightKg: Double?) {
        database.withTransaction {
            dao.save(UserProfileEntity(heightCm = heightCm, weightKg = weightKg))
            sync.markDirty(SyncTracker.KEY_PROFILE, 1, "")
        }
    }
}
