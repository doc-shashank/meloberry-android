package com.meloberry.android.domain.logic

import com.meloberry.android.domain.model.FlashcardRatingCountsDto
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.domain.model.SessionAnalysisSummaryDto
import com.meloberry.android.domain.model.SlideAnalysisEntryDto
import com.meloberry.android.domain.model.TelemetrySessionInput
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
class TelemetryReportBuilder {

    companion object {
        private val WireJson = Json {
            encodeDefaults = true
            explicitNulls = false
        }

        private val flashcardKinds = setOf("flashcard")
        private val freeRecallKinds = setOf("free-recall", "freerecall")
        private val nonQuestionKinds = setOf(
            "article", "text", "image", "callout", "table", "reveal", "link", "diagram-explore", "diagramexplore"
        )

        fun isFlashcardKind(kind: String): Boolean = kind.trim().lowercase() in flashcardKinds
        fun isFreeRecallKind(kind: String): Boolean = kind.trim().lowercase() in freeRecallKinds
        fun isSelfRatedKind(kind: String): Boolean = isFlashcardKind(kind) || isFreeRecallKind(kind)
        fun isArticleKind(kind: String): Boolean = kind.trim().lowercase() in nonQuestionKinds
        fun isGradedKind(kind: String): Boolean = !isSelfRatedKind(kind) && !isArticleKind(kind)

        fun toJson(report: SessionAnalysisReportDto): String = WireJson.encodeToString(report)
    }

    fun build(input: TelemetrySessionInput): SessionAnalysisReportDto {
        val entries = input.slides.map { rec ->
            SlideAnalysisEntryDto(
                slideIndex = rec.slideIndex,
                id = rec.id,
                kind = rec.kind.trim().lowercase(),
                activeTimeSpentMs = rec.activeTimeSpentMs.coerceAtLeast(0L),
                visitedCount = rec.visitedCount.coerceAtLeast(0),
                checkAttempts = rec.checkAttempts,
                selectedOptionIndices = rec.selectedOptionIndices,
                correctOptionIndices = rec.correctOptionIndices,
                firstTryCorrect = rec.firstTryCorrect,
                isCorrect = rec.isCorrect,
                flipCount = rec.flipCount,
                flashcardRating = rec.flashcardRating,
                refKey = rec.refKey,
                componentId = rec.componentId,
                topicTitle = rec.topicTitle,
                idlePausedMs = rec.idlePausedMs.coerceAtLeast(0L),
                subItemResults = rec.subItemResults,
                selectedDistractors = rec.selectedDistractors,
                sourceWorkspaceId = rec.sourceWorkspaceId,
                sourceQuestionId = rec.sourceQuestionId,
                sourceRefKey = rec.sourceRefKey,
                userResponse = rec.userResponse,
                modelAnswerRevealed = rec.modelAnswerRevealed,
                revealCount = rec.revealCount,
                ratingSource = rec.ratingSource,
                userResponseAttachments = rec.userResponseAttachments?.takeIf { it.isNotEmpty() }
            )
        }

        var gradedTotal = 0
        var gradedCorrectFirstTry = 0
        var gradedCorrectFinal = 0
        var flashcardTotal = 0
        var again = 0
        var hard = 0
        var good = 0
        var easy = 0
        var articlesViewed = 0
        val weakIds = mutableListOf<String>()
        val seenWeak = mutableSetOf<String>()

        for (s in entries) {
            if (isArticleKind(s.kind)) {
                if (s.visitedCount > 0) articlesViewed++
            } else if (isSelfRatedKind(s.kind)) {
                flashcardTotal++
                when (s.flashcardRating?.trim()?.lowercase()) {
                    "again", "needsreview" -> again++
                    "hard" -> hard++
                    "good" -> good++
                    "easy" -> easy++
                }
            } else if (isGradedKind(s.kind)) {
                gradedTotal++
                if (s.firstTryCorrect == true) gradedCorrectFirstTry++
                if (s.isCorrect == true) gradedCorrectFinal++
            }

            if (isWeakSlide(s) && s.id.isNotBlank() && seenWeak.add(s.id)) {
                weakIds.add(s.id)
            }
        }

        val accuracy = if (gradedTotal > 0) {
            (gradedCorrectFinal.toDouble() / gradedTotal.toDouble()) * 100.0
        } else {
            0.0
        }

        val totalDuration = entries.sumOf { it.activeTimeSpentMs }
        val totalIdle = entries.sumOf { it.idlePausedMs }

        return SessionAnalysisReportDto(
            schemaVersion = SessionAnalysisReportDto.CURRENT_SCHEMA_VERSION,
            workspaceId = input.workspaceId,
            title = input.title,
            startedAtUtc = input.startedAtUtc,
            completedAtUtc = input.completedAtUtc,
            totalDurationMs = totalDuration,
            summary = SessionAnalysisSummaryDto(
                totalSlides = entries.size,
                gradedTotal = gradedTotal,
                gradedCorrectFirstTry = gradedCorrectFirstTry,
                gradedCorrectFinal = gradedCorrectFinal,
                gradedAccuracyPercent = accuracy,
                flashcardTotal = flashcardTotal,
                flashcardRatings = FlashcardRatingCountsDto(again, hard, good, easy),
                articleSlidesViewed = articlesViewed
            ),
            slides = entries,
            weakItemIds = weakIds,
            idlePausedMs = totalIdle,
            sessionMode = normalizeSessionMode(input.sessionMode),
            sourceOrigin = input.sourceOrigin,
            subject = input.subject?.takeIf { it.isNotBlank() },
            topic = input.topic?.takeIf { it.isNotBlank() }
        )
    }

    private fun isWeakSlide(slide: SlideAnalysisEntryDto): Boolean {
        if (isSelfRatedKind(slide.kind)) {
            val rating = slide.flashcardRating?.trim()?.lowercase()
            if (rating == "again" || rating == "needsreview") return true
        } else if (isGradedKind(slide.kind)) {
            val attempts = slide.checkAttempts ?: 0
            if (attempts > 0 || slide.isCorrect != null) {
                if (slide.isCorrect != true) return true
                if (attempts >= 3) return true
            }
        }
        if (slide.subItemResults?.any { !it.passed } == true) return true
        return false
    }

    private fun normalizeSessionMode(mode: String): String = when (mode.trim().lowercase()) {
        "review" -> "review"
        "cram" -> "cram"
        else -> "standard"
    }
}
