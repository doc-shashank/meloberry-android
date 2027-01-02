package com.meloberry.android.fakes

import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageEntity
import com.meloberry.android.data.db.PendingTelemetryEntity
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.db.StudyProgressDao
import com.meloberry.android.data.db.StudyProgressEntity
import com.meloberry.android.data.db.TelemetryDao
import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.data.source.local.AnswerMediaDataSource
import com.meloberry.android.data.source.local.LanSyncLocalDataSource
import com.meloberry.android.data.source.local.PackageFileDataSource
import com.meloberry.android.data.source.local.PairedDesktopCredentials
import com.meloberry.android.data.source.local.PendingTelemetryRecord
import com.meloberry.android.data.source.pkg.ImportedPackage
import com.meloberry.android.data.source.pkg.MbypkgImportError
import com.meloberry.android.data.source.pkg.MbypkgImportResult
import com.meloberry.android.data.source.remote.LanPairResponseDto
import com.meloberry.android.data.source.remote.LanSyncRemoteDataSource
import com.meloberry.android.data.source.remote.LanTelemetryBatchResponseDto
import com.meloberry.android.data.source.remote.MdnsDesktopDiscovery
import com.meloberry.android.data.source.remote.RemoteCallResult
import com.meloberry.android.domain.model.CachedAnalyticsSnapshot
import com.meloberry.android.domain.model.CameraCaptureTarget
import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.ExamMutationPushResult
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.ResponseAttachmentDto
import com.meloberry.android.domain.model.SavedAnswerPhoto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonElement

class FakeAnswerMediaDataSource : AnswerMediaDataSource {
    val deletedPaths = mutableListOf<String>()
    var encodedAttachments: List<ResponseAttachmentDto> = emptyList()

    override suspend fun createTempCameraCaptureTarget(sessionKey: String): Result<CameraCaptureTarget> =
        Result.success(CameraCaptureTarget("content://fake/capture.jpg", "/cache/capture.jpg"))

    override suspend fun importAndCompressPhoto(
        sessionKey: String,
        questionId: String,
        sourceUriString: String
    ): Result<SavedAnswerPhoto> =
        Result.success(SavedAnswerPhoto("/files/answer_media/$sessionKey/$questionId/img.jpg", "deadbeef", 800, 600))

    override suspend fun compressPhotoToJpegBytes(sourceUriString: String): Result<ByteArray> =
        Result.success(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))

    override suspend fun deletePhoto(filePath: String) {
        deletedPaths.add(filePath)
    }

    override suspend fun encodeAttachmentsForTelemetry(filePaths: List<String>): List<ResponseAttachmentDto> =
        encodedAttachments
}

class FakeLanSyncLocalDataSource : LanSyncLocalDataSource {
    val pairedFlow = MutableStateFlow<PairedDesktop?>(null)
    val cachedDashboardFlow = MutableStateFlow<CachedAnalyticsSnapshot?>(null)
    val pendingTelemetryCountFlow = MutableStateFlow(0)
    val pendingExamMutationsFlow = MutableStateFlow<List<PendingExamMutation>>(emptyList())

    var storedBearerToken: String = "tok_secret"
    val pendingTelemetry = mutableListOf<PendingTelemetryRecord>()
    val uploadedReportIds = mutableListOf<String>()
    val failedReports = mutableMapOf<String, String?>()
    val savedDashboardRawPayloads = mutableListOf<String>()
    var pinnedHashes: Map<String, String> = emptyMap()
    var stubDeviceName: String = "Pixel Test"

    override fun observePairedDesktop(): Flow<PairedDesktop?> = pairedFlow
    override fun observeCachedDashboard(): Flow<CachedAnalyticsSnapshot?> = cachedDashboardFlow
    override fun observePendingTelemetryCount(): Flow<Int> = pendingTelemetryCountFlow
    override fun observePendingExamMutations(): Flow<List<PendingExamMutation>> = pendingExamMutationsFlow

    override suspend fun getPairedDesktop(): PairedDesktop? = pairedFlow.value

    override suspend fun getPairedDesktopCredentials(): Result<PairedDesktopCredentials?> {
        val d = pairedFlow.value ?: return Result.success(null)
        return Result.success(PairedDesktopCredentials(d, storedBearerToken))
    }

    override suspend fun savePairedDesktop(desktop: PairedDesktop, plainBearerToken: String) {
        storedBearerToken = plainBearerToken
        pairedFlow.value = desktop
    }

    override suspend fun updatePairedDesktopEndpoint(host: String, port: Int) {
        pairedFlow.value = pairedFlow.value?.copy(host = host, port = port)
    }

    override suspend fun updatePairedDesktopLastSynced(syncedAtUtc: Long) {
        pairedFlow.value = pairedFlow.value?.copy(lastSyncedAtUtc = syncedAtUtc)
    }

    override suspend fun clearPairedDesktop() {
        pairedFlow.value = null
    }

    override suspend fun saveCachedDashboard(rawJson: String, syncedAtUtc: Long) {
        savedDashboardRawPayloads.add(rawJson)
    }

