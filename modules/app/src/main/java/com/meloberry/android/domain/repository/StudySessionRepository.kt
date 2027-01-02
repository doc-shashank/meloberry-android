package com.meloberry.android.domain.repository

import com.meloberry.android.domain.model.CameraCaptureTarget
import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.LoadedStudySession
import com.meloberry.android.domain.model.ResponseAttachmentDto
import com.meloberry.android.domain.model.SavedAnswerPhoto
import com.meloberry.android.domain.model.SessionAnalysisReportDto

interface StudySessionRepository {
    suspend fun loadSession(sessionKey: String): Result<LoadedStudySession>

    suspend fun saveProgress(
        sessionKey: String,
        slideIndex: Int,
        revealedStageIndex: Int,
        totalSlides: Int,
        freeRecallDrafts: Map<String, FreeRecallDraft> = emptyMap()
    )

    suspend fun recordCompletedSession(
        packageId: String,
        report: SessionAnalysisReportDto,
        reportJson: String
    ): String

    suspend fun exportAnalysisReportFile(report: SessionAnalysisReportDto): Result<String>

    suspend fun createCameraCaptureTarget(sessionKey: String): Result<CameraCaptureTarget>

    suspend fun importAnswerPhoto(
        sessionKey: String,
        questionId: String,
        sourceUriString: String
    ): Result<SavedAnswerPhoto>

    suspend fun deleteAnswerPhoto(filePath: String)

    suspend fun encodeAnswerAttachments(filePaths: List<String>): List<ResponseAttachmentDto>
}
