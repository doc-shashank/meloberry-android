package com.meloberry.android.ui.review

import com.meloberry.android.domain.model.AnalyticsDashboard
import com.meloberry.android.domain.model.CachedAnalyticsSnapshot
import com.meloberry.android.domain.model.ExamMutationKind
import com.meloberry.android.domain.model.ExamMutationOutcome
import com.meloberry.android.domain.model.ExamTarget
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.StudySession
import com.meloberry.android.domain.usecase.ObserveReviewDashboardUseCase
import com.meloberry.android.fakes.FakeLanSyncRepository
import com.meloberry.android.fakes.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun mergesOfflineExamMutationsAndDrivesDeckLaunchViaUiState() = runTest {
        val syncRepo = FakeLanSyncRepository()
        syncRepo.pairedDesktopFlow.value = PairedDesktop(
            deviceId = "D1",
            serverName = "Studio",
            host = "192.168.1.5",
            port = 47821,
            certFingerprintSha256 = "a".repeat(64)
        )
        syncRepo.cachedDashboardFlow.value = CachedAnalyticsSnapshot(
            dashboard = AnalyticsDashboard(
                examTargets = listOf(ExamTarget("W1", "Midterm", "2027-04-01T00:00:00Z", 30, "2026-12-28T00:00:00Z"))
            ),
            syncedAtUtc = 1_000L
        )
        syncRepo.pendingExamMutationsFlow.value = listOf(
            PendingExamMutation("W2", ExamMutationKind.UPSERT, "Finals", "2027-05-01T00:00:00Z", 50, 2_000L)
        )
        syncRepo.pullDeckResult = Result.success(
            StudySession("Deck1::S1", "Deck1", "S1", "Daily Review", "", "", "", 0, 10, "/w.json", "/assets")
        )

        val vm = ReviewViewModel(
            ObserveReviewDashboardUseCase(syncRepo, mainDispatcherRule.dispatcher),
            syncRepo
        )
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isPaired)
        assertEquals(2, vm.uiState.value.mergedExamTargets.size)
        assertEquals(1, vm.uiState.value.pendingExamMutationCount)

        vm.startDeck(mode = "review", limit = 20)
        advanceUntilIdle()
        assertEquals("Deck1::S1", vm.uiState.value.pendingLaunchSessionKey)

        vm.onDeckLaunchHandled()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingLaunchSessionKey)

        syncRepo.upsertExamOutcome = ExamMutationOutcome.Rejected("Invalid date")
        vm.upsertExamTarget("W1", "Midterm", "bad", 30)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.userMessages.size)
        assertTrue(vm.uiState.value.userMessages.first().isError)

        collectJob.cancel()
    }
}
