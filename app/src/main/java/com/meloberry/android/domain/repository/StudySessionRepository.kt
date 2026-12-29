package com.meloberry.android.domain.repository

import com.meloberry.android.domain.model.LoadedStudySession
import com.meloberry.android.domain.model.SessionAnalysisReportDto

interface StudySessionRepository {
    suspend fun loadSession(sessionKey: String): Result<LoadedStudySession>

    suspend fun saveProgress(
        sessionKey: String,
        slideIndex: Int,
        revealedStageIndex: Int,
        totalSlides: Int
    )

    suspend fun recordCompletedSession(
        packageId: String,
        report: SessionAnalysisReportDto,
        reportJson: String
    ): String

    suspend fun exportAnalysisReportFile(report: SessionAnalysisReportDto): Result<String>
}
