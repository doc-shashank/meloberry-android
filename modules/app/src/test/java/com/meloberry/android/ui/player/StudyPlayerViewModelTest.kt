package com.meloberry.android.ui.player

import androidx.lifecycle.SavedStateHandle
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.domain.model.LoadedStudySession
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.usecase.CompleteStudySessionUseCase
import com.meloberry.android.fakes.FakeStudySessionRepository
import com.meloberry.android.fakes.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudyPlayerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun loadsViaSavedStateHandle_savesProgress_completesAndExposesSharePathState() = runTest {
        val repo = FakeStudySessionRepository()
        val slide0 = PlayableSlide.ArticleSlide(
            slideIndex = 0,
            componentId = "C1",
            title = "Intro",
            blocks = listOf(
                ArticleBlockPackageDto(id = "B1", index = 0, kind = "text", textContent = "Hello", stageIndex = 0),
                ArticleBlockPackageDto(id = "B2", index = 1, kind = "text", textContent = "Step 2", stageIndex = 1)
            ),
            stageIndices = listOf(0, 1)
        )
        val slide1 = PlayableSlide.ArticleSlide(
            slideIndex = 1,
            componentId = "C2",
            title = "Summary",
            blocks = listOf(ArticleBlockPackageDto(id = "B3", index = 0, kind = "text", textContent = "End")),
            stageIndices = listOf(0)
        )
        repo.loadResult = Result.success(
            LoadedStudySession(
                sessionKey = "Pkg1::S1",
                packageId = "Pkg1",
                workspaceId = "S1",
                title = "Cardiology",
                subject = "Medicine",
                topic = "Valves",
                sessionMode = "standard",
                slides = listOf(slide0, slide1),
                initialSlideIndex = 0,
                initialRevealedStage = 0,
                assetsRootPath = "/pkg/assets",
                resolvedAssetPaths = mapOf("img/a.png" to "/pkg/assets/img/a.png")
            )
        )

        val vm = StudyPlayerViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionKey" to "Pkg1::S1")),
            studySessionRepository = repo,
            completeStudySessionUseCase = CompleteStudySessionUseCase(repo)
        )
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals("Cardiology", vm.uiState.value.sessionTitle)
        assertEquals(2, vm.uiState.value.slides.size)

        vm.revealNextStage(0, listOf(0, 1))
        vm.onSlideChanged(1)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.currentSlideIndex)
        assertEquals(2, repo.savedProgressCalls.size)

        vm.completeSession()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.completedReport)
        assertEquals(1, repo.recordedReports.size)

        vm.requestShareAnalysis()
        advanceUntilIdle()
        assertEquals("/cache/reports/test.analysis.json", vm.uiState.value.pendingShareFilePath)

        vm.onShareHandled()
        assertNull(vm.uiState.value.pendingShareFilePath)
    }

    @Test
    fun completeSession_caseStudyEmitsPerChildQuestionLeafEntriesMatchingDesktopAnalyticsSchema() = runTest {
        val repo = FakeStudySessionRepository()
        val caseSlide = PlayableSlide.CaseStudySlide(
            slideIndex = 0,
            componentId = "Case_1",
            title = "Chest Pain",
            refKey = "case_cp",
            vignetteBlocks = listOf(
                ArticleBlockPackageDto(id = "V1", index = 0, kind = "Text", textContent = "65M with chest pain")
            ),
            questions = listOf(
                QuestionPackageDto(id = "CQ_1", index = 0, questionType = "FillBlank", promptText = "Q1"),
                QuestionPackageDto(id = "CQ_2", index = 1, questionType = "AssertionReason", promptText = "Q2")
            )
        )
        repo.loadResult = Result.success(
            LoadedStudySession(
                sessionKey = "Pkg1::CaseSess",
                packageId = "Pkg1",
                workspaceId = "CaseSess",
                title = "Cardio Case",
                subject = "Medicine",
                topic = "ACS",
                sessionMode = "standard",
                slides = listOf(caseSlide),
                initialSlideIndex = 0,
                initialRevealedStage = 0,
                assetsRootPath = "/pkg/assets",
                resolvedAssetPaths = emptyMap()
            )
        )

        val vm = StudyPlayerViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionKey" to "Pkg1::CaseSess")),
            studySessionRepository = repo,
            completeStudySessionUseCase = CompleteStudySessionUseCase(repo)
        )
        advanceUntilIdle()

        vm.completeSession()
        advanceUntilIdle()

        val report = vm.uiState.value.completedReport
        assertNotNull(report)
        assertEquals(
            "Desktop Analytics/ReviewScheduler requires per-child leaf entries (kind='case' is ignored by QuestionKindRegistry)",
            2,
            report!!.slides.size
        )
        assertEquals("CQ_1", report.slides[0].id)
        assertEquals("fill-blank", report.slides[0].kind)
        assertEquals("CQ_2", report.slides[1].id)
        assertEquals("assertion-reason", report.slides[1].kind)
    }
}
