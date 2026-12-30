package com.meloberry.android.ui.specs.tier1

import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.data.model.AssertionReasonPayload
import com.meloberry.android.data.model.FillBlankPayload
import com.meloberry.android.data.model.FillBlankSlotPayload
import com.meloberry.android.data.model.NumericPayload
import com.meloberry.android.data.model.OptionPackageDto
import com.meloberry.android.data.model.SpotErrorPayload
import com.meloberry.android.data.model.SpotErrorSegmentPayload
import com.meloberry.android.domain.logic.AssertionReasonEvaluator
import com.meloberry.android.domain.logic.FillBlankEvaluator
import com.meloberry.android.domain.logic.LinkTargetResolver
import com.meloberry.android.domain.logic.McqEvaluator
import com.meloberry.android.domain.logic.NumericEvaluator
import com.meloberry.android.domain.logic.SpotErrorEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Tier1SpecEvaluatorsTest {

    @Test
    fun mcqEvaluator_handlesSingleAndMultiCorrectAndTracksDistractors() {
        val singleOptions = listOf(
            OptionPackageDto(0, "Right atrium", isCorrect = false),
            OptionPackageDto(1, "Left ventricle", isCorrect = true),
            OptionPackageDto(2, "Right ventricle", isCorrect = false)
        )

        val wrong = McqEvaluator.evaluate(singleOptions, selectedIndices = setOf(0), isMultiCorrect = false)
        assertFalse(wrong.isCorrect)
        assertEquals(listOf(1), wrong.correctOptionIndices)
        assertEquals(listOf("Right atrium"), wrong.selectedDistractors)

        val right = McqEvaluator.evaluate(singleOptions, selectedIndices = setOf(1), isMultiCorrect = false)
        assertTrue(right.isCorrect)
        assertTrue(right.selectedDistractors.isEmpty())

        val multiOptions = listOf(
            OptionPackageDto(0, "Beta-1", isCorrect = true),
            OptionPackageDto(1, "Beta-2", isCorrect = true),
            OptionPackageDto(2, "Alpha-1", isCorrect = false)
        )
        assertFalse(McqEvaluator.evaluate(multiOptions, setOf(0), isMultiCorrect = true).isCorrect)
        assertTrue(McqEvaluator.evaluate(multiOptions, setOf(0, 1), isMultiCorrect = true).isCorrect)
        val multiWrong = McqEvaluator.evaluate(multiOptions, setOf(0, 2), isMultiCorrect = true)
        assertFalse(multiWrong.isCorrect)
        assertEquals(listOf("Alpha-1"), multiWrong.selectedDistractors)
    }

    @Test
    fun fillBlankEvaluator_handlesExactCaseSensitiveAndFuzzyModesWithSubItemResults() {
        val payload = FillBlankPayload(
            text = "The {{1}} secretes {{2}}.",
            blanks = listOf(
                FillBlankSlotPayload(1, listOf("pancreas")),
                FillBlankSlotPayload(2, listOf("insulin", "glucagon"))
            ),
            fuzzy = true,
            caseSensitive = false
        )

        // Exact + minor 1-char typo tolerated when fuzzy=true
        val fuzzyPass = FillBlankEvaluator.evaluate(payload, mapOf(1 to "Pancreaz", 2 to "INSULIN"))
        assertTrue(fuzzyPass.isCorrect)
        assertEquals(2, fuzzyPass.subItemResults.size)
        assertTrue(fuzzyPass.subItemResults.all { it.passed })

        // Same typo fails when fuzzy=false
        val strictPayload = payload.copy(fuzzy = false)
        val strictFail = FillBlankEvaluator.evaluate(strictPayload, mapOf(1 to "Pancreaz", 2 to "insulin"))
        assertFalse(strictFail.isCorrect)
        assertFalse(strictFail.subItemResults[0].passed)
        assertTrue(strictFail.subItemResults[1].passed)

        // Case-sensitive rejects wrong case
        val csPayload = payload.copy(fuzzy = false, caseSensitive = true)
        assertFalse(FillBlankEvaluator.evaluate(csPayload, mapOf(1 to "Pancreas", 2 to "insulin")).isCorrect)
        assertTrue(FillBlankEvaluator.evaluate(csPayload, mapOf(1 to "pancreas", 2 to "insulin")).isCorrect)
    }

    @Test
    fun assertionReasonEvaluator_gradesClassic5AndCaseInsensitively() {
        val payload = AssertionReasonPayload(
            assertion = "Loop diuretics cause hypokalemia.",
            reason = "They inhibit NKCC2 in the thick ascending limb.",
            answer = "A",
            scheme = "classic5",
            explanation = "Both true and R explains A."
        )

        assertTrue(AssertionReasonEvaluator.evaluate(payload, "a").isCorrect)
        assertFalse(AssertionReasonEvaluator.evaluate(payload, "b").isCorrect)
        assertEquals(5, AssertionReasonEvaluator.choicesForScheme("classic5").size)
    }

    @Test
    fun numericEvaluator_handlesAbsolutePercentAndInvalidInput() {
        val absPayload = NumericPayload(
            prompt = "Normal serum Na+?",
            answer = 140.0,
            tolerance = 5.0,
            toleranceMode = "absolute",
            unit = "mEq/L"
        )
        assertTrue(NumericEvaluator.evaluate(absPayload, "135").isCorrect)
        assertTrue(NumericEvaluator.evaluate(absPayload, "145.0").isCorrect)
        assertFalse(NumericEvaluator.evaluate(absPayload, "134.9").isCorrect)
        assertFalse(NumericEvaluator.evaluate(absPayload, "not_a_number").isValidNumber)

        val pctPayload = absPayload.copy(answer = 100.0, tolerance = 5.0, toleranceMode = "percent")
        assertTrue(NumericEvaluator.evaluate(pctPayload, "95").isCorrect)
        assertTrue(NumericEvaluator.evaluate(pctPayload, "105").isCorrect)
        assertFalse(NumericEvaluator.evaluate(pctPayload, "94.5").isCorrect)
    }

    @Test
    fun spotErrorEvaluator_handlesSpanSelectionFixRequirementAndNoErrorMode() {
        val withError = SpotErrorPayload(
            text = "Blood enters LV via tricuspid valve.",
            segments = listOf(
                SpotErrorSegmentPayload(0, "LV", isCandidate = true, isError = false, corrections = null),
                SpotErrorSegmentPayload(1, "tricuspid", isCandidate = true, isError = true, corrections = listOf("mitral"))
            ),
            requireFix = true,
            allowNoError = true,
            noError = false
        )

        assertFalse(SpotErrorEvaluator.evaluate(withError, selectedSpanIndex = 0, selectedNoError = false, fixText = "mitral").isCorrect)
        assertFalse(SpotErrorEvaluator.evaluate(withError, selectedSpanIndex = 1, selectedNoError = false, fixText = "aortic").isCorrect)
        assertTrue(SpotErrorEvaluator.evaluate(withError, selectedSpanIndex = 1, selectedNoError = false, fixText = "Mitral").isCorrect)

        val noErrorPayload = SpotErrorPayload(
            text = "Blood enters LV via mitral valve.",
            segments = listOf(
                SpotErrorSegmentPayload(0, "mitral", isCandidate = true, isError = false, corrections = null)
            ),
            requireFix = false,
            allowNoError = true,
            noError = true
        )
        assertTrue(SpotErrorEvaluator.evaluate(noErrorPayload, selectedSpanIndex = null, selectedNoError = true, fixText = null).isCorrect)
        assertFalse(SpotErrorEvaluator.evaluate(noErrorPayload, selectedSpanIndex = 0, selectedNoError = false, fixText = null).isCorrect)
    }

    @Test
    fun linkTargetResolver_findsInternalSlideByComponentIdOrRefKey() {
        val slides = listOf(
            PlayableSlide.ArticleSlide(
                slideIndex = 0,
                componentId = "Comp_Intro",
                title = "Intro",
                refKey = "art_intro",
                blocks = emptyList(),
                stageIndices = listOf(0),
                links = emptyList()
            ),
            PlayableSlide.ArticleSlide(
                slideIndex = 1,
                componentId = "Comp_Deep",
                title = "Deep Dive",
                refKey = "art_deep",
                blocks = emptyList(),
                stageIndices = listOf(0),
                links = emptyList()
            )
        )

        assertEquals(1, LinkTargetResolver.resolveSlideIndex(ArticleLinkCardDto(id = "Comp_Deep", title = "Deep"), slides))
        assertEquals(1, LinkTargetResolver.resolveSlideIndex(ArticleLinkCardDto(id = "art_deep", title = "Deep"), slides))
        assertNull(LinkTargetResolver.resolveSlideIndex(ArticleLinkCardDto(id = "External_Session#Comp_9", title = "Ext"), slides))
    }
}
