package com.meloberry.android.ui.player

import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.ui.common.UserMessage

data class StudyPlayerUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val sessionTitle: String = "",
    val resolvedAssetPaths: Map<String, String> = emptyMap(),
    val slides: List<PlayableSlide> = emptyList(),
    val initialSlideIndex: Int = 0,
    val currentSlideIndex: Int = 0,
    val revealedStageBySlide: Map<Int, Int> = emptyMap(),
    val completedReport: SessionAnalysisReportDto? = null,
    val savedTelemetryId: String? = null,
    val pendingShareFilePath: String? = null,
    val userMessages: List<UserMessage> = emptyList()
)
