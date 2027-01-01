package com.meloberry.android.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.meloberry.android.domain.logic.CaseStudyTelemetryBuilder
import com.meloberry.android.domain.logic.QuestionKindNormalizer
import com.meloberry.android.domain.logic.StudyTimerTracker
import com.meloberry.android.domain.model.LoadedStudySession
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.domain.model.SlideTimerMetrics
import com.meloberry.android.domain.model.TelemetrySessionInput
import com.meloberry.android.domain.repository.StudySessionRepository
import com.meloberry.android.domain.usecase.CompleteStudySessionUseCase
import com.meloberry.android.ui.common.UserMessage
import com.meloberry.android.ui.navigation.StudyPlayerDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class StudyPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val studySessionRepository: StudySessionRepository,
    private val completeStudySessionUseCase: CompleteStudySessionUseCase
) : ViewModel() {

    private val sessionKey: String =
        savedStateHandle.get<String>("sessionKey")
            ?: savedStateHandle.toRoute<StudyPlayerDestination>().sessionKey

    private val _uiState = MutableStateFlow(StudyPlayerUiState())
    val uiState: StateFlow<StudyPlayerUiState> = _uiState.asStateFlow()

    private val timerTracker = StudyTimerTracker()
    private val recordedOutcomes = mutableMapOf<Pair<Int, String>, SlideTelemetryRecord>()

    private var loadedSession: LoadedStudySession? = null
    private var startedAtUtc: String = Instant.now().toString()

    init {
        loadSession()
    }

    private fun loadSession() {
        startedAtUtc = Instant.now().toString()
        recordedOutcomes.clear()

        viewModelScope.launch {
            _uiState.value = StudyPlayerUiState(isLoading = true)
            studySessionRepository.loadSession(sessionKey)
                .onSuccess { loaded ->
                    loadedSession = loaded
                    val initialStages = mutableMapOf<Int, Int>()
                    if (loaded.initialRevealedStage > 0) {
                        initialStages[loaded.initialSlideIndex] = loaded.initialRevealedStage
                    }
                    val initialStatuses = if (loaded.slides.isNotEmpty()) {
                        mapOf(loaded.initialSlideIndex to SlideDockStatus.Viewed)
                    } else {
                        emptyMap()
                    }
                    _uiState.value = StudyPlayerUiState(
                        isLoading = false,
                        sessionTitle = loaded.title,
                        resolvedAssetPaths = loaded.resolvedAssetPaths,
                        slides = loaded.slides,
                        initialSlideIndex = loaded.initialSlideIndex,
                        currentSlideIndex = loaded.initialSlideIndex,
                        showResumeBanner = loaded.initialSlideIndex > 0,
                        slideStatuses = initialStatuses,
                        revealedStageBySlide = initialStages
                    )
                    if (loaded.slides.isNotEmpty()) {
                        timerTracker.onSlideEntered(loaded.initialSlideIndex)
                    }
                }
                .onFailure { err ->
                    _uiState.value = StudyPlayerUiState(
                        isLoading = false,
                        error = err.message ?: "Failed to load session content."
                    )
                }
        }
    }

    fun getActiveElapsedMs(): Long =
        timerTracker.getAllMetrics().values.sumOf { it.activeTimeSpentMs }

    fun dismissResumeBanner() {
        _uiState.update { it.copy(showResumeBanner = false) }
    }

    fun onSlideChanged(index: Int) {
        val state = _uiState.value
        if (index !in state.slides.indices) return
        timerTracker.onSlideEntered(index)
        _uiState.update { st ->
            val existing = st.slideStatuses[index]
            val updatedStatuses = if (existing == null || existing == SlideDockStatus.Unvisited) {
                st.slideStatuses + (index to SlideDockStatus.Viewed)
            } else {
                st.slideStatuses
            }
            st.copy(
                currentSlideIndex = index,
                slideStatuses = updatedStatuses
            )
        }
        saveBookmark(index, state.revealedStageBySlide[index] ?: 0)
    }

    fun onUserInteraction() {
        timerTracker.onUserInteraction()
    }

    fun onAppPaused() {
        timerTracker.onAppPaused()
    }

    fun onAppResumed() {
        timerTracker.onAppResumed()
    }

    fun revealNextStage(slideIndex: Int, stageIndices: List<Int>) {
        if (stageIndices.isEmpty()) return
        timerTracker.onUserInteraction()
        val current = _uiState.value.revealedStageBySlide[slideIndex] ?: 0
        val next = (current + 1).coerceAtMost(stageIndices.lastIndex)
        _uiState.update { st ->
            st.copy(revealedStageBySlide = st.revealedStageBySlide + (slideIndex to next))
        }
        saveBookmark(slideIndex, next)
    }

    fun revealAllStages(slideIndex: Int, stageIndices: List<Int>) {
        if (stageIndices.isEmpty()) return
        timerTracker.onUserInteraction()
        val maxIdx = stageIndices.lastIndex
        _uiState.update { st ->
            st.copy(revealedStageBySlide = st.revealedStageBySlide + (slideIndex to maxIdx))
        }
        saveBookmark(slideIndex, maxIdx)
    }

    fun recordSlideOutcome(record: SlideTelemetryRecord) {
        timerTracker.onUserInteraction()
        recordedOutcomes[record.slideIndex to record.id] = record
        val status = when {
            record.isCorrect == true -> SlideDockStatus.Correct
            record.isCorrect == false -> SlideDockStatus.Wrong
            record.flashcardRating != null -> when (record.flashcardRating.lowercase()) {
                "again" -> SlideDockStatus.Wrong
                "good", "easy", "known" -> SlideDockStatus.Correct
                else -> SlideDockStatus.Answered
            }
            else -> SlideDockStatus.Answered
        }
        _uiState.update { st ->
            st.copy(slideStatuses = st.slideStatuses + (record.slideIndex to status))
        }
    }

    fun completeSession() {
        val loaded = loadedSession ?: return
        val slides = _uiState.value.slides
        timerTracker.stop()
        val metricsMap = timerTracker.getAllMetrics()
        val completedAt = Instant.now().toString()

        var leafIndex = 0
        val records = buildList {
            for (slide in slides) {
                val m = metricsMap[slide.slideIndex] ?: SlideTimerMetrics()
                when (slide) {
                    is PlayableSlide.ArticleSlide -> {
                        add(
                            SlideTelemetryRecord(
                                slideIndex = leafIndex++,
                                id = slide.componentId,
                                kind = "article",
                                activeTimeSpentMs = m.activeTimeSpentMs,
                                idlePausedMs = m.idlePausedMs,
                                visitedCount = m.visitedCount,
                                refKey = slide.refKey,
                                componentId = slide.componentId,
                                topicTitle = slide.title
                            )
                        )
                    }
                    is PlayableSlide.QuestionSlide -> {
                        val recorded = recordedOutcomes[slide.slideIndex to slide.question.id]
                        val canonicalKind = QuestionKindNormalizer.toCanonicalKind(slide.question.questionType)
                        add(
                            (recorded ?: SlideTelemetryRecord(
                                slideIndex = leafIndex,
                                id = slide.question.id,
                                kind = canonicalKind,
                                activeTimeSpentMs = m.activeTimeSpentMs,
                                idlePausedMs = m.idlePausedMs,
                                visitedCount = m.visitedCount,
                                refKey = slide.question.refKey,
                                componentId = slide.componentId,
                                topicTitle = slide.componentTitle,
                                sourceWorkspaceId = slide.question.sourceWorkspaceId,
                                sourceQuestionId = slide.question.sourceQuestionId,
                                sourceRefKey = slide.question.sourceRefKey
                            )).copy(
                                slideIndex = leafIndex++,
                                kind = canonicalKind,
                                activeTimeSpentMs = m.activeTimeSpentMs,
                                idlePausedMs = m.idlePausedMs,
                                visitedCount = m.visitedCount
                            )
                        )
                    }
                    is PlayableSlide.CaseStudySlide -> {
                        val subMap = recordedOutcomes.entries
                            .filter { (key, _) -> key.first == slide.slideIndex }
                            .associate { (key, value) -> key.second to value }
                        val leafRecords = CaseStudyTelemetryBuilder.buildLeafRecords(
                            slide = slide,
                            subRecords = subMap,
                            slideActiveTimeMs = m.activeTimeSpentMs,
                            slideIdlePausedMs = m.idlePausedMs,
                            slideVisitedCount = m.visitedCount,
                            startingSlideIndex = leafIndex
                        )
                        leafIndex += leafRecords.size
                        addAll(leafRecords)
                    }
                }
            }
        }

        val input = TelemetrySessionInput(
            workspaceId = loaded.workspaceId,
            title = loaded.title,
            sessionMode = loaded.sessionMode,
            sourceOrigin = "android-lan",
            subject = loaded.subject,
            topic = loaded.topic,
            startedAtUtc = startedAtUtc,
            completedAtUtc = completedAt,
            slides = records
        )

        viewModelScope.launch {
            val completed = completeStudySessionUseCase(loaded.packageId, input)
            _uiState.update {
                it.copy(
                    completedReport = completed.report,
                    savedTelemetryId = completed.reportId
                )
            }
        }
    }

    fun dismissSummary() {
        _uiState.update { it.copy(completedReport = null) }
    }

    fun requestShareAnalysis() {
        val report = _uiState.value.completedReport ?: return
        viewModelScope.launch {
            studySessionRepository.exportAnalysisReportFile(report)
                .onSuccess { filePath ->
                    _uiState.update { it.copy(pendingShareFilePath = filePath) }
                }
                .onFailure { err ->
                    _uiState.update { st ->
                        st.copy(
                            userMessages = st.userMessages + UserMessage.error(
                                err.message ?: "Failed to export analysis report."
                            )
                        )
                    }
                }
        }
    }

    fun onShareHandled() {
        _uiState.update { it.copy(pendingShareFilePath = null) }
    }

    fun onMessageShown(messageId: Long) {
        _uiState.update { st ->
            st.copy(userMessages = st.userMessages.filterNot { it.id == messageId })
        }
    }

    private fun saveBookmark(slideIndex: Int, stageIndex: Int) {
        val total = _uiState.value.slides.size
        viewModelScope.launch {
            studySessionRepository.saveProgress(
                sessionKey = sessionKey,
                slideIndex = slideIndex,
                revealedStageIndex = stageIndex,
                totalSlides = total
            )
        }
    }

    override fun onCleared() {
        timerTracker.stop()
        super.onCleared()
    }
}
