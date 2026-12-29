package com.meloberry.android.domain.usecase

import com.meloberry.android.domain.logic.TelemetryReportBuilder
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.domain.model.TelemetrySessionInput
import com.meloberry.android.domain.repository.StudySessionRepository
import javax.inject.Inject

data class CompletedStudySession(
    val report: SessionAnalysisReportDto,
    val reportId: String
)

class CompleteStudySessionUseCase @Inject constructor(
    private val studySessionRepository: StudySessionRepository
) {
    private val reportBuilder = TelemetryReportBuilder()

    suspend operator fun invoke(
        packageId: String,
        input: TelemetrySessionInput
    ): CompletedStudySession {
        val report = reportBuilder.build(input)
        val reportJson = TelemetryReportBuilder.toJson(report)
        val reportId = studySessionRepository.recordCompletedSession(
            packageId = packageId,
            report = report,
            reportJson = reportJson
        )
        return CompletedStudySession(report = report, reportId = reportId)
    }
}
