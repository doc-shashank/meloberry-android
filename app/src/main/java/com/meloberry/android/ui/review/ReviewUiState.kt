package com.meloberry.android.ui.review

import com.meloberry.android.domain.model.AnalyticsDashboard
import com.meloberry.android.domain.model.ExamTarget
import com.meloberry.android.ui.common.UserMessage

data class ReviewUiState(
    val dashboard: AnalyticsDashboard? = null,
    val mergedExamTargets: List<ExamTarget> = emptyList(),
    val syncedAtUtc: Long? = null,
    val isPaired: Boolean = false,
    val pendingExamMutationCount: Int = 0,
    val isBusy: Boolean = false,
    val pendingLaunchSessionKey: String? = null,
    val userMessages: List<UserMessage> = emptyList()
)
