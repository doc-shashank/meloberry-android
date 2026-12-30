package com.meloberry.android.data.source.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class LanPairRequestDto(
    val pin: String,
    val deviceName: String,
    val platform: String = "android"
)

@Serializable
data class LanPairResponseDto(
    val deviceId: String,
    val deviceName: String,
    val bearerToken: String,
    val serverName: String,
    val certFingerprintSha256: String
)

@Serializable
data class LanPingResponseDto(
    val serverName: String,
    val appVersion: String,
    val dueCount: Int,
    val pendingSyncEpoch: Long
)

@Serializable
data class LanCatalogSessionDto(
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

@Serializable
data class LanCatalogResponseDto(
    val sessions: List<LanCatalogSessionDto> = emptyList(),
    val generatedAtUtc: String
)

@Serializable
data class LanTelemetryItemResultDto(
    val workspaceId: String = "",
    val completedAtUtc: String = "",
    val alreadyIngested: Boolean = false,
    val cardsUpdated: Int = 0,
    val slidesSkipped: Int = 0,
    val reconciledRefKeys: Int = 0,
    val scheduleModified: Boolean = false,
    val error: String? = null
)

@Serializable
data class LanTelemetryBatchResponseDto(
    val results: List<LanTelemetryItemResultDto> = emptyList(),
    val totalIngested: Int = 0,
    val totalAlreadyIngested: Int = 0,
    val dueCount: Int = 0,
    val totalTrackedCards: Int = 0
)

@Serializable
data class LanDeckRequestDto(
    val mode: String,
    val limit: Int,
    val workspaceId: String? = null,
    val leechesOnly: Boolean = false
)

@Serializable
data class ExamTargetRequestDto(
    val examName: String,
    val targetDateUtc: String,
    val dailyCap: Int
)

@Serializable
data class ExamTargetDto(
    val workspaceId: String,
    val examName: String,
    val targetDateUtc: String,
    val dailyCap: Int,
    val updatedAtUtc: String
)

@Serializable
data class AnalyticsKpiSummaryDto(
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

@Serializable
data class ForecastDayPointDto(
    val dateIso: String,
    val dueCount: Int
)

@Serializable
data class AccuracyTrendPointDto(
    val dateIso: String,
    val reviewCount: Int,
    val passedCount: Int,
    val accuracyPercent: Double
)

@Serializable
data class TopicMasteryDto(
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

@Serializable
data class WeakCardDiagnosticDto(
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

@Serializable
data class IngestedSessionSummaryDto(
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

@Serializable
data class AnalyticsDashboardDto(
    val workspaceFilter: String? = null,
    val windowDays: Int? = 30,
    val leechThreshold: Int = 4,
    val kpis: AnalyticsKpiSummaryDto = AnalyticsKpiSummaryDto(),
    val forecast14Days: List<ForecastDayPointDto> = emptyList(),
    val accuracyTrend: List<AccuracyTrendPointDto> = emptyList(),
    val topicMastery: List<TopicMasteryDto> = emptyList(),
    val weakCards: List<WeakCardDiagnosticDto> = emptyList(),
    val examTargets: List<ExamTargetDto> = emptyList(),
    val recentSessions: List<IngestedSessionSummaryDto> = emptyList(),
    val trackedWorkspaceIds: List<String> = emptyList()
)

object LanSyncJson {
    val codec: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun decodePairResponse(raw: String): LanPairResponseDto = codec.decodeFromString(raw)
    fun decodePing(raw: String): LanPingResponseDto = codec.decodeFromString(raw)
    fun decodeCatalog(raw: String): LanCatalogResponseDto = codec.decodeFromString(raw)
    fun decodeTelemetryBatch(raw: String): LanTelemetryBatchResponseDto = codec.decodeFromString(raw)
    fun decodeDashboard(raw: String): AnalyticsDashboardDto = codec.decodeFromString(raw)
    fun decodeExamTarget(raw: String): ExamTargetDto = codec.decodeFromString(raw)
    fun encodePairRequest(req: LanPairRequestDto): String = codec.encodeToString(req)
    fun encodeDeckRequest(req: LanDeckRequestDto): String = codec.encodeToString(req)
    fun encodeExamTargetRequest(req: ExamTargetRequestDto): String = codec.encodeToString(req)
}
