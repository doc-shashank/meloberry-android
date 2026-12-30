package com.meloberry.android.data.mapper

import com.meloberry.android.data.db.CachedDashboardEntity
import com.meloberry.android.data.db.ExamMutationAction
import com.meloberry.android.data.db.PairedDesktopEntity
import com.meloberry.android.data.db.PendingExamMutationEntity
import com.meloberry.android.data.source.remote.AccuracyTrendPointDto
import com.meloberry.android.data.source.remote.AnalyticsDashboardDto
import com.meloberry.android.data.source.remote.AnalyticsKpiSummaryDto
import com.meloberry.android.data.source.remote.ExamTargetDto
import com.meloberry.android.data.source.remote.ForecastDayPointDto
import com.meloberry.android.data.source.remote.IngestedSessionSummaryDto
import com.meloberry.android.data.source.remote.LanCatalogSessionDto
import com.meloberry.android.data.source.remote.LanSyncJson
import com.meloberry.android.data.source.remote.TopicMasteryDto
import com.meloberry.android.data.source.remote.WeakCardDiagnosticDto
import com.meloberry.android.domain.model.AccuracyTrendPoint
import com.meloberry.android.domain.model.AnalyticsDashboard
import com.meloberry.android.domain.model.AnalyticsKpiSummary
import com.meloberry.android.domain.model.CachedAnalyticsSnapshot
import com.meloberry.android.domain.model.ExamMutationKind
import com.meloberry.android.domain.model.ExamTarget
import com.meloberry.android.domain.model.ForecastDayPoint
import com.meloberry.android.domain.model.IngestedSessionSummary
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.TopicMastery
import com.meloberry.android.domain.model.WeakCardDiagnostic

fun PairedDesktopEntity.toDomain(): PairedDesktop = PairedDesktop(
    deviceId = deviceId,
    serverName = serverName,
    host = host,
    port = port,
    certFingerprintSha256 = certFingerprintSha256,
    lastSyncedAtUtc = lastSyncedAtUtc
)

fun PendingExamMutationEntity.toDomain(): PendingExamMutation = PendingExamMutation(
    workspaceId = workspaceId,
    kind = ExamMutationKind.fromWireValue(action),
    examName = examName,
    targetDateUtc = targetDateUtc,
    dailyCap = dailyCap,
    queuedAtUtc = queuedAtUtc
)

fun PendingExamMutation.toEntity(): PendingExamMutationEntity = PendingExamMutationEntity(
    workspaceId = workspaceId,
    action = when (kind) {
        ExamMutationKind.UPSERT -> ExamMutationAction.UPSERT
        ExamMutationKind.DELETE -> ExamMutationAction.DELETE
    },
    examName = examName,
    targetDateUtc = targetDateUtc,
    dailyCap = dailyCap,
    queuedAtUtc = queuedAtUtc
)

fun LanCatalogSessionDto.toDomain(): RemoteCatalogSession = RemoteCatalogSession(
    sessionId = sessionId,
    name = name,
    description = description,
    subject = subject,
    topic = topic,
    articleCount = articleCount,
    questionCount = questionCount,
    updatedAtUtc = updatedAtUtc,
    contentHashSha256 = contentHashSha256
)

fun AnalyticsKpiSummaryDto.toDomain(): AnalyticsKpiSummary = AnalyticsKpiSummary(
    totalTrackedCards = totalTrackedCards,
    dueTodayCount = dueTodayCount,
    overdueCount = overdueCount,
    currentStreakDays = currentStreakDays,
    bestStreakDays = bestStreakDays,
    recentFirstTryAccuracyPercent = recentFirstTryAccuracyPercent,
    recentFinalAccuracyPercent = recentFinalAccuracyPercent,
    activeLeechCount = activeLeechCount,
    totalReviewsInWindow = totalReviewsInWindow,
    sessionsInWindow = sessionsInWindow
)

fun ForecastDayPointDto.toDomain(): ForecastDayPoint = ForecastDayPoint(
    dateIso = dateIso,
    dueCount = dueCount
)

fun AccuracyTrendPointDto.toDomain(): AccuracyTrendPoint = AccuracyTrendPoint(
    dateIso = dateIso,
    reviewCount = reviewCount,
    passedCount = passedCount,
    accuracyPercent = accuracyPercent
)

fun TopicMasteryDto.toDomain(): TopicMastery = TopicMastery(
    workspaceId = workspaceId,
    componentId = componentId,
    topicTitle = topicTitle,
    cardCount = cardCount,
    masteredCount = masteredCount,
    dueCount = dueCount,
    leechCount = leechCount,
    masteryPercent = masteryPercent,
    avgMultiplier = avgMultiplier
)

fun WeakCardDiagnosticDto.toDomain(): WeakCardDiagnostic = WeakCardDiagnostic(
    workspaceId = workspaceId,
    questionId = questionId,
    refKey = refKey,
    componentId = componentId,
    topicTitle = topicTitle,
    questionKind = questionKind,
    lapses = lapses,
    reps = reps,
    intervalDays = intervalDays,
    multiplier = multiplier,
    isLeech = isLeech,
    nextDueAtUtc = nextDueAtUtc,
    avgTimeSpentMs = avgTimeSpentMs,
    reviewCount = reviewCount,
    topDistractors = topDistractors,
    topMissedSubItems = topMissedSubItems
)

fun ExamTargetDto.toDomain(): ExamTarget = ExamTarget(
    workspaceId = workspaceId,
    examName = examName,
    targetDateUtc = targetDateUtc,
    dailyCap = dailyCap,
    updatedAtUtc = updatedAtUtc
)

fun IngestedSessionSummaryDto.toDomain(): IngestedSessionSummary = IngestedSessionSummary(
    workspaceId = workspaceId,
    title = title,
    completedAtUtc = completedAtUtc,
    sessionMode = sessionMode,
    gradedAccuracyPercent = gradedAccuracyPercent,
    totalDurationMs = totalDurationMs,
    gradedTotal = gradedTotal,
    gradedCorrectFirstTry = gradedCorrectFirstTry,
    gradedCorrectFinal = gradedCorrectFinal,
    flashcardTotal = flashcardTotal,
    weakItemCount = weakItemCount,
    subject = subject,
    topic = topic
)

fun AnalyticsDashboardDto.toDomain(): AnalyticsDashboard = AnalyticsDashboard(
    workspaceFilter = workspaceFilter,
    windowDays = windowDays,
    leechThreshold = leechThreshold,
    kpis = kpis.toDomain(),
    forecast14Days = forecast14Days.map { it.toDomain() },
    accuracyTrend = accuracyTrend.map { it.toDomain() },
    topicMastery = topicMastery.map { it.toDomain() },
    weakCards = weakCards.map { it.toDomain() },
    examTargets = examTargets.map { it.toDomain() },
    recentSessions = recentSessions.map { it.toDomain() },
    trackedWorkspaceIds = trackedWorkspaceIds
)

fun CachedDashboardEntity.toDomainOrNull(): CachedAnalyticsSnapshot? {
    val dto = runCatching { LanSyncJson.decodeDashboard(jsonPayload) }.getOrNull() ?: return null
    return CachedAnalyticsSnapshot(
        dashboard = dto.toDomain(),
        syncedAtUtc = syncedAtUtc
    )
}