    override suspend fun getPendingTelemetry(): List<PendingTelemetryRecord> = pendingTelemetry.toList()

    override suspend fun markTelemetryUploaded(reportId: String, workspaceId: String) {
        uploadedReportIds.add(reportId)
        pendingTelemetry.removeAll { it.reportId == reportId }
        pendingTelemetryCountFlow.value = pendingTelemetry.size
    }

    override suspend fun markTelemetryFailed(reportId: String, error: String?) {
        failedReports[reportId] = error
    }

    override suspend fun getPendingExamMutations(): List<PendingExamMutation> = pendingExamMutationsFlow.value

    override suspend fun upsertPendingExamMutation(mutation: PendingExamMutation) {
        pendingExamMutationsFlow.value =
            pendingExamMutationsFlow.value.filterNot { it.workspaceId == mutation.workspaceId } + mutation
    }

    override suspend fun deletePendingExamMutation(workspaceId: String) {
        pendingExamMutationsFlow.value =
            pendingExamMutationsFlow.value.filterNot { it.workspaceId == workspaceId }
    }

    override suspend fun getPinnedPackageHashes(): Map<String, String> = pinnedHashes
    override fun getDefaultDeviceName(): String = stubDeviceName
}

class FakeLanSyncRemoteDataSource : LanSyncRemoteDataSource {
    var pairHandler: suspend (PairingQrData, String) -> Result<LanPairResponseDto> =
        { _, _ -> Result.failure(IllegalStateException("Not stubbed")) }
    var telemetryHandler: suspend (PairedDesktopCredentials, List<JsonElement>) -> RemoteCallResult<LanTelemetryBatchResponseDto> =
        { _, _ -> RemoteCallResult.Success(LanTelemetryBatchResponseDto()) }
    var examPushHandler: suspend (PairedDesktopCredentials, PendingExamMutation) -> ExamMutationPushResult =
        { _, _ -> ExamMutationPushResult.Accepted }
    var dashboardHandler: suspend (PairedDesktopCredentials) -> RemoteCallResult<String> =
        { RemoteCallResult.Success("""{"windowDays":30}""") }
    var catalogHandler: suspend (PairedDesktopCredentials) -> RemoteCallResult<List<RemoteCatalogSession>> =
        { RemoteCallResult.Success(emptyList()) }
    var downloadSessionHandler: suspend (PairedDesktopCredentials, String) -> RemoteCallResult<String> =
        { _, id -> RemoteCallResult.Success("/tmp/$id.mbypkg") }
    var downloadDeckHandler: suspend (PairedDesktopCredentials, String, Int, String?, Boolean) -> RemoteCallResult<String> =
        { _, _, _, _, _ -> RemoteCallResult.Success("/tmp/deck.mbypkg") }

    val deletedTempFiles = mutableListOf<String>()

    override suspend fun pair(qrData: PairingQrData, deviceName: String): Result<LanPairResponseDto> =
        pairHandler(qrData, deviceName)

    override suspend fun uploadTelemetryBatch(
        creds: PairedDesktopCredentials,
        reportElements: List<JsonElement>
    ): RemoteCallResult<LanTelemetryBatchResponseDto> = telemetryHandler(creds, reportElements)

    override suspend fun pushExamMutation(
        creds: PairedDesktopCredentials,
        mutation: PendingExamMutation
    ): ExamMutationPushResult = examPushHandler(creds, mutation)

    override suspend fun fetchDashboardRawJson(creds: PairedDesktopCredentials): RemoteCallResult<String> =
        dashboardHandler(creds)

    override suspend fun fetchCatalog(creds: PairedDesktopCredentials): RemoteCallResult<List<RemoteCatalogSession>> =
        catalogHandler(creds)

    override suspend fun downloadSessionPackage(
        creds: PairedDesktopCredentials,
        sessionId: String
    ): RemoteCallResult<String> = downloadSessionHandler(creds, sessionId)

    override suspend fun downloadReviewDeckPackage(
        creds: PairedDesktopCredentials,
        mode: String,
        limit: Int,
        workspaceId: String?,
        leechesOnly: Boolean
    ): RemoteCallResult<String> = downloadDeckHandler(creds, mode, limit, workspaceId, leechesOnly)

    override suspend fun deleteTempFile(filePath: String) {
        deletedTempFiles.add(filePath)
    }
}

class FakeMdnsDesktopDiscovery : MdnsDesktopDiscovery {
    private val _discovered = MutableStateFlow<List<DiscoveredDesktop>>(emptyList())
    override val discovered: StateFlow<List<DiscoveredDesktop>> = _discovered.asStateFlow()
    private var callback: ((DiscoveredDesktop) -> Unit)? = null

    override fun start(onResolved: ((DiscoveredDesktop) -> Unit)?) {
        callback = onResolved
    }

    override fun stop() {
        callback = null
    }

    fun emitResolved(desktop: DiscoveredDesktop) {
        _discovered.value = _discovered.value + desktop
        callback?.invoke(desktop)
    }
}

