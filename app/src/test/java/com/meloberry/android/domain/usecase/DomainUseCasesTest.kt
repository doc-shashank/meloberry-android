package com.meloberry.android.domain.usecase

import com.meloberry.android.domain.model.LibraryFilter
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.StudySession
import com.meloberry.android.domain.model.TelemetrySessionInput
import com.meloberry.android.fakes.FakePackageRepository
import com.meloberry.android.fakes.FakeStudySessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DomainUseCasesTest {

    @Test
    fun completeStudySessionUseCase_buildsReportAndPersistsTelemetry() = runTest {
        val repo = FakeStudySessionRepository()
        val useCase = CompleteStudySessionUseCase(repo)

        val result = useCase(
            packageId = "Pkg1",
            input = TelemetrySessionInput(
                workspaceId = "S1",
                title = "Neurology",
                startedAtUtc = "2026-12-28T10:00:00Z",
                completedAtUtc = "2026-12-28T10:10:00Z",
                slides = listOf(
                    SlideTelemetryRecord(
                        slideIndex = 0,
                        id = "Q1",
                        kind = "mcq",
                        activeTimeSpentMs = 4_000L,
                        visitedCount = 1,
                        checkAttempts = 1,
                        firstTryCorrect = true,
                        isCorrect = true
                    )
                )
            )
        )

        assertEquals(100.0, result.report.summary.gradedAccuracyPercent, 0.01)
        assertEquals(1, repo.recordedReports.size)
        assertTrue(result.reportId.startsWith("rep_fake_"))
    }

    @Test
    fun observeLibraryCardsUseCase_filtersReviewDecksCorrectly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = FakePackageRepository()
        repo.packagesFlow.value = listOf(
            StudyPackage("P1", "session", "Local Session", "", PackageOrigin.LOCAL_IMPORT, null, "/p1", null, null, 1, 1, 2, false, 1L),
            StudyPackage("P2", "session", "Cram Deck", "", PackageOrigin.CRAM_DECK, null, "/p2", null, null, 1, 0, 5, false, 2L)
        )
        repo.sessionsFlow.value = listOf(
            StudySession("P1::S1", "P1", "S1", "Local Session", "", "Bio", "Cells", 1, 2, "/w1", "/a1"),
            StudySession("P2::S2", "P2", "S2", "Cram Deck", "", "Med", "Heart", 0, 5, "/w2", "/a2")
        )

        val useCase = ObserveLibraryCardsUseCase(repo, dispatcher)
        val cards = useCase(MutableStateFlow(""), MutableStateFlow(LibraryFilter.DECKS)).first()

        assertEquals(listOf("P2"), cards.map { it.pkg.packageId })
    }
}
