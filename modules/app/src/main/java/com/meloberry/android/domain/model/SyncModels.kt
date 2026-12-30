package com.meloberry.android.domain.model

data class PairedDesktop(
    val deviceId: String,
    val serverName: String,
    val host: String,
    val port: Int,
    val certFingerprintSha256: String,
    val lastSyncedAtUtc: Long? = null
)

data class DiscoveredDesktop(
    val serviceName: String,
    val displayName: String,
    val host: String,
    val port: Int,
    val fingerprintPrefix: String
)

data class RemoteCatalogSession(
    val sessionId: String,
    val name: String,
    val description: String? = null,
    val subject: String = "",
    val topic: String = "",
    val articleCount: Int = 0,
    val questionCount: Int = 0,
    val updatedAtUtc: String? = null,
    val contentHashSha256: String
)

data class AnalyticsKpiSummary(
    val totalTrackedCards: Int = 0,
    val dueTodayCount: Int = 0,
    val overdueCount: Int = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val recentFirstTryAccuracyPercent: Double = 0.0,
    val recentFinalAccuracyPercent: Double = 0.0,
    val activeLeechCount: Int = 0,
    val totalReviewsInWindow: Int = 0,
    val sessionsInWindow: Int = 0
)

data class ForecastDayPoint(
    val dateIso: String,
    val dueCount: Int
)

data class AccuracyTrendPoint(
    val dateIso: String,
    val reviewCount: Int,
    val passedCount: Int,
    val accuracyPercent: Double
)

data class TopicMastery(
    val workspaceId: String,
    val componentId: String? = null,
    val topicTitle: String,
    val cardCount: Int = 0,
    val masteredCount: Int = 0,
    val dueCount: Int = 0,
    val leechCount: Int = 0,
    val masteryPercent: Double = 0.0,
    val avgMultiplier: Double = 0.0
)

data class WeakCardDiagnostic(
    val workspaceId: String,
    val questionId: String,
    val refKey: String? = null,
    val componentId: String? = null,
    val topicTitle: String? = null,
    val questionKind: String = "",
    val lapses: Int = 0,
    val reps: Int = 0,
    val intervalDays: Double = 0.0,
    val multiplier: Double = 0.0,
    val isLeech: Boolean = false,
    val nextDueAtUtc: String = "",
    val avgTimeSpentMs: Long = 0L,
    val reviewCount: Int = 0,
    val topDistractors: List<String> = emptyList(),
    val topMissedSubItems: List<String> = emptyList()
)

data class ExamTarget(
    val workspaceId: String,
    val examName: String,
    val targetDateUtc: String,
    val dailyCap: Int,
    val updatedAtUtc: String
)

data class IngestedSessionSummary(
    val workspaceId: String,
    val title: String? = null,
    val completedAtUtc: String = "",
    val sessionMode: String = "standard",
    val gradedAccuracyPercent: Double = 0.0,
    val totalDurationMs: Long = 0L,
    val gradedTotal: Int = 0,
    val gradedCorrectFirstTry: Int = 0,
    val gradedCorrectFinal: Int = 0,
    val flashcardTotal: Int = 0,
    val weakItemCount: Int = 0,
    val subject: String? = null,
    val topic: String? = null
)

data class AnalyticsDashboard(
    val workspaceFilter: String? = null,
    val windowDays: Int? = 30,
    val leechThreshold: Int = 4,
    val kpis: AnalyticsKpiSummary = AnalyticsKpiSummary(),
    val forecast14Days: List<ForecastDayPoint> = emptyList(),
    val accuracyTrend: List<AccuracyTrendPoint> = emptyList(),
    val topicMastery: List<TopicMastery> = emptyList(),
    val weakCards: List<WeakCardDiagnostic> = emptyList(),
    val examTargets: List<ExamTarget> = emptyList(),
    val recentSessions: List<IngestedSessionSummary> = emptyList(),
    val trackedWorkspaceIds: List<String> = emptyList()
)

data class CachedAnalyticsSnapshot(
    val dashboard: AnalyticsDashboard,
    val syncedAtUtc: Long
)

enum class ExamMutationKind(val wireValue: String) {
    UPSERT("UPSERT"),
    DELETE("DELETE");

    companion object {
        fun fromWireValue(raw: String): ExamMutationKind =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: UPSERT
    }
}

data class PendingExamMutation(
    val workspaceId: String,
    val kind: ExamMutationKind,
    val examName: String? = null,
    val targetDateUtc: String? = null,
    val dailyCap: Int? = null,
    val queuedAtUtc: Long
)

data class PairingQrData(
    val host: String,
    val port: Int,
    val pin: String,
    val certFingerprintSha256: String,
    val serverName: String
)

sealed class SyncOutcome {
    data object NotPaired : SyncOutcome()
    data class Success(
        val telemetryUploaded: Int,
        val examsSynced: Int,
        val examsRejected: Int = 0,
        val refreshedPinnedSessions: Int,
        val catalogCount: Int
    ) : SyncOutcome()
    data class Revoked(val message: String) : SyncOutcome()
    data class OfflineOrFailed(val message: String) : SyncOutcome()
}

sealed class ExamMutationOutcome {
    data object Synced : ExamMutationOutcome()
    data class QueuedOffline(val reason: String) : ExamMutationOutcome()
    data class Rejected(val message: String) : ExamMutationOutcome()
    data class Revoked(val message: String) : ExamMutationOutcome()
}

sealed class ExamMutationPushResult {
    data object Accepted : ExamMutationPushResult()
    data class Revoked(val message: String) : ExamMutationPushResult()
    data class Rejected(val statusCode: Int, val message: String) : ExamMutationPushResult()
    data class TransientFailure(val message: String) : ExamMutationPushResult()
}
