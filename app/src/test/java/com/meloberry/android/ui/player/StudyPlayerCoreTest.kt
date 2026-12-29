package com.meloberry.android.ui.player

import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.ComponentPackageDto
import com.meloberry.android.data.model.OptionPackageDto
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.QuizPackageDto
import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.data.model.SidePackageDto
import com.meloberry.android.domain.logic.SlideFlattener
import com.meloberry.android.domain.logic.StudyTimerTracker
import com.meloberry.android.domain.logic.TelemetryReportBuilder
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.domain.model.SubItemResultDto
import com.meloberry.android.domain.model.TelemetrySessionInput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPlayerCoreTest {

    @Test
    fun slideFlattener_preservesArticleStagesQuizQuestionsAndCaseStudyVignette() {
        val session = SessionPackageDto(
            id = "Session_001",
            name = "Cardio",
            subject = "Medicine",
            topic = "Cardiology",
            components = listOf(
                ComponentPackageDto(
                    id = "Comp_Art",
                    index = 0,
                    kind = "Article",
                    title = "Overview",
                    refKey = "art_overview",
                    articleBlocks = listOf(
                        ArticleBlockPackageDto(id = "B1", index = 0, kind = "Text", textContent = "Intro", stageIndex = 0),
                        ArticleBlockPackageDto(id = "B2", index = 1, kind = "Callout", textContent = "Pearl", stageIndex = 2)
                    )
                ),
                ComponentPackageDto(
                    id = "Comp_Quiz",
                    index = 1,
                    kind = "Quiz",
                    title = "Check",
                    quiz = QuizPackageDto(
                        id = "Quiz_1",
                        questions = listOf(
                            QuestionPackageDto(
                                id = "Q_1",
                                index = 0,
                                questionType = "Mcq",
                                promptText = "Q1?",
                                options = listOf(OptionPackageDto(0, "A", isCorrect = true)),
                                refKey = "q_1",
                                sourceWorkspaceId = "Origin_WS",
                                sourceQuestionId = "Origin_Q1",
                                sourceRefKey = "origin_ref"
                            ),
                            QuestionPackageDto(
                                id = "Q_2",
                                index = 1,
                                questionType = "Flashcard",
                                front = SidePackageDto("Front", null, "top"),
                                back = SidePackageDto("Back", null, "top")
                            )
                        )
                    )
                ),
                ComponentPackageDto(
                    id = "Comp_Case",
                    index = 2,
                    kind = "CaseStudy",
                    title = "Patient X",
                    articleBlocks = listOf(
                        ArticleBlockPackageDto(id = "CB1", index = 0, kind = "Text", textContent = "65M with chest pain")
                    ),
                    quiz = QuizPackageDto(
                        id = "CaseQuiz_1",
                        questions = listOf(
                            QuestionPackageDto(id = "CQ_1", index = 0, questionType = "Mcq", promptText = "Diagnosis?")
                        )
                    )
                )
            )
        )

        val slides = SlideFlattener.flatten(session)
        assertEquals(4, slides.size)

        val art = slides[0] as PlayableSlide.ArticleSlide
        assertEquals(listOf(0, 2), art.stageIndices)
        assertEquals("art_overview", art.refKey)

        val q1 = slides[1] as PlayableSlide.QuestionSlide
        assertEquals("Q_1", q1.question.id)
        assertEquals("Origin_WS", q1.question.sourceWorkspaceId)
        assertEquals("Origin_Q1", q1.question.sourceQuestionId)
        assertEquals("origin_ref", q1.question.sourceRefKey)

        val q2 = slides[2] as PlayableSlide.QuestionSlide
        assertEquals("Q_2", q2.question.id)

        val cs = slides[3] as PlayableSlide.CaseStudySlide
        assertEquals(1, cs.vignetteBlocks.size)
        assertEquals(1, cs.questions.size)
    }

    @Test
    fun studyTimerTracker_tracksActiveTimePausesOnIdleAndAppLifecycle() {
        var nowMs = 1_000L
        val tracker = StudyTimerTracker(clockMs = { nowMs }, idleTimeoutMs = 60_000L)

        tracker.onSlideEntered(slideIndex = 0)
        nowMs += 15_000L // 15s active
        tracker.onUserInteraction()
        nowMs += 80_000L // 60s active + 20s idle paused
        tracker.onSlideEntered(slideIndex = 1)

        val s0 = tracker.getMetrics(0)
        assertEquals(1, s0.visitedCount)
        assertEquals(75_000L, s0.activeTimeSpentMs)
        assertEquals(20_000L, s0.idlePausedMs)

        // Pause app lifecycle while on slide 1
        nowMs += 5_000L
        tracker.onAppPaused()
        nowMs += 30_000L // backgrounded -> does NOT count as active time
        tracker.onAppResumed()
        nowMs += 4_000L
        tracker.stop()

        val s1 = tracker.getMetrics(1)
        assertEquals(1, s1.visitedCount)
        assertEquals(9_000L, s1.activeTimeSpentMs)
    }

    @Test
    fun telemetryReportBuilder_emitsExactDesktopV1SchemaWithCanonicalWeakItemsAndOriginMetadata() {
        val builder = TelemetryReportBuilder()
        val report = builder.build(
            TelemetrySessionInput(
                workspaceId = "Review_20261228",
                title = "Daily Review",
                sessionMode = "review",
                sourceOrigin = "android-lan",
                subject = "Medicine",
                topic = "Cardiology",
                startedAtUtc = "2026-12-28T10:00:00Z",
                completedAtUtc = "2026-12-28T10:05:00Z",
                slides = listOf(
                    SlideTelemetryRecord(
                        slideIndex = 0,
                        id = "Comp_Art",
                        kind = "article",
                        activeTimeSpentMs = 8_000L,
                        idlePausedMs = 0L,
                        visitedCount = 1
                    ),
                    SlideTelemetryRecord(
                        slideIndex = 1,
                        id = "Q_Pass",
                        kind = "mcq",
                        activeTimeSpentMs = 9_000L,
                        idlePausedMs = 0L,
                        visitedCount = 1,
                        checkAttempts = 1,
                        selectedOptionIndices = listOf(1),
                        correctOptionIndices = listOf(1),
                        firstTryCorrect = true,
                        isCorrect = true,
                        refKey = "q_pass",
                        sourceWorkspaceId = "WS_A",
                        sourceQuestionId = "Q_Orig_A",
                        sourceRefKey = "q_pass"
                    ),
                    SlideTelemetryRecord(
                        slideIndex = 2,
                        id = "Q_Fail",
                        kind = "relabel",
                        activeTimeSpentMs = 25_000L,
                        idlePausedMs = 2_000L,
                        visitedCount = 1,
                        checkAttempts = 2,
                        firstTryCorrect = false,
                        isCorrect = false,
                        subItemResults = listOf(
                            SubItemResultDto("pin_1", "Frontal", passed = true, selectedValue = "Frontal"),
                            SubItemResultDto("pin_2", "Parietal", passed = false, selectedValue = "Occipital")
                        ),
                        selectedDistractors = listOf("Occipital"),
                        sourceWorkspaceId = "WS_B",
                        sourceQuestionId = "Q_Orig_B"
                    ),
                    SlideTelemetryRecord(
                        slideIndex = 3,
                        id = "FC_Again",
                        kind = "flashcard",
                        activeTimeSpentMs = 6_000L,
                        idlePausedMs = 0L,
                        visitedCount = 1,
                        flipCount = 2,
                        flashcardRating = "again"
                    )
                )
            )
        )

        assertEquals("1.0", report.schemaVersion)
        assertEquals("review", report.sessionMode)
        assertEquals("android-lan", report.sourceOrigin)
        assertEquals(4, report.summary.totalSlides)
        assertEquals(2, report.summary.gradedTotal)
        assertEquals(1, report.summary.gradedCorrectFirstTry)
        assertEquals(1, report.summary.gradedCorrectFinal)
        assertEquals(50.0, report.summary.gradedAccuracyPercent, 0.01)
        assertEquals(1, report.summary.flashcardTotal)
        assertEquals(1, report.summary.flashcardRatings.again)
        assertEquals(1, report.summary.articleSlidesViewed)
        assertEquals(listOf("Q_Fail", "FC_Again"), report.weakItemIds)

        // Verify exact camelCase JSON wire serialization matching Desktop SessionAnalysisReport.cs
        val jsonStr = TelemetryReportBuilder.toJson(report)
        val parsed = Json.parseToJsonElement(jsonStr).jsonObject
        assertEquals("1.0", parsed["schemaVersion"]!!.jsonPrimitive.content)
        assertEquals("android-lan", parsed["sourceOrigin"]!!.jsonPrimitive.content)
        assertEquals("WS_A", parsed["slides"]!!.jsonArray[1].jsonObject["sourceWorkspaceId"]!!.jsonPrimitive.content)
        assertEquals(2, parsed["weakItemIds"]!!.jsonArray.size)
    }
}
