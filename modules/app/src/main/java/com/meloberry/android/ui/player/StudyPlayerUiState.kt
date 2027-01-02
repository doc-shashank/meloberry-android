package com.meloberry.android.ui.player

import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.ui.common.UserMessage

enum class SlideDockStatus {
    Unvisited,
    Viewed,
    Answered,
    Correct,
    Wrong
}

data class PendingCameraCapture(
    val questionId: String,
    val contentUriString: String,
    val tempFilePath: String
)

data class StudyPlayerUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val sessionTitle: String = "",
    val resolvedAssetPaths: Map<String, String> = emptyMap(),
    val slides: List<PlayableSlide> = emptyList(),
    val initialSlideIndex: Int = 0,
    val currentSlideIndex: Int = 0,
    val showResumeBanner: Boolean = false,
    val slideStatuses: Map<Int, SlideDockStatus> = emptyMap(),
    val revealedStageBySlide: Map<Int, Int> = emptyMap(),
    val freeRecallDrafts: Map<String, FreeRecallDraft> = emptyMap(),
    val pendingCameraCapture: PendingCameraCapture? = null,
    val completedReport: SessionAnalysisReportDto? = null,
    val savedTelemetryId: String? = null,
    val pendingShareFilePath: String? = null,
    val userMessages: List<UserMessage> = emptyList()
)
