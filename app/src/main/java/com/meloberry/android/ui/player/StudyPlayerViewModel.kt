package com.meloberry.android.ui.player

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.PendingTelemetryEntity
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.db.StudyProgressDao
import com.meloberry.android.data.db.StudyProgressEntity
import com.meloberry.android.data.db.TelemetryDao
import com.meloberry.android.data.db.TelemetryStatus
import com.meloberry.android.data.pkg.MbypkgImporter
import com.meloberry.android.data.pkg.SessionPackageDto
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

data class StudyPlayerUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val sessionTitle: String = "",
    val assetsRootPath: String = "",
    val slides: List<PlayableSlide> = emptyList(),
    val initialSlideIndex: Int = 0,
    val currentSlideIndex: Int = 0,
    val revealedStageBySlide: Map<Int, Int> = emptyMap(),
    val completedReport: SessionAnalysisReportDto? = null,
    val savedTelemetryId: String? = null
)

@HiltViewModel
class StudyPlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryDao: LibraryDao,
    private val progressDao: StudyProgressDao,
    private val telemetryDao: TelemetryDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(StudyPlayerUiState())
    val uiState: StateFlow<StudyPlayerUiState> = _uiState.asStateFlow()

    private val timerTracker = StudyTimerTracker()
    private val reportBuilder = TelemetryReportBuilder()
    private val recordedOutcomes = mutableMapOf<Int, SlideTelemetryRecord>()

    private var activeSessionEntity: SessionEntity? = null
    private var activeSessionDto: SessionPackageDto? = null
    private var sessionMode: String = "standard"
    private var startedAtUtc: String = Instant.now().toString()

    fun loadSession(session: SessionEntity) {
        if (activeSessionEntity?.sessionKey == session.sessionKey && _uiState.value.slides.isNotEmpty()) return
        activeSessionEntity = session
        recordedOutcomes.clear()
        startedAtUtc = Instant.now().toString()

        viewModelScope.launch {
            _uiState.value = StudyPlayerUiState(isLoading = true, sessionTitle = session.title)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val pkg = libraryDao.getPackageById(session.packageId)
                    sessionMode = when (pkg?.source) {
                        PackageSource.REVIEW_DECK -> "review"
                        PackageSource.CRAM_DECK -> "cram"
                        else -> "standard"
                    }
                    val file = File(session.workspaceJsonPath)
                    val rawText = MbypkgImporter.stripUtf8Bom(file.readBytes()).toString(Charsets.UTF_8)
                    val dto = MbypkgImporter.ReadJson.decodeFromString<SessionPackageDto>(rawText)
                    val slides = SlideFlattener.flatten(dto)
                    val progress = progressDao.getProgress(session.sessionKey)
                    Triple(dto, slides, progress)
                }
            }

            result.onSuccess { (dto, slides, progress) ->
                activeSessionDto = dto
                val startIdx = (progress?.lastSlideIndex ?: 0).coerceIn(0, (slides.size - 1).coerceAtLeast(0))
                val initialStages = mutableMapOf<Int, Int>()
                if (progress != null && progress.revealedStageIndex > 0) {
                    initialStages[startIdx] = progress.revealedStageIndex
                }
                _uiState.value = StudyPlayerUiState(
                    isLoading = false,
                    sessionTitle = dto.name?.ifBlank { session.title } ?: session.title,
                    assetsRootPath = session.assetsRootPath,
                    slides = slides,
                    initialSlideIndex = startIdx,
                    currentSlideIndex = startIdx,
                    revealedStageBySlide = initialStages
                )
                if (slides.isNotEmpty()) {
                    timerTracker.onSlideEntered(startIdx)
                }
            }.onFailure { err ->
                _uiState.value = StudyPlayerUiState(
                    isLoading = false,
                    error = err.message ?: "Failed to load session content.",
                    sessionTitle = session.title
                )
            }
        }
    }

    fun onSlideChanged(index: Int) {
        val state = _uiState.value
        if (index !in state.slides.indices) return
        timerTracker.onSlideEntered(index)
        _uiState.update { it.copy(currentSlideIndex = index) }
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
        recordedOutcomes[record.slideIndex] = record
    }

    fun completeSession() {
        val session = activeSessionEntity ?: return
        val dto = activeSessionDto ?: return
        val slides = _uiState.value.slides
        timerTracker.stop()
        val metricsMap = timerTracker.getAllMetrics()
        val completedAt = Instant.now().toString()

        val records = slides.map { slide ->
            val m = metricsMap[slide.slideIndex] ?: SlideTimerMetrics()
            val recorded = recordedOutcomes[slide.slideIndex]
            when (slide) {
                is PlayableSlide.ArticleSlide -> SlideTelemetryRecord(
                    slideIndex = slide.slideIndex,
                    id = slide.componentId,
                    kind = "article",
                    activeTimeSpentMs = m.activeTimeSpentMs,
                    idlePausedMs = m.idlePausedMs,
                    visitedCount = m.visitedCount,
                    refKey = slide.refKey,
                    componentId = slide.componentId,
                    topicTitle = slide.title
                )
                is PlayableSlide.QuestionSlide -> (recorded ?: SlideTelemetryRecord(
                    slideIndex = slide.slideIndex,
                    id = slide.question.id,
                    kind = slide.question.questionType.lowercase(),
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
                    activeTimeSpentMs = m.activeTimeSpentMs,
                    idlePausedMs = m.idlePausedMs,
                    visitedCount = m.visitedCount
                )
                is PlayableSlide.CaseStudySlide -> (recorded ?: SlideTelemetryRecord(
                    slideIndex = slide.slideIndex,
                    id = slide.componentId,
                    kind = "case",
                    activeTimeSpentMs = m.activeTimeSpentMs,
                    idlePausedMs = m.idlePausedMs,
                    visitedCount = m.visitedCount,
                    refKey = slide.refKey,
                    componentId = slide.componentId,
                    topicTitle = slide.title
                )).copy(
                    activeTimeSpentMs = m.activeTimeSpentMs,
                    idlePausedMs = m.idlePausedMs,
                    visitedCount = m.visitedCount
                )
            }
        }

        val report = reportBuilder.build(
            TelemetrySessionInput(
                workspaceId = session.sessionId,
                title = dto.name?.ifBlank { session.title } ?: session.title,
                sessionMode = sessionMode,
                sourceOrigin = "android-lan",
                subject = dto.subject,
                topic = dto.topic,
                startedAtUtc = startedAtUtc,
                completedAtUtc = completedAt,
                slides = records
            )
        )

        val reportJson = TelemetryReportBuilder.toJson(report)
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                telemetryDao.insertReport(
                    PendingTelemetryEntity(
                        reportId = reportId,
                        workspaceId = report.workspaceId,
                        completedAtUtc = report.completedAtUtc,
                        sessionMode = report.sessionMode,
                        reportJson = reportJson,
                        status = TelemetryStatus.PENDING,
                        createdAtUtc = System.currentTimeMillis()
                    )
                )
                libraryDao.setPackagePendingSync(session.packageId, pending = true)
            }
            _uiState.update { it.copy(completedReport = report, savedTelemetryId = reportId) }
        }
    }

    fun dismissSummary() {
        _uiState.update { it.copy(completedReport = null) }
    }

    fun shareAnalysisJson() {
        val report = _uiState.value.completedReport ?: return
        val json = TelemetryReportBuilder.toJson(report)
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeId = report.workspaceId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(reportsDir, "${safeId}.analysis.json")
        file.writeText(json, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share Session Analysis").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun saveBookmark(slideIndex: Int, stageIndex: Int) {
        val session = activeSessionEntity ?: return
        val total = _uiState.value.slides.size
        viewModelScope.launch(Dispatchers.IO) {
            progressDao.upsertProgress(
                StudyProgressEntity(
                    sessionKey = session.sessionKey,
                    lastSlideIndex = slideIndex,
                    revealedStageIndex = stageIndex,
                    totalSlides = total,
                    updatedAtUtc = System.currentTimeMillis()
                )
            )
        }
    }

    override fun onCleared() {
        timerTracker.stop()
        super.onCleared()
    }
}
