package com.meloberry.android.domain.usecase

import com.meloberry.android.di.DefaultDispatcher
import com.meloberry.android.domain.logic.ExamTargetOfflineMerger
import com.meloberry.android.domain.model.AnalyticsDashboard
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.repository.LanSyncRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

data class ReviewDashboardSnapshot(
    val pairedDesktop: PairedDesktop?,
    val dashboard: AnalyticsDashboard?,
    val lastSyncedAtUtc: Long?,
    val pendingTelemetryCount: Int,
    val pendingExamMutationCount: Int
)

class ObserveReviewDashboardUseCase @Inject constructor(
    private val lanSyncRepository: LanSyncRepository,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher
) {
    operator fun invoke(): Flow<ReviewDashboardSnapshot> = combine(
        lanSyncRepository.observePairedDesktop(),
        lanSyncRepository.observeCachedDashboard(),
        lanSyncRepository.observePendingExamMutations(),
        lanSyncRepository.observePendingTelemetryCount()
    ) { paired, cachedSnapshot, pendingExams, pendingTelemetry ->
        val mergedDashboard = cachedSnapshot?.dashboard?.let { base ->
            base.copy(
                examTargets = ExamTargetOfflineMerger.applyPendingMutations(
                    cachedExams = base.examTargets,
                    pendingMutations = pendingExams
                )
            )
        }
        ReviewDashboardSnapshot(
            pairedDesktop = paired,
            dashboard = mergedDashboard,
            lastSyncedAtUtc = cachedSnapshot?.syncedAtUtc ?: paired?.lastSyncedAtUtc,
            pendingTelemetryCount = pendingTelemetry,
            pendingExamMutationCount = pendingExams.size
        )
    }.flowOn(defaultDispatcher)
}
