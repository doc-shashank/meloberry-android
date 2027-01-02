package com.meloberry.android.fakes

import com.meloberry.android.domain.model.CachedAnalyticsSnapshot
import com.meloberry.android.domain.model.CameraCaptureTarget
import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.ExamMutationOutcome
import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.LoadedStudySession
import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.ResponseAttachmentDto
import com.meloberry.android.domain.model.SavedAnswerPhoto
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.StudyProgress
import com.meloberry.android.domain.model.StudySession
import com.meloberry.android.domain.model.SyncOutcome
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.domain.repository.LanSyncRepository
import com.meloberry.android.domain.repository.PackageRepository
import com.meloberry.android.domain.repository.StudySessionRepository
import com.meloberry.android.domain.repository.ThemeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeThemeRepository(
    initial: ThemeMode = ThemeMode.Berry,
    initialScale: ReaderScale = ReaderScale.Standard
) : ThemeRepository {
    private val modeFlow = MutableStateFlow(initial)
    private val scaleFlow = MutableStateFlow(initialScale)
    override val themeMode: Flow<ThemeMode> = modeFlow
    override val readerScale: Flow<ReaderScale> = scaleFlow
    override suspend fun setThemeMode(mode: ThemeMode) {
        modeFlow.value = mode
    }
    override suspend fun setReaderScale(scale: ReaderScale) {
        scaleFlow.value = scale
    }
}

class FakePackageRepository : PackageRepository {
    val packagesFlow = MutableStateFlow<List<StudyPackage>>(emptyList())
    val sessionsFlow = MutableStateFlow<List<StudySession>>(emptyList())
    val progressFlow = MutableStateFlow<List<StudyProgress>>(emptyList())

    var nextImportResult: Result<PackageImportResult>? = null
    val deletedPackageIds = mutableListOf<String>()
    val importedFilePaths = mutableListOf<Triple<String, PackageOrigin, String?>>()

    override fun observePackages(): Flow<List<StudyPackage>> = packagesFlow
    override fun observeSessions(): Flow<List<StudySession>> = sessionsFlow
    override fun observeProgress(): Flow<List<StudyProgress>> = progressFlow

    override suspend fun importFromUriString(
        uriString: String,
        origin: PackageOrigin,
        desktopContentHash: String?
    ): Result<PackageImportResult> =
        nextImportResult ?: Result.failure(IllegalStateException("No stubbed import result"))

    override suspend fun importFromFilePath(
        filePath: String,
        origin: PackageOrigin,
        desktopContentHash: String?
    ): Result<PackageImportResult> {
        importedFilePaths.add(Triple(filePath, origin, desktopContentHash))
        return nextImportResult ?: Result.failure(IllegalStateException("No stubbed import result"))
    }

    override suspend fun deletePackage(packageId: String) {
        deletedPackageIds.add(packageId)
        packagesFlow.value = packagesFlow.value.filterNot { it.packageId == packageId }
        sessionsFlow.value = sessionsFlow.value.filterNot { it.packageId == packageId }
    }
}

class FakeStudySessionRepository : StudySessionRepository {
    var loadResult: Result<LoadedStudySession> = Result.failure(IllegalStateException("Not stubbed"))
    var exportReportResult: Result<String> = Result.success("/cache/reports/test.analysis.json")
    val savedProgressCalls = mutableListOf<StudyProgress>()
    val savedFreeRecallDrafts = mutableMapOf<String, FreeRecallDraft>()
    val recordedReports = mutableListOf<Triple<String, SessionAnalysisReportDto, String>>()
    val deletedPhotoPaths = mutableListOf<String>()
    var stubEncodedAttachments: List<ResponseAttachmentDto> = emptyList()

    override suspend fun loadSession(sessionKey: String): Result<LoadedStudySession> = loadResult

    override suspend fun saveProgress(
        sessionKey: String,
        slideIndex: Int,
        revealedStageIndex: Int,
        totalSlides: Int,
        freeRecallDrafts: Map<String, FreeRecallDraft>
    ) {
        savedFreeRecallDrafts.clear()
        savedFreeRecallDrafts.putAll(freeRecallDrafts)
        savedProgressCalls.add(
            StudyProgress(
                sessionKey = sessionKey,
                lastSlideIndex = slideIndex,
                revealedStageIndex = revealedStageIndex,
                totalSlides = totalSlides,
                updatedAtUtc = 1L
            )
        )
    }

    override suspend fun recordCompletedSession(
        packageId: String,
        report: SessionAnalysisReportDto,
        reportJson: String
    ): String {
        recordedReports.add(Triple(packageId, report, reportJson))
        return "rep_fake_${recordedReports.size}"
    }

    override suspend fun exportAnalysisReportFile(report: SessionAnalysisReportDto): Result<String> =
        exportReportResult

