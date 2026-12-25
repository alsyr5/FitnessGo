package com.example.fitnessgo.ui.profile

import com.example.fitnessgo.sync.SyncUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncUiModelsTest {
    @Test
    fun signedOutHidesCloudUiAndProgress() {
        assertEquals(CloudSyncCardUi.Hidden, SyncUiState.SignedOut.toCloudSyncCardUi(actionBusy = false))
        assertNull(SyncUiState.SignedOut.toCloudStatusUi())
        assertNull(SyncUiState.NotLinked("uid").toCloudStatusUi())
    }

    @Test
    fun unlinkedAndOtherAccountExposeOnlyTheirRequestedUid() {
        assertEquals(
            CloudSyncCardUi.NotLinked("uid", busy = true),
            SyncUiState.NotLinked("uid").toCloudSyncCardUi(actionBusy = true)
        )
        assertEquals(
            CloudSyncCardUi.OtherAccount("new-uid", busy = false),
            SyncUiState.OtherAccount("new-uid", "old-uid").toCloudSyncCardUi(actionBusy = false)
        )
    }

    @Test
    fun linkedStatesMapToReadableTitlesAndActionAvailability() {
        val running = SyncUiState.Linked("uid", true, 3, 1000L, null).toCloudSyncCardUi(false)
        assertTrue(running is CloudSyncCardUi.Linked)
        running as CloudSyncCardUi.Linked
        assertEquals("Syncing…", running.title)
        assertEquals("3 pending changes", running.detail)
        assertFalse(running.actionEnabled)

        val waiting = SyncUiState.Linked("uid", false, 1, 1000L, null).toCloudSyncCardUi(false)
        waiting as CloudSyncCardUi.Linked
        assertEquals("Saved on this device — waiting to sync", waiting.title)
        assertEquals("1 pending change", waiting.detail)
        assertTrue(waiting.actionEnabled)

        val failed = SyncUiState.Linked("uid", false, 0, null, "Couldn't sync").toCloudSyncCardUi(false)
        failed as CloudSyncCardUi.Linked
        assertEquals("Sync failed", failed.title)
        assertEquals("Couldn't sync", failed.detail)
        assertEquals("Retry sync", failed.actionLabel)
        assertTrue(failed.isError)

        val upToDate = SyncUiState.Linked("uid", false, 0, 1000L, null).toCloudSyncCardUi(false)
        upToDate as CloudSyncCardUi.Linked
        assertEquals("Up to date", upToDate.title)
        assertEquals("Sync now", upToDate.actionLabel)
        assertTrue(upToDate.lastSyncedLabel!!.startsWith("Last synced "))
    }

    @Test
    fun progressOnlyShowsActionForFailedOrPendingLinkedWork() {
        val pending = SyncUiState.Linked("uid", false, 2, null, null).toCloudStatusUi()!!
        assertEquals("Cloud sync · Saved here, waiting to sync", pending.label)
        assertEquals("Sync now", pending.actionLabel)
        assertTrue(pending.actionEnabled)

        val failed = SyncUiState.Linked("uid", false, 0, null, "failure").toCloudStatusUi()!!
        assertEquals("Cloud sync · Failed", failed.label)
        assertEquals("Retry", failed.actionLabel)
        assertTrue(failed.isError)

        val current = SyncUiState.Linked("uid", false, 0, 1000L, null).toCloudStatusUi()!!
        assertEquals("Cloud sync · Up to date", current.label)
        assertNull(current.actionLabel)
        assertFalse(current.isError)
    }
}
