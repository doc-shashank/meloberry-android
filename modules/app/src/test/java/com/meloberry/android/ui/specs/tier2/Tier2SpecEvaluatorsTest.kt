package com.meloberry.android.ui.specs.tier2

import com.meloberry.android.data.model.ClassifyBucketPayload
import com.meloberry.android.data.model.ClassifyItemPayload
import com.meloberry.android.data.model.ClassifyPayload
import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.DiffPayload
import com.meloberry.android.data.model.DiffSpecialCellPayload
import com.meloberry.android.data.model.FillBlankSlotPayload
import com.meloberry.android.data.model.MatchDistractorPayload
import com.meloberry.android.data.model.MatchPairPayload
import com.meloberry.android.data.model.MatchPayload
import com.meloberry.android.data.model.MechanismPayload
import com.meloberry.android.data.model.MechanismStepPayload
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.RelabelBoxPayload
import com.meloberry.android.data.model.RelabelPayload
import com.meloberry.android.domain.logic.CaseStudyTelemetryBuilder
import com.meloberry.android.domain.logic.ClassifyEvaluator
import com.meloberry.android.domain.logic.DiagramCoordinateMapper
import com.meloberry.android.domain.logic.DiffEvaluator
import com.meloberry.android.domain.logic.DiffSlotKey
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
    fun diagramCoordinateMapper_mapsNormalizedRectsHitTestsAndConsistentOneBasedPinNumbers() {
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

        // Desktop DiagramExplore emits 0-based hotspot.index; both canvas and inspector must show 1-based badge numbers
        val hotspots = listOf(
            DiagramHotspotPayload(0, "PCT", "Proximal tubule", listOf(0.1, 0.2, 0.2, 0.3)),
            DiagramHotspotPayload(1, "DCT", "Distal tubule", listOf(0.6, 0.5, 0.2, 0.2))
        )
        val hit = DiagramCoordinateMapper.findTappedHotspot(80f, 170f, bounds, hotspots)
        assertEquals(0, hit?.index)
        assertEquals(1, DiagramCoordinateMapper.displayPinNumber(hotspots, hotspots[0]))
        assertEquals(2, DiagramCoordinateMapper.displayPinNumber(hotspots, hotspots[1]))
        assertNull(DiagramCoordinateMapper.findTappedHotspot(10f, 10f, bounds, hotspots))
    }

    @Test
    fun relabelEvaluator_disablesFuzzyInBankUsesRecallMatcherInRecallAndGradesReveal() {
        val baseBoxes = listOf(
            RelabelBoxPayload(1, "Frontal lobe", listOf("Frontal"), listOf(0.1, 0.1, 0.2, 0.2)),
            RelabelBoxPayload(2, "Cerebellum", emptyList(), listOf(0.5, 0.6, 0.2, 0.2))
        )

        // In "bank" mode, fuzzy matching MUST be disabled even when payload.fuzzy=true
        val bankPayload = RelabelPayload(
            imagePath = "assets/brain.png",
            mode = "bank",
            style = "solid",
            boxes = baseBoxes,
            distractors = listOf("Pons", "Medulla"),
            fuzzy = true,
            caseSensitive = false
        )
        val bankTypoFail = RelabelEvaluator.evaluate(bankPayload, mapOf(1 to "Frontal", 2 to "Cerebelum"))
        assertFalse(bankTypoFail.isCorrect)
        assertFalse(bankTypoFail.subItemResults[1].passed)

        val bankExactPass = RelabelEvaluator.evaluate(bankPayload, mapOf(1 to "Frontal lobe", 2 to "Cerebellum"))
        assertTrue(bankExactPass.isCorrect)

        val bankDistractorFail = RelabelEvaluator.evaluate(bankPayload, mapOf(1 to "Frontal", 2 to "Pons"))
        assertFalse(bankDistractorFail.isCorrect)
        assertEquals(listOf("Pons"), bankDistractorFail.selectedDistractors)

        // In "recall" mode, fuzzy RecallMatcher applies (length >= 6 typo + Greek/compact normalization)
        val recallPayload = bankPayload.copy(mode = "recall")
        val recallFuzzyPass = RelabelEvaluator.evaluate(recallPayload, mapOf(1 to "frontal", 2 to "Cerebelum"))
        assertTrue(recallFuzzyPass.isCorrect)

        // In "reveal" mode, self-rating grades again / needsReview -> false, others -> true
        assertFalse(RelabelEvaluator.evaluateReveal("again"))
        assertFalse(RelabelEvaluator.evaluateReveal("needsReview"))
        assertTrue(RelabelEvaluator.evaluateReveal("hard"))
        assertTrue(RelabelEvaluator.evaluateReveal("good"))
        assertTrue(RelabelEvaluator.evaluateReveal("easy"))
        assertTrue(RelabelEvaluator.evaluateReveal("known"))
    }

    @Test
    fun classifyEvaluator_gradesAllBucketAssignmentsDistractorsAndFlagsUnassigned() {
        val payload = ClassifyPayload(
            title = "Organelles",
            buckets = listOf(ClassifyBucketPayload(1, "Single"), ClassifyBucketPayload(2, "Double")),
            items = listOf(
                ClassifyItemPayload(10, 1, "Lysosome"),
                ClassifyItemPayload(11, 2, "Mitochondria"),
                ClassifyItemPayload(12, null, "Ribosome", isDistractor = true)
            )
        )

        val pass = ClassifyEvaluator.evaluate(payload, mapOf(10 to 1, 11 to 2))
        assertTrue(pass.isCorrect)
        assertEquals(3, pass.subItemResults.size)

        // Placing distractor into a bucket fails
        val distFail = ClassifyEvaluator.evaluate(payload, mapOf(10 to 1, 11 to 2, 12 to 1))
        assertFalse(distFail.isCorrect)
        assertFalse(distFail.subItemResults[2].passed)

        val partial = ClassifyEvaluator.evaluate(payload, mapOf(10 to 1))
        assertFalse(partial.isCorrect)
        assertFalse(partial.subItemResults[1].passed)
    }

    @Test
    fun matchEvaluator_gradesByOptionIdSupportingImageOnlyPairsAndImageOnlyDistractors() {
        val payload = MatchPayload(
            title = "Enzymes & Slides",
            pairs = listOf(
                MatchPairPayload(1, "Hexokinase", "Glycolysis"),
                MatchPairPayload(2, left = null, right = null, leftImagePath = "assets/hist1.png", rightImagePath = "assets/stain1.png")
            ),
            distractors = listOf(
                MatchDistractorPayload(text = "Urea cycle"),
                MatchDistractorPayload(text = null, imagePath = "assets/wrong_stain.png")
            )
        )

        val pool = MatchEvaluator.buildRightPool(payload)
        assertEquals(4, pool.size)
        val optPair1 = pool.first { it.correctPairId == 1 }.optionId
        val optPair2 = pool.first { it.correctPairId == 2 }.optionId
        val optImgDistractor = pool.first { it.imagePath == "assets/wrong_stain.png" && it.correctPairId == null }.optionId

        val pass = MatchEvaluator.evaluate(payload, mapOf(1 to optPair1, 2 to optPair2))
        assertTrue(pass.isCorrect)
        assertTrue(pass.selectedDistractors.isEmpty())

        val fail = MatchEvaluator.evaluate(payload, mapOf(1 to optPair1, 2 to optImgDistractor))
        assertFalse(fail.isCorrect)
        assertEquals(listOf("assets/wrong_stain.png"), fail.selectedDistractors)
        assertFalse(fail.subItemResults[1].passed)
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

        assertTrue(MechanismEvaluator.evaluate(payload, listOf(1, 3, 2, 4)).isCorrect)
        assertTrue(MechanismEvaluator.evaluate(payload, listOf(1, 2, 3, 4)).isCorrect)
        assertFalse(MechanismEvaluator.evaluate(payload, listOf(1, 4, 2, 3)).isCorrect)

        val withDistractor = MechanismEvaluator.evaluate(payload, listOf(1, 2, 3, 5, 4))
        assertFalse(withDistractor.isCorrect)
        assertEquals(listOf("Insulin surge"), withDistractor.selectedDistractors)
    }

    @Test
    fun diffEvaluator_handlesMultiBlankSlotsSpotWrongWithRequireFixAndRearrange() {
        // 1. Multi-blank cell using blankSlots
        val fillPayload = DiffPayload(
            mode = "fill",
            headers = listOf("Feature", "T1DM", "T2DM"),
            rows = listOf(listOf("Onset", "{{Young | Childhood}} and {{Acute}}", "{{Adult}}")),
            specialCells = listOf(
                DiffSpecialCellPayload(
                    rowIndex = 0,
                    colIndex = 1,
                    rawText = "{{Young | Childhood}} and {{Acute}}",
                    isBlank = true,
                    blankAnswers = listOf("Young", "Childhood"),
                    blankSlots = listOf(
                        FillBlankSlotPayload(1, listOf("Young", "Childhood")),
                        FillBlankSlotPayload(2, listOf("Acute"))
                    )
                ),
                DiffSpecialCellPayload(
                    rowIndex = 0,
                    colIndex = 2,
                    rawText = "{{Adult}}",
                    isBlank = true,
                    blankAnswers = listOf("Adult")
                )
            ),
            fuzzy = true,
            caseSensitive = false
        )

        val fillPass = DiffEvaluator.evaluateFill(
            fillPayload,
            mapOf(
                DiffSlotKey(0, 1, 1) to "childhood",
                DiffSlotKey(0, 1, 2) to "acute",
                DiffSlotKey(0, 2, 1) to "Adult"
            )
        )
        assertTrue(fillPass.isCorrect)
        assertEquals(3, fillPass.subItemResults.size)

        // Missing second blank inside multi-blank cell must fail
        val fillPartial = DiffEvaluator.evaluateFill(
            fillPayload,
            mapOf(
                DiffSlotKey(0, 1, 1) to "Young",
                DiffSlotKey(0, 2, 1) to "Adult"
            )
        )
        assertFalse(fillPartial.isCorrect)
        assertFalse(fillPartial.subItemResults[1].passed)

        // 2. Canonical spot-wrong with requireFix + fixesByCell + col-0 guard
        val spotWrongPayload = DiffPayload(
            mode = "spot-wrong",
            allowNoError = true,
            requireFix = true,
            headers = listOf("Feature", "T1DM"),
            rows = listOf(listOf("C-peptide", "~~High~~ -> Low | Absent")),
            specialCells = listOf(
                DiffSpecialCellPayload(
                    rowIndex = 0,
                    colIndex = 1,
                    rawText = "~~High~~ -> Low | Absent",
                    isError = true,
                    wrongText = "High",
                    corrections = listOf("Low", "Absent")
                )
            )
        )
        assertFalse(DiffEvaluator.isInteractiveColumn(0))
        assertTrue(DiffEvaluator.isInteractiveColumn(1))

        val errPass = DiffEvaluator.evaluateError(
            spotWrongPayload,
            flaggedCells = setOf(0 to 1),
            selectedNoError = false,
            fixesByCell = mapOf(0 to 1 to "absent")
        )
        assertTrue(errPass.isCorrect)

        // Wrong fix fails when requireFix=true
        val errBadFix = DiffEvaluator.evaluateError(
            spotWrongPayload,
            flaggedCells = setOf(0 to 1),
            selectedNoError = false,
            fixesByCell = mapOf(0 to 1 to "normal")
        )
        assertFalse(errBadFix.isCorrect)

        // Flagging col 0 is rejected
        val errCol0 = DiffEvaluator.evaluateError(
            spotWrongPayload,
            flaggedCells = setOf(0 to 0, 0 to 1),
            selectedNoError = false,
            fixesByCell = mapOf(0 to 1 to "Low")
        )
        assertFalse(errCol0.isCorrect)

        // 3. Rearrange mode
        val rearrPayload = DiffPayload(
            mode = "rearrange",
            headers = listOf("Feature", "Sympathetic", "Parasympathetic"),
            rows = listOf(
                listOf("Pupil", "Dilates", "Constricts"),
                listOf("Heart rate", "Increases", "Decreases")
            )
        )
        val rearrPass = DiffEvaluator.evaluateRearrange(
            rearrPayload,
            arrangedRows = listOf(
                listOf("Pupil", "Dilates", "Constricts"),
                listOf("Heart rate", "Increases", "Decreases")
            )
        )
        assertTrue(rearrPass.isCorrect)
        assertEquals(4, rearrPass.subItemResults.size)

        val rearrFail = DiffEvaluator.evaluateRearrange(
            rearrPayload,
            arrangedRows = listOf(
                listOf("Pupil", "Constricts", "Dilates"),
                listOf("Heart rate", "Increases", "Decreases")
            )
        )
        assertFalse(rearrFail.isCorrect)
        assertFalse(rearrFail.subItemResults[0].passed)
        assertFalse(rearrFail.subItemResults[1].passed)
        assertTrue(rearrFail.subItemResults[2].passed)
    }

    @Test
    fun caseStudyTelemetryBuilder_emitsPerChildQuestionLeafEntriesMatchingDesktopSchema() {
        val caseSlide = PlayableSlide.CaseStudySlide(
            slideIndex = 3,
            componentId = "Case_1",
            title = "Chest Pain Case",
            refKey = "case_cp",
            vignetteBlocks = emptyList(),
            questions = listOf(
                QuestionPackageDto(id = "CQ_1", index = 0, questionType = "Mcq", promptText = "Q1", refKey = "cq_1"),
                QuestionPackageDto(id = "CQ_2", index = 1, questionType = "FillBlank", promptText = "Q2")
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
            isCorrect = true,
            refKey = "cq_1",
            componentId = "Case_1",
            topicTitle = "Chest Pain Case"
        )

        val leafEntries = CaseStudyTelemetryBuilder.buildLeafRecords(
            slide = caseSlide,
            subRecords = mapOf("CQ_1" to sub1),
            slideActiveTimeMs = 12_000L,
            slideIdlePausedMs = 1_000L,
            slideVisitedCount = 1,
            startingSlideIndex = 10
        )

        assertEquals(2, leafEntries.size)
        assertEquals("CQ_1", leafEntries[0].id)
        assertEquals("mcq", leafEntries[0].kind)
        assertEquals(10, leafEntries[0].slideIndex)
        assertEquals(true, leafEntries[0].isCorrect)
        assertEquals("Case_1", leafEntries[0].componentId)

        assertEquals("CQ_2", leafEntries[1].id)
        assertEquals("fill-blank", leafEntries[1].kind)
        assertEquals(11, leafEntries[1].slideIndex)
        assertNull(leafEntries[1].isCorrect)
        assertEquals("Case_1", leafEntries[1].componentId)
        assertEquals(12_000L, leafEntries.sumOf { it.activeTimeSpentMs })
    }
}
