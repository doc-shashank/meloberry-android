package com.meloberry.android.data

import com.meloberry.android.data.model.ComponentPackageDto
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.QuizPackageDto
import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.QuestionKindNormalizer
import com.meloberry.android.domain.logic.SessionAssetPathExtractor
import com.meloberry.android.domain.logic.TelemetryReportBuilder
import com.meloberry.android.domain.model.ResponseAttachmentDto
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.domain.model.TelemetrySessionInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeRecallPayloadAndTelemetryTest {

    @Test
    fun `FreeRecallPayload parses all fields and SessionAssetPathExtractor collects imagePath`() {
        val rawJson = """
            {
              "prompt": "Explain the Frank-Starling mechanism.",
              "modelAnswer": "Increased venous return stretches ventricular myocytes, increasing stroke volume.",
              "keyPoints": ["Venous return / preload", "Optimal sarcomere overlap"],
              "placeholder": "Write from memory...",
              "explanation": "Applies on the ascending limb of the curve.",
              "imagePath": "assets/starling_curve.png",
              "imagePosition": "below"
            }
        """.trimIndent()

        val parsed = SpecPayloadParser.parseFreeRecall(rawJson)
        assertEquals("Explain the Frank-Starling mechanism.", parsed.prompt)
        assertTrue(parsed.modelAnswer.contains("stroke volume"))
        assertEquals(2, parsed.keyPoints?.size)
        assertEquals("assets/starling_curve.png", parsed.imagePath)
        assertEquals("below", parsed.imagePosition)

        val session = SessionPackageDto(
            id = "Session_Cardio",
            name = "Cardio",
            components = listOf(
                ComponentPackageDto(
                    id = "c1",
                    kind = "Quiz",
                    title = "Quiz",
                    quiz = QuizPackageDto(
                        id = "qz1",
                        questions = listOf(
                            QuestionPackageDto(
                                id = "q_fr_1",
                                questionType = "free-recall",
                                payloadJson = rawJson
                            )
                        )
                    )
                )
            )
        )

        val extracted = SessionAssetPathExtractor.extractPaths(session)
        assertTrue(extracted.contains("assets/starling_curve.png"))
        assertEquals("free-recall", QuestionKindNormalizer.toCanonicalKind("FreeRecall"))
        assertEquals("free-recall", QuestionKindNormalizer.toCanonicalKind("free-recall"))
    }

    @Test
    fun `TelemetryReportBuilder classifies free-recall as self-rated and serializes attachments`() {
        val builder = TelemetryReportBuilder()
        assertTrue(TelemetryReportBuilder.isFreeRecallKind("free-recall"))
        assertTrue(TelemetryReportBuilder.isSelfRatedKind("free-recall"))
        assertFalse(TelemetryReportBuilder.isGradedKind("free-recall"))

        val photo = ResponseAttachmentDto(
            attachmentId = "att_abc123456789",
            mimeType = "image/jpeg",
            sha256 = "abc123456789deadbeef",
            widthPx = 1200,
            heightPx = 900,
            dataUri = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/"
        )

        val report = builder.build(
            TelemetrySessionInput(
                workspaceId = "Session_Cardio",
                title = "Cardio",
                startedAtUtc = "2027-01-02T10:00:00Z",
                completedAtUtc = "2027-01-02T10:05:00Z",
                slides = listOf(
                    SlideTelemetryRecord(
                        slideIndex = 0,
                        id = "q_fr_1",
                        kind = "free-recall",
                        activeTimeSpentMs = 45_000L,
                        visitedCount = 1,
                        flashcardRating = "again",
                        userResponse = "Higher venous return stretches cardiac fibers.",
                        modelAnswerRevealed = true,
                        revealCount = 2,
                        ratingSource = "self",
                        userResponseAttachments = listOf(photo)
                    ),
                    SlideTelemetryRecord(
                        slideIndex = 1,
                        id = "q_mcq_1",
                        kind = "mcq",
                        activeTimeSpentMs = 15_000L,
                        visitedCount = 1,
                        checkAttempts = 1,
                        firstTryCorrect = true,
                        isCorrect = true
                    )
                )
            )
        )

        assertEquals(1, report.summary.gradedTotal)
        assertEquals(100.0, report.summary.gradedAccuracyPercent, 0.01)
        assertEquals(1, report.summary.flashcardTotal)
        assertEquals(1, report.summary.flashcardRatings.again)
        assertEquals(listOf("q_fr_1"), report.weakItemIds)

        val frSlide = report.slides.first { it.id == "q_fr_1" }
        assertEquals("Higher venous return stretches cardiac fibers.", frSlide.userResponse)
        assertEquals(true, frSlide.modelAnswerRevealed)
        assertEquals(2, frSlide.revealCount)
        assertEquals("self", frSlide.ratingSource)
        assertEquals(1, frSlide.userResponseAttachments?.size)

        val wireJson = TelemetryReportBuilder.toJson(report)
        assertTrue(wireJson.contains("\"userResponseAttachments\""))
        assertTrue(wireJson.contains("att_abc123456789"))
    }
}