class FakePackageFileDataSource : PackageFileDataSource {
    var uriImportResult: MbypkgImportResult =
        MbypkgImportResult.Failure(MbypkgImportError.IoFailure("Not stubbed"))
    var fileImportResult: MbypkgImportResult =
        MbypkgImportResult.Failure(MbypkgImportError.IoFailure("Not stubbed"))
    var resolvedCover: String? = null
    var verifiedPaths: Set<String> = emptySet()
    var sessionDtoByPath: MutableMap<String, SessionPackageDto> = mutableMapOf()
    var resolvedAssets: Map<String, String> = emptyMap()
    val deletedDirs = mutableListOf<String>()
    val writtenReports = mutableListOf<Pair<String, String>>()

    override suspend fun importFromUriString(uriString: String): MbypkgImportResult = uriImportResult
    override suspend fun importFromFilePath(filePath: String): MbypkgImportResult = fileImportResult

    override suspend fun deleteExtractedDirectory(extractedDirPath: String) {
        deletedDirs.add(extractedDirPath)
    }

    override suspend fun verifyExistingFilePath(path: String?): String? =
        path?.takeIf { it in verifiedPaths }

    override suspend fun resolveCoverPath(imported: ImportedPackage): String? = resolvedCover

    override suspend fun readSessionPackage(workspaceJsonPath: String): SessionPackageDto =
        sessionDtoByPath[workspaceJsonPath] ?: error("Session file missing on device.")

    override suspend fun resolveSessionAssetPaths(
        assetsRootPath: String,
        session: SessionPackageDto
    ): Map<String, String> = resolvedAssets

    override suspend fun writeAnalysisReportFile(workspaceId: String, jsonContent: String): String {
        writtenReports.add(workspaceId to jsonContent)
        return "/cache/reports/${workspaceId}.analysis.json"
    }
}

class FakeLibraryDao : LibraryDao {
    private val packages = MutableStateFlow<List<PackageEntity>>(emptyList())
    private val sessions = MutableStateFlow<List<SessionEntity>>(emptyList())

    override fun observePackages(): Flow<List<PackageEntity>> = packages
    override suspend fun getPackageById(packageId: String): PackageEntity? =
        packages.value.firstOrNull { it.packageId == packageId }

    override suspend fun getPackagesBySource(source: String): List<PackageEntity> =
        packages.value.filter { it.source == source }

    override fun observeAllSessions(): Flow<List<SessionEntity>> = sessions
    override suspend fun getSessionsForPackage(packageId: String): List<SessionEntity> =
        sessions.value.filter { it.packageId == packageId }

    override suspend fun getSessionByKey(sessionKey: String): SessionEntity? =
        sessions.value.firstOrNull { it.sessionKey == sessionKey }

    override suspend fun upsertPackage(pkg: PackageEntity) {
        packages.value = packages.value.filterNot { it.packageId == pkg.packageId } + pkg
    }

    override suspend fun upsertSessions(sessions: List<SessionEntity>) {
        val keys = sessions.map { it.sessionKey }.toSet()
        this.sessions.value = this.sessions.value.filterNot { it.sessionKey in keys } + sessions
    }

    override suspend fun deleteSessionsForPackage(packageId: String) {
        sessions.value = sessions.value.filterNot { it.packageId == packageId }
    }

    override suspend fun deletePackageById(packageId: String) {
        packages.value = packages.value.filterNot { it.packageId == packageId }
        deleteSessionsForPackage(packageId)
    }

    override suspend fun setPackagePendingSync(packageId: String, pending: Boolean) {
        packages.value = packages.value.map {
            if (it.packageId == packageId) it.copy(isCompletedPendingSync = pending) else it
        }
    }
}

class FakeStudyProgressDao : StudyProgressDao {
    private val progress = MutableStateFlow<List<StudyProgressEntity>>(emptyList())

    override fun observeAllProgress(): Flow<List<StudyProgressEntity>> = progress
    override suspend fun getProgress(sessionKey: String): StudyProgressEntity? =
        progress.value.firstOrNull { it.sessionKey == sessionKey }

    override suspend fun upsertProgress(progress: StudyProgressEntity) {
        this.progress.value = this.progress.value.filterNot { it.sessionKey == progress.sessionKey } + progress
    }

    override suspend fun deleteProgress(sessionKey: String) {
        progress.value = progress.value.filterNot { it.sessionKey == sessionKey }
    }
}

class FakeTelemetryDao : TelemetryDao {
    val reports = MutableStateFlow<List<PendingTelemetryEntity>>(emptyList())

    override suspend fun getPending(): List<PendingTelemetryEntity> =
        reports.value.filter { it.status == "PENDING" }

    override fun observePendingCount(): Flow<Int> =
        reports.map { list -> list.count { it.status == "PENDING" } }

    override suspend fun insertReport(entity: PendingTelemetryEntity): Long {
        reports.value = reports.value + entity
        return reports.value.size.toLong()
    }

    override suspend fun updateStatus(reportId: String, status: String, lastError: String?) {
        reports.value = reports.value.map {
            if (it.reportId == reportId) {
                it.copy(status = status, attemptCount = it.attemptCount + 1, lastError = lastError)
            } else {
                it
            }
        }
    }
}
