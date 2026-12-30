package com.meloberry.android.ui.sync

import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.SyncOutcome
import com.meloberry.android.domain.usecase.PairAndSyncDesktopUseCase
import com.meloberry.android.fakes.FakeLanSyncRepository
import com.meloberry.android.fakes.FakePackageRepository
import com.meloberry.android.fakes.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun pairViaLinkAndTogglePinUpdateStateAndMessages() = runTest {
        val syncRepo = FakeLanSyncRepository()
        val pkgRepo = FakePackageRepository()
        val fp = "a".repeat(64)
        syncRepo.pairResult = Result.success(
            PairedDesktop("Dev1", "Workstation", "192.168.1.9", 47821, fp)
        )
        syncRepo.syncOutcome = SyncOutcome.Success(
            telemetryUploaded = 1,
            examsSynced = 0,
            refreshedPinnedSessions = 0,
            catalogCount = 1
        )
        val session = RemoteCatalogSession("S1", "Cardiology", null, "Med", "Heart", 1, 5, null, "h1")
        syncRepo.pinResult = Result.success(
            PackageImportResult(
                pkg = StudyPackage("S1", "session", "Cardiology", "", PackageOrigin.LAN_PINNED, "h1", "/p", null, null, 1, 1, 5, false, 1L),
                sessions = emptyList()
            )
        )

        val vm = SyncViewModel(syncRepo, pkgRepo, PairAndSyncDesktopUseCase(syncRepo))
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }

        vm.pairWithLink("invalid-link")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.userMessages.size)
        assertTrue(vm.uiState.value.userMessages.first().isError)
        vm.onMessageShown(vm.uiState.value.userMessages.first().id)

        vm.pairWithLink("meloberry://pair?v=1&host=192.168.1.9&port=47821&pin=123456&fp=$fp&name=Workstation")
        advanceUntilIdle()
        assertEquals("Workstation", vm.uiState.value.pairedDesktop?.serverName)
        assertFalse(vm.uiState.value.userMessages.last().isError)

        vm.togglePin(session, isCurrentlyPinned = false)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.userMessages.last().text.contains("Pinned"))

        vm.togglePin(session, isCurrentlyPinned = true)
        advanceUntilIdle()
        assertEquals(listOf("S1"), syncRepo.unpinnedSessionIds)

        collectJob.cancel()
    }
}