    override suspend fun createCameraCaptureTarget(sessionKey: String): Result<CameraCaptureTarget> =
        Result.success(CameraCaptureTarget("content://fake/capture.jpg", "/cache/capture.jpg"))

    override suspend fun importAnswerPhoto(
        sessionKey: String,
        questionId: String,
        sourceUriString: String
    ): Result<SavedAnswerPhoto> =
        Result.success(SavedAnswerPhoto("/files/answer_media/$questionId/p1.jpg", "abc123", 1200, 900))

    override suspend fun deleteAnswerPhoto(filePath: String) {
        deletedPhotoPaths.add(filePath)
    }

    override suspend fun encodeAnswerAttachments(filePaths: List<String>): List<ResponseAttachmentDto> =
        stubEncodedAttachments
}

class FakeLanSyncRepository : LanSyncRepository {
    val remoteCatalogFlow = MutableStateFlow<List<RemoteCatalogSession>>(emptyList())
    val revokedFlow = MutableStateFlow(false)
    val discoveredFlow = MutableStateFlow<List<DiscoveredDesktop>>(emptyList())
    val pairedDesktopFlow = MutableStateFlow<PairedDesktop?>(null)
    val cachedDashboardFlow = MutableStateFlow<CachedAnalyticsSnapshot?>(null)
    val pendingTelemetryCountFlow = MutableStateFlow(0)
    val pendingExamMutationsFlow = MutableStateFlow<List<PendingExamMutation>>(emptyList())

    override val remoteCatalog: StateFlow<List<RemoteCatalogSession>> = remoteCatalogFlow.asStateFlow()
    override val isDeviceRevoked: StateFlow<Boolean> = revokedFlow.asStateFlow()
    override val discoveredDesktops: StateFlow<List<DiscoveredDesktop>> = discoveredFlow.asStateFlow()

    var pairResult: Result<PairedDesktop> = Result.failure(IllegalStateException("Not stubbed"))
    var syncOutcome: SyncOutcome = SyncOutcome.Success(0, 0, 0, 0, 0)
    var pinResult: Result<PackageImportResult> = Result.failure(IllegalStateException("Not stubbed"))
    var pullDeckResult: Result<StudySession> = Result.failure(IllegalStateException("Not stubbed"))
    var upsertExamOutcome: ExamMutationOutcome = ExamMutationOutcome.Synced
    var deleteExamOutcome: ExamMutationOutcome = ExamMutationOutcome.Synced
    var syncIfPairedCalls = 0
    var mdnsStarted = false
    val unpinnedSessionIds = mutableListOf<String>()

    override fun observePairedDesktop(): Flow<PairedDesktop?> = pairedDesktopFlow
    override fun observeCachedDashboard(): Flow<CachedAnalyticsSnapshot?> = cachedDashboardFlow
    override fun observePendingTelemetryCount(): Flow<Int> = pendingTelemetryCountFlow
    override fun observePendingExamMutations(): Flow<List<PendingExamMutation>> = pendingExamMutationsFlow

    override fun startMdnsDiscovery() {
        mdnsStarted = true
    }

    override fun stopMdnsDiscovery() {
        mdnsStarted = false
    }

    override suspend fun pairWithDesktop(qrData: PairingQrData, deviceName: String?): Result<PairedDesktop> =
        pairResult.onSuccess { pairedDesktopFlow.value = it }

    override suspend fun unpairDesktop() {
        pairedDesktopFlow.value = null
        remoteCatalogFlow.value = emptyList()
        revokedFlow.value = false
    }

    override suspend fun syncIfPaired(): SyncOutcome {
        syncIfPairedCalls++
        return if (pairedDesktopFlow.value == null) SyncOutcome.NotPaired else syncOutcome
    }

    override suspend fun syncNow(): SyncOutcome = syncOutcome

    override suspend fun refreshRemoteCatalog(): Result<List<RemoteCatalogSession>> =
        Result.success(remoteCatalogFlow.value)

    override suspend fun pinSession(session: RemoteCatalogSession): Result<PackageImportResult> = pinResult

    override suspend fun unpinSession(sessionId: String) {
        unpinnedSessionIds.add(sessionId)
    }

    override suspend fun pullReviewDeck(
        mode: String,
        limit: Int,
        workspaceId: String?,
        leechesOnly: Boolean
    ): Result<StudySession> = pullDeckResult

    override suspend fun upsertExamTarget(
        workspaceId: String,
        examName: String,
        targetDateUtc: String,
        dailyCap: Int
    ): ExamMutationOutcome = upsertExamOutcome

    override suspend fun deleteExamTarget(workspaceId: String): ExamMutationOutcome = deleteExamOutcome
}
