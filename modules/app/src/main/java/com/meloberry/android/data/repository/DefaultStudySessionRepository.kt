package com.meloberry.android.data.repository

import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.PendingTelemetryEntity
import com.meloberry.android.data.db.StudyProgressDao
import com.meloberry.android.data.db.StudyProgressEntity
import com.meloberry.android.data.db.TelemetryDao
import com.meloberry.android.data.db.TelemetryStatus
import com.meloberry.android.data.source.local.AnswerMediaDataSource
import com.meloberry.android.data.source.local.PackageFileDataSource
import com.meloberry.android.di.ApplicationScope
import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.logic.SlideFlattener
import com.meloberry.android.domain.logic.TelemetryReportBuilder
import com.meloberry.android.domain.model.CameraCaptureTarget
import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.LoadedStudySession
import com.meloberry.android.domain.model.ResponseAttachmentDto
import com.meloberry.android.domain.model.SavedAnswerPhoto
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.domain.repository.StudySessionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultStudySessionRepository @Inject constructor(
    private val libraryDao: LibraryDao,
    private val progressDao: StudyProgressDao,
    private val telemetryDao: TelemetryDao,
    private val fileDataSource: PackageFileDataSource,
    private val answerMediaDataSource: AnswerMediaDataSource,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val externalScope: CoroutineScope
) : StudySessionRepository {

    companion object {
        private val DraftJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    override suspend fun loadSession(sessionKey: String): Result<LoadedStudySession> =
        withContext(ioDispatcher) {
            runCatching {
                val sessionEntity = libraryDao.getSessionByKey(sessionKey)
                    ?: error("Session not found.")
                val pkgEntity = libraryDao.getPackageById(sessionEntity.packageId)
                val progress = progressDao.getProgress(sessionKey)
                val sessionDto = fileDataSource.readSessionPackage(sessionEntity.workspaceJsonPath)
                val slides = SlideFlattener.flatten(sessionDto)
                val resolvedAssets = fileDataSource.resolveSessionAssetPaths(
                    assetsRootPath = sessionEntity.assetsRootPath,
                    session = sessionDto
                )

                val sessionMode = when (pkgEntity?.source) {
                    PackageSource.REVIEW_DECK -> "review"
                    PackageSource.CRAM_DECK -> "cram"
                    else -> "standard"
                }

                val restoredSlideIndex = (progress?.lastSlideIndex ?: 0)
                    .coerceIn(0, (slides.size - 1).coerceAtLeast(0))

                val restoredDrafts: Map<String, FreeRecallDraft> = progress?.freeRecallDraftsJson
                    ?.takeIf { it.isNotBlank() }
                    ?.let { raw ->
                        runCatching { DraftJson.decodeFromString<Map<String, FreeRecallDraft>>(raw) }
                            .getOrDefault(emptyMap())
                    }
                    ?: emptyMap()

                LoadedStudySession(
                    sessionKey = sessionKey,
                    packageId = sessionEntity.packageId,
                    workspaceId = sessionDto.id.ifBlank { sessionEntity.sessionId },
                    title = sessionEntity.title,
                    subject = sessionEntity.subject.takeIf { it.isNotBlank() },
                    topic = sessionEntity.topic.takeIf { it.isNotBlank() },
                    sessionMode = sessionMode,
                    slides = slides,
                    initialSlideIndex = restoredSlideIndex,
                    initialRevealedStage = progress?.revealedStageIndex ?: 0,
                    assetsRootPath = sessionEntity.assetsRootPath,
                    resolvedAssetPaths = resolvedAssets,
                    initialFreeRecallDrafts = restoredDrafts
                )
            }
        }

    override suspend fun saveProgress(
        sessionKey: String,
        slideIndex: Int,
        revealedStageIndex: Int,
        totalSlides: Int,
        freeRecallDrafts: Map<String, FreeRecallDraft>
    ) {
        if (sessionKey.isBlank() || totalSlides <= 0) return
        val draftsJson = freeRecallDrafts
            .takeIf { it.isNotEmpty() }
            ?.let { DraftJson.encodeToString(it) }
        externalScope.launch(ioDispatcher) {
            progressDao.upsertProgress(
                StudyProgressEntity(
                    sessionKey = sessionKey,
                    lastSlideIndex = slideIndex,
                    revealedStageIndex = revealedStageIndex,
                    totalSlides = totalSlides,
                    updatedAtUtc = System.currentTimeMillis(),
                    freeRecallDraftsJson = draftsJson
                )
            )
        }
    }

    override suspend fun recordCompletedSession(
        packageId: String,
        report: SessionAnalysisReportDto,
        reportJson: String
    ): String = externalScope.async(ioDispatcher) {
        val reportId = UUID.randomUUID().toString()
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
        if (packageId.isNotBlank()) {
            libraryDao.setPackagePendingSync(packageId, pending = true)
        }
        reportId
    }.await()

    override suspend fun exportAnalysisReportFile(report: SessionAnalysisReportDto): Result<String> =
        withContext(ioDispatcher) {
            runCatching {
                val jsonContent = TelemetryReportBuilder.toJson(report)
                fileDataSource.writeAnalysisReportFile(report.workspaceId, jsonContent)
            }
        }

    override suspend fun createCameraCaptureTarget(sessionKey: String): Result<CameraCaptureTarget> =
        answerMediaDataSource.createTempCameraCaptureTarget(sessionKey)

    override suspend fun importAnswerPhoto(
        sessionKey: String,
        questionId: String,
        sourceUriString: String
    ): Result<SavedAnswerPhoto> =
        answerMediaDataSource.importAndCompressPhoto(sessionKey, questionId, sourceUriString)

    override suspend fun deleteAnswerPhoto(filePath: String) {
        answerMediaDataSource.deletePhoto(filePath)
    }

    override suspend fun encodeAnswerAttachments(filePaths: List<String>): List<ResponseAttachmentDto> =
        answerMediaDataSource.encodeAttachmentsForTelemetry(filePaths)
}
