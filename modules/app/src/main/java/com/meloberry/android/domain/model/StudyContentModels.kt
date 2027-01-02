package com.meloberry.android.domain.model

import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.data.model.QuestionPackageDto
import kotlinx.serialization.Serializable

sealed class PlayableSlide {
    abstract val slideIndex: Int
    abstract val componentId: String
    abstract val title: String
    abstract val refKey: String?

    data class ArticleSlide(
        override val slideIndex: Int,
        override val componentId: String,
        override val title: String,
        val blocks: List<ArticleBlockPackageDto>,
        val stageIndices: List<Int>,
        override val refKey: String? = null,
        val links: List<ArticleLinkCardDto> = emptyList()
    ) : PlayableSlide()

    data class QuestionSlide(
        override val slideIndex: Int,
        override val componentId: String,
        val componentTitle: String,
        val question: QuestionPackageDto,
        override val refKey: String? = null
    ) : PlayableSlide() {
        override val title: String
            get() = componentTitle.ifBlank { question.questionType }
    }

    data class CaseStudySlide(
        override val slideIndex: Int,
        override val componentId: String,
        override val title: String,
        val vignetteBlocks: List<ArticleBlockPackageDto>,
        val questions: List<QuestionPackageDto>,
        override val refKey: String? = null,
        val links: List<ArticleLinkCardDto> = emptyList()
    ) : PlayableSlide()
}

data class LoadedStudySession(
    val sessionKey: String,
    val packageId: String,
    val workspaceId: String,
    val title: String,
    val subject: String?,
    val topic: String?,
    val sessionMode: String,
    val slides: List<PlayableSlide>,
    val initialSlideIndex: Int,
    val initialRevealedStage: Int,
    val assetsRootPath: String,
    val resolvedAssetPaths: Map<String, String> = emptyMap(),
    val initialFreeRecallDrafts: Map<String, FreeRecallDraft> = emptyMap()
)

@Serializable
data class ResponseAttachmentDto(
    val attachmentId: String,
    val mimeType: String,
    val sha256: String,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val dataUri: String? = null
)

@Serializable
data class FreeRecallDraft(
    val text: String = "",
    val attachmentPaths: List<String> = emptyList(),
    val rating: String? = null,
    val modelAnswerRevealed: Boolean = false,
    val revealCount: Int = 0
)

data class SavedAnswerPhoto(
    val filePath: String,
    val sha256: String,
    val widthPx: Int,
    val heightPx: Int
)

data class CameraCaptureTarget(
    val contentUriString: String,
    val tempFilePath: String
)

data class SlideTimerMetrics(
    val visitedCount: Int = 0,
    val activeTimeSpentMs: Long = 0L,
    val idlePausedMs: Long = 0L
)

@Serializable
data class SubItemResultDto(
    val subItemId: String,
    val label: String? = null,
    val passed: Boolean,
    val selectedValue: String? = null
)

@Serializable
data class FlashcardRatingCountsDto(
    val again: Int = 0,
    val hard: Int = 0,
    val good: Int = 0,
    val easy: Int = 0
)

@Serializable
data class SessionAnalysisSummaryDto(
    val totalSlides: Int,
    val gradedTotal: Int,
    val gradedCorrectFirstTry: Int,
    val gradedCorrectFinal: Int,
    val gradedAccuracyPercent: Double,
    val flashcardTotal: Int,
    val flashcardRatings: FlashcardRatingCountsDto,
    val articleSlidesViewed: Int
)

@Serializable
data class SlideAnalysisEntryDto(
    val slideIndex: Int,
    val id: String,
    val kind: String,
    val activeTimeSpentMs: Long,
    val visitedCount: Int,
    val checkAttempts: Int? = null,
    val selectedOptionIndices: List<Int>? = null,
    val correctOptionIndices: List<Int>? = null,
    val firstTryCorrect: Boolean? = null,
    val isCorrect: Boolean? = null,
    val flipCount: Int? = null,
    val flashcardRating: String? = null,
    val refKey: String? = null,
    val componentId: String? = null,
    val topicTitle: String? = null,
    val idlePausedMs: Long = 0L,
    val subItemResults: List<SubItemResultDto>? = null,
    val selectedDistractors: List<String>? = null,
    val sourceWorkspaceId: String? = null,
    val sourceQuestionId: String? = null,
    val sourceRefKey: String? = null,
    val userResponse: String? = null,
    val modelAnswerRevealed: Boolean? = null,
    val revealCount: Int? = null,
    val ratingSource: String? = null,
    val userResponseAttachments: List<ResponseAttachmentDto>? = null
)

@Serializable
data class SessionAnalysisReportDto(
    val schemaVersion: String = CURRENT_SCHEMA_VERSION,
    val workspaceId: String,
    val title: String,
    val startedAtUtc: String,
    val completedAtUtc: String,
    val totalDurationMs: Long,
    val summary: SessionAnalysisSummaryDto,
    val slides: List<SlideAnalysisEntryDto>,
    val weakItemIds: List<String>,
    val idlePausedMs: Long = 0L,
    val sessionMode: String = "standard",
    val sourceOrigin: String? = null,
    val subject: String? = null,
    val topic: String? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = "1.0"
    }
}

data class SlideTelemetryRecord(
    val slideIndex: Int,
    val id: String,
    val kind: String,
    val activeTimeSpentMs: Long,
    val idlePausedMs: Long = 0L,
    val visitedCount: Int = 0,
    val checkAttempts: Int? = null,
    val selectedOptionIndices: List<Int>? = null,
    val correctOptionIndices: List<Int>? = null,
    val firstTryCorrect: Boolean? = null,
    val isCorrect: Boolean? = null,
    val flipCount: Int? = null,
    val flashcardRating: String? = null,
    val refKey: String? = null,
    val componentId: String? = null,
    val topicTitle: String? = null,
    val subItemResults: List<SubItemResultDto>? = null,
    val selectedDistractors: List<String>? = null,
    val sourceWorkspaceId: String? = null,
    val sourceQuestionId: String? = null,
    val sourceRefKey: String? = null,
    val userResponse: String? = null,
    val modelAnswerRevealed: Boolean? = null,
    val revealCount: Int? = null,
    val ratingSource: String? = null,
    val userResponseAttachments: List<ResponseAttachmentDto>? = null
)

data class TelemetrySessionInput(
    val workspaceId: String,
    val title: String,
    val sessionMode: String = "standard",
    val sourceOrigin: String = "android-lan",
    val subject: String? = null,
    val topic: String? = null,
    val startedAtUtc: String,
    val completedAtUtc: String,
    val slides: List<SlideTelemetryRecord>
)
