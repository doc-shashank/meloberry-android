package com.meloberry.android.ui.specs.tier2

import com.meloberry.android.data.model.ClassifyBucketPayload
import com.meloberry.android.data.model.ClassifyItemPayload
import com.meloberry.android.data.model.ClassifyPayload
import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.DiffPayload
import com.meloberry.android.data.model.DiffSpecialCellPayload
import com.meloberry.android.data.model.MatchDistractorPayload
import com.meloberry.android.data.model.MatchPairPayload
import com.meloberry.android.data.model.MatchPayload
import com.meloberry.android.data.model.MechanismPayload
import com.meloberry.android.data.model.MechanismStepPayload
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.RelabelBoxPayload
import com.meloberry.android.data.model.RelabelPayload
import com.meloberry.android.domain.logic.CaseStudyTelemetryAggregator
import com.meloberry.android.domain.logic.ClassifyEvaluator
import com.meloberry.android.domain.logic.DiagramCoordinateMapper
import com.meloberry.android.domain.logic.DiffEvaluator
import com.meloberry.android.domain.logic.MatchEvaluator
import com.meloberry.android.domain.logic.MechanismEvaluator
import com.meloberry.android.domain.logic.RelabelEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Tier2SpecEvaluatorsTest {

    @Test
    fun diagramCoordinateMapper_mapsNormalizedRectsWithFitLetterboxingAndHitTests() {
        // 1000x500 image fitted into 400x400 viewport -> displayed image is 400x200 centered at y=[100..300]
        val bounds = DiagramCoordinateMapper.computeFitImageBounds(
            imageWidth = 1000f,
            imageHeight = 500f,
            viewportWidth = 400f,
            viewportHeight = 400f
        )
        assertEquals(0f, bounds.left, 0.01f)
        assertEquals(100f, bounds.top, 0.01f)
        assertEquals(400f, bounds.width, 0.01f)
        assertEquals(200f, bounds.height, 0.01f)

        val hotspots = listOf(
            DiagramHotspotPayload(1, "PCT", "Proximal tubule", listOf(0.1, 0.2, 0.2, 0.3)),
            DiagramHotspotPayload(2, "DCT", "Distal tubule", listOf(0.6, 0.5, 0.2, 0.2))
        )
        // Center of hotspot 1: x = 0 + 0.2*400 = 80, y = 100 + 0.35*200 = 170
        val hit = DiagramCoordinateMapper.findTappedHotspot(80f, 170f, bounds, hotspots)
        assertEquals(1, hit?.index)

        // Tap outside any hotspot
        assertNull(DiagramCoordinateMapper.findTappedHotspot(10f, 10f, bounds, hotspots))
    }

    @Test
    fun relabelEvaluator_gradesAliasesFuzzyAndTracksDistractors() {
        val payload = RelabelPayload(
            imagePath = "assets/brain.png",
            boxes = listOf(
                RelabelBoxPayload(1, "Frontal lobe", listOf("Frontal"), listOf(0.1, 0.1, 0.2, 0.2)),
                RelabelBoxPayload(2, "Cerebellum", emptyList(), listOf(0.5, 0.6, 0.2, 0.2))
            ),
            distractors = listOf("Pons", "Medulla"),
            fuzzy = true,
            caseSensitive = false
        )

        val pass = RelabelEvaluator.evaluate(payload, mapOf(1 to "frontal", 2 to "Cerebelum"))
        assertTrue(pass.isCorrect)
        assertEquals(2, pass.subItemResults.size)
        assertTrue(pass.subItemResults.all { it.passed })

        val fail = RelabelEvaluator.evaluate(payload, mapOf(1 to "Frontal", 2 to "Pons"))
        assertFalse(fail.isCorrect)
        assertEquals(listOf("Pons"), fail.selectedDistractors)
        assertFalse(fail.subItemResults[1].passed)
    }

    @Test
    fun classifyEvaluator_gradesAllBucketAssignmentsAndFlagsUnassigned() {
        val payload = ClassifyPayload(
            title = "Organelles",
            buckets = listOf(ClassifyBucketPayload(1, "Single"), ClassifyBucketPayload(2, "Double")),
            items = listOf(
                ClassifyItemPayload(10, 1, "Lysosome"),
                ClassifyItemPayload(11, 2, "Mitochondria")
            )
        )

        val pass = ClassifyEvaluator.evaluate(payload, mapOf(10 to 1, 11 to 2))
        assertTrue(pass.isCorrect)
        assertEquals(2, pass.subItemResults.size)

        val partial = ClassifyEvaluator.evaluate(payload, mapOf(10 to 1))
        assertFalse(partial.isCorrect)
        assertFalse(partial.subItemResults[1].passed)
    }

    @Test
    fun matchEvaluator_gradesPairsAndCapturesSelectedDistractors() {
        val payload = MatchPayload(
            title = "Enzymes",
            pairs = listOf(
                MatchPairPayload(1, "Hexokinase", "Glycolysis"),
                MatchPairPayload(2, "Rubisco", "Calvin cycle")
            ),
            distractors = listOf(MatchDistractorPayload(text = "Urea cycle"))
        )

        val pass = MatchEvaluator.evaluate(payload, mapOf(1 to "Glycolysis", 2 to "Calvin cycle"))
        assertTrue(pass.isCorrect)

        val fail = MatchEvaluator.evaluate(payload, mapOf(1 to "Urea cycle", 2 to "Calvin cycle"))
        assertFalse(fail.isCorrect)
        assertEquals(listOf("Urea cycle"), fail.selectedDistractors)
        assertFalse(fail.subItemResults[0].passed)
    }

    @Test
    fun mechanismEvaluator_allowsParallelOrderGroupsAndRejectsDistractors() {
        val payload = MechanismPayload(
            title = "RAAS",
            steps = listOf(
                MechanismStepPayload(1, orderGroup = 1, text = "Renin release", isDistractor = false),
                MechanismStepPayload(2, orderGroup = 2, text = "Angiotensin II vasoconstriction", isDistractor = false),
                MechanismStepPayload(3, orderGroup = 2, text = "Aldosterone secretion", isDistractor = false),
                MechanismStepPayload(4, orderGroup = 3, text = "BP rises", isDistractor = false),
                MechanismStepPayload(5, orderGroup = 0, text = "Insulin surge", isDistractor = true)
            )
        )

        // Swapping parallel steps 2 and 3 within orderGroup 2 must still pass
        assertTrue(MechanismEvaluator.evaluate(payload, listOf(1, 3, 2, 4)).isCorrect)
        assertTrue(MechanismEvaluator.evaluate(payload, listOf(1, 2, 3, 4)).isCorrect)

        // Out of order fails
        assertFalse(MechanismEvaluator.evaluate(payload, listOf(1, 4, 2, 3)).isCorrect)

        // Including distractor fails and records distractor text
        val withDistractor = MechanismEvaluator.evaluate(payload, listOf(1, 2, 3, 5, 4))
        assertFalse(withDistractor.isCorrect)
        assertEquals(listOf("Insulin surge"), withDistractor.selectedDistractors)
    }

    @Test
    fun diffEvaluator_handlesFillBlankAndSpotErrorModes() {
        val fillPayload = DiffPayload(
            mode = "fill",
            headers = listOf("Feature", "T1DM", "T2DM"),
            rows = listOf(listOf("Onset", "Young", "Adult")),
            specialCells = listOf(
                DiffSpecialCellPayload(0, 1, "{{Young}}", isBlank = true, blankAnswers = listOf("Young", "Childhood")),
                DiffSpecialCellPayload(0, 2, "{{Adult}}", isBlank = true, blankAnswers = listOf("Adult"))
            ),
            fuzzy = true,
            caseSensitive = false
        )

        val fillPass = DiffEvaluator.evaluateFill(fillPayload, mapOf((0 to 1) to "childhood", (0 to 2) to "Adult"))
        assertTrue(fillPass.isCorrect)
        assertEquals(2, fillPass.subItemResults.size)

        val errorPayload = DiffPayload(
            mode = "error",
            allowNoError = true,
            headers = listOf("Feature", "T1DM"),
            rows = listOf(listOf("C-peptide", "High")),
            specialCells = listOf(
                DiffSpecialCellPayload(0, 1, "High", isError = true, wrongText = "High", corrections = listOf("Low", "Absent"))
            )
        )

        val errPass = DiffEvaluator.evaluateError(errorPayload, flaggedCells = setOf(0 to 1), selectedNoError = false)
        assertTrue(errPass.isCorrect)
        val errFail = DiffEvaluator.evaluateError(errorPayload, flaggedCells = emptySet(), selectedNoError = true)
        assertFalse(errFail.isCorrect)
    }

    @Test
    fun caseStudyTelemetryAggregator_combinesNestedSubQuestionsIntoSingleCaseSlideRecord() {
        val caseSlide = PlayableSlide.CaseStudySlide(
            slideIndex = 3,
            componentId = "Case_1",
            title = "Chest Pain Case",
            refKey = "case_cp",
            vignetteBlocks = emptyList(),
            questions = listOf(
                QuestionPackageDto(id = "CQ_1", index = 0, questionType = "Mcq", promptText = "Q1"),
                QuestionPackageDto(id = "CQ_2", index = 1, questionType = "Numeric", promptText = "Q2")
            )
        )

        val sub1 = SlideTelemetryRecord(
            slideIndex = 3,
            id = "CQ_1",
            kind = "mcq",
            activeTimeSpentMs = 5_000L,
            visitedCount = 1,
            checkAttempts = 1,
            firstTryCorrect = true,
            isCorrect = true
        )
        val sub2 = SlideTelemetryRecord(
            slideIndex = 3,
            id = "CQ_2",
            kind = "numeric",
            activeTimeSpentMs = 7_000L,
            visitedCount = 1,
            checkAttempts = 2,
            firstTryCorrect = false,
            isCorrect = false,
            selectedDistractors = listOf("999")
        )

        val aggregated = CaseStudyTelemetryAggregator.aggregate(
            slide = caseSlide,
            subRecords = mapOf("CQ_1" to sub1, "CQ_2" to sub2),
            activeTimeSpentMs = 12_000L,
            idlePausedMs = 1_000L,
            visitedCount = 1
        )

        assertEquals("Case_1", aggregated.id)
        assertEquals("case", aggregated.kind)
        assertEquals(false, aggregated.isCorrect)
        assertEquals(false, aggregated.firstTryCorrect)
        assertEquals(2, aggregated.subItemResults?.size)
        assertTrue(aggregated.subItemResults!![0].passed)
        assertFalse(aggregated.subItemResults[1].passed)
        assertEquals(listOf("999"), aggregated.selectedDistractors)
    }
}
