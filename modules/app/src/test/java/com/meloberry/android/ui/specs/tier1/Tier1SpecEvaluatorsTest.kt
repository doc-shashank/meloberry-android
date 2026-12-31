package com.meloberry.android.ui.specs.tier1

import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.data.model.AssertionReasonCustomOptionPayload
import com.meloberry.android.data.model.AssertionReasonPayload
import com.meloberry.android.data.model.FillBlankPayload
import com.meloberry.android.data.model.FillBlankSlotPayload
import com.meloberry.android.data.model.NumericPayload
import com.meloberry.android.data.model.OptionPackageDto
import com.meloberry.android.data.model.SpotErrorPayload
import com.meloberry.android.data.model.SpotErrorSegmentPayload
import com.meloberry.android.domain.logic.AssertionReasonEvaluator
import com.meloberry.android.domain.logic.FillBlankEvaluator
import com.meloberry.android.domain.logic.FillBlankPromptFormatter
import com.meloberry.android.domain.logic.FlashcardLayoutPosition
import com.meloberry.android.domain.logic.FlashcardPositionResolver
import com.meloberry.android.domain.logic.LinkTargetResolver
import com.meloberry.android.domain.logic.McqEvaluator
import com.meloberry.android.domain.logic.NumericEvaluator
import com.meloberry.android.domain.logic.RecallMatchVerdict
import com.meloberry.android.domain.logic.RecallMatcher
import com.meloberry.android.domain.logic.SpotErrorEvaluator
import com.meloberry.android.domain.logic.TableColumnHelper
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
    fun recallMatcher_matchesDesktopRecallUtilsNormalizationAndFuzzyRules() {
        // Greek letter normalization
        assertEquals(
            RecallMatchVerdict.EXACT,
            RecallMatcher.evaluate("α-blocker", listOf("alpha-blocker"), fuzzy = false, caseSensitive = false)
        )
        assertEquals(
            RecallMatchVerdict.EXACT,
            RecallMatcher.evaluate("β1 receptor", listOf("beta1 receptor"), fuzzy = false, caseSensitive = false)
        )

        // Unicode dash normalization (en-dash, minus sign -> hyphen)
        assertEquals(
            RecallMatchVerdict.EXACT,
            RecallMatcher.evaluate("beta–blocker", listOf("beta-blocker"), fuzzy = false, caseSensitive = false)
        )
        assertEquals(
            RecallMatchVerdict.EXACT,
            RecallMatcher.evaluate("Na+−K+ ATPase", listOf("Na+-K+ ATPase"), fuzzy = false, caseSensitive = false)
        )

        // Punctuation stripping [,.;:()]
        assertEquals(
            RecallMatchVerdict.EXACT,
            RecallMatcher.evaluate("left (ventricle),", listOf("left ventricle"), fuzzy = false, caseSensitive = false)
        )

        // Compact matching (ignoring hyphens and spaces)
        assertEquals(
            RecallMatchVerdict.EXACT,
            RecallMatcher.evaluate("betablocker", listOf("beta-blocker"), fuzzy = false, caseSensitive = false)
        )

        // Fuzzy Levenshtein <= 1 allowed ONLY for length >= 6
        assertEquals(
            RecallMatchVerdict.FUZZY,
            RecallMatcher.evaluate("Pancreaz", listOf("pancreas"), fuzzy = true, caseSensitive = false)
        )
        assertEquals(
            RecallMatchVerdict.WRONG,
            RecallMatcher.evaluate("aortz", listOf("aorta"), fuzzy = true, caseSensitive = false)
        )
        assertEquals(
            RecallMatchVerdict.WRONG,
            RecallMatcher.evaluate("Pancreaz", listOf("pancreas"), fuzzy = false, caseSensitive = false)
        )
    }

    @Test
    fun fillBlankPromptFormatter_masksBlanksWhileSkippingInlineCodeAndMath() {
        val formatted = FillBlankPromptFormatter.formatPrompt(
            "The {{heart | LV}} pumps blood; keep `{{code}}` and \${{math}}\$ and \$\$\\frac{1}{{{x}}}\$\$ intact, then {{aorta}}."
        )
        assertEquals(
            "The _____ (1) _____ pumps blood; keep `{{code}}` and \${{math}}\$ and \$\$\\frac{1}{{{x}}}\$\$ intact, then _____ (2) _____.",
            formatted
        )
    }

    @Test
    fun fillBlankEvaluator_handlesExactCaseSensitiveAndFuzzyModesWithSubItemResults() {
        val payload = FillBlankPayload(
            text = "The {{pancreas}} secretes {{insulin | glucagon}} and responds to {{α-adrenergic}} tone.",
            blanks = listOf(
                FillBlankSlotPayload(1, listOf("pancreas")),
                FillBlankSlotPayload(2, listOf("insulin", "glucagon")),
                FillBlankSlotPayload(3, listOf("α-adrenergic"))
            ),
            fuzzy = true,
            caseSensitive = false
        )

        // Exact + minor 1-char typo (length >= 6) + Greek/compact match
        val fuzzyPass = FillBlankEvaluator.evaluate(
            payload,
            mapOf(1 to "Pancreaz", 2 to "INSULIN", 3 to "alphaadrenergic")
        )
        assertTrue(fuzzyPass.isCorrect)
        assertEquals(3, fuzzyPass.subItemResults.size)
        assertTrue(fuzzyPass.subItemResults.all { it.passed })

        // Same typo fails when fuzzy=false
        val strictPayload = payload.copy(fuzzy = false)
        val strictFail = FillBlankEvaluator.evaluate(
            strictPayload,
            mapOf(1 to "Pancreaz", 2 to "insulin", 3 to "alpha-adrenergic")
        )
        assertFalse(strictFail.isCorrect)
        assertFalse(strictFail.subItemResults[0].passed)
        assertTrue(strictFail.subItemResults[1].passed)
        assertTrue(strictFail.subItemResults[2].passed)

        // Case-sensitive rejects wrong case
        val csPayload = payload.copy(fuzzy = false, caseSensitive = true)
        assertFalse(
            FillBlankEvaluator.evaluate(csPayload, mapOf(1 to "Pancreas", 2 to "insulin", 3 to "α-adrenergic")).isCorrect
        )
        assertTrue(
            FillBlankEvaluator.evaluate(csPayload, mapOf(1 to "pancreas", 2 to "insulin", 3 to "α-adrenergic")).isCorrect
        )
    }

    @Test
    fun assertionReasonEvaluator_gradesCanonical4Opt5OptAndCustomOptions() {
        val opt4 = AssertionReasonEvaluator.choicesForScheme("4opt")
        assertEquals(4, opt4.size)
        assertEquals(
            listOf("both-explain", "both-no-explain", "a-true-r-false", "a-false-r-true"),
            opt4.map { it.code }
        )

        val opt5 = AssertionReasonEvaluator.choicesForScheme("5opt")
        assertEquals(5, opt5.size)
        assertEquals("both-false", opt5.last().code)

        val payload = AssertionReasonPayload(
            assertion = "Loop diuretics cause hypokalemia.",
            reason = "They inhibit NKCC2 in the thick ascending limb.",
            answer = "both-explain",
            scheme = "4opt",
            explanation = "Both true and R explains A."
        )
        assertTrue(AssertionReasonEvaluator.evaluate(payload, "both-explain").isCorrect)
        assertFalse(AssertionReasonEvaluator.evaluate(payload, "both-no-explain").isCorrect)

        val customPayload = payload.copy(
            answer = "c1",
            customOptions = listOf(
                AssertionReasonCustomOptionPayload("c1", "Custom **First**"),
                AssertionReasonCustomOptionPayload("c2", "Custom **Second**")
            )
        )
        assertEquals(listOf("c1", "c2"), AssertionReasonEvaluator.choicesForPayload(customPayload).map { it.code })
        assertTrue(AssertionReasonEvaluator.evaluate(customPayload, "c1").isCorrect)
    }

    @Test
    fun numericEvaluator_handlesAbsolutePercentUnitAliasesAndInvalidInput() {
        val absPayload = NumericPayload(
            prompt = "Normal serum Na+?",
            answer = 140.0,
            tolerance = 5.0,
            toleranceMode = "absolute",
            unit = "mEq/L",
            unitAliases = listOf("mmol/L")
        )
        assertTrue(NumericEvaluator.evaluate(absPayload, "135").isCorrect)
        assertTrue(NumericEvaluator.evaluate(absPayload, "142 mmol/L").isCorrect)
        assertTrue(NumericEvaluator.evaluate(absPayload, "145.0").isCorrect)
        assertFalse(NumericEvaluator.evaluate(absPayload, "134.9").isCorrect)
        assertFalse(NumericEvaluator.evaluate(absPayload, "not_a_number").isValidNumber)

        val pctPayload = absPayload.copy(answer = 100.0, tolerance = 5.0, toleranceMode = "percent")
        assertTrue(NumericEvaluator.evaluate(pctPayload, "95").isCorrect)
        assertTrue(NumericEvaluator.evaluate(pctPayload, "105").isCorrect)
        assertFalse(NumericEvaluator.evaluate(pctPayload, "94.5").isCorrect)
    }

    @Test
    fun spotErrorEvaluator_supportsMultiSpanSelectionPerSpanFuzzyFixesAndNoError() {
        val multiError = SpotErrorPayload(
            text = "Blood enters [LV] via [~~tricuspid~~ -> mitral] and exits via [~~pulmonary~~ -> aortic] valve.",
            segments = listOf(
                SpotErrorSegmentPayload(null, "Blood enters ", isCandidate = false, isError = false, corrections = null),
                SpotErrorSegmentPayload(0, "LV", isCandidate = true, isError = false, corrections = null),
                SpotErrorSegmentPayload(null, " via ", isCandidate = false, isError = false, corrections = null),
                SpotErrorSegmentPayload(1, "tricuspid", isCandidate = true, isError = true, corrections = listOf("mitral valve")),
                SpotErrorSegmentPayload(null, " and exits via ", isCandidate = false, isError = false, corrections = null),
                SpotErrorSegmentPayload(2, "pulmonary", isCandidate = true, isError = true, corrections = listOf("aortic valve")),
                SpotErrorSegmentPayload(null, " valve.", isCandidate = false, isError = false, corrections = null)
            ),
            requireFix = true,
            allowNoError = true,
            noError = false
        )

        // Selecting only one of two errors fails
        assertFalse(
            SpotErrorEvaluator.evaluate(
                multiError,
                selectedSpans = setOf(1),
                selectedNoError = false,
                fixesBySpan = mapOf(1 to "mitral valve")
            ).isCorrect
        )

        // Selecting both errors with fuzzy matching fixes (1 typo in >=6 char phrase) passes
        val pass = SpotErrorEvaluator.evaluate(
            multiError,
            selectedSpans = setOf(1, 2),
            selectedNoError = false,
            fixesBySpan = mapOf(1 to "mitral valvz", 2 to "Aortic Valve")
        )
        assertTrue(pass.isCorrect)
        assertEquals(setOf(1, 2), pass.errorSpanIndices)

        // Selecting an extra non-error span fails
        assertFalse(
            SpotErrorEvaluator.evaluate(
                multiError,
                selectedSpans = setOf(0, 1, 2),
                selectedNoError = false,
                fixesBySpan = mapOf(1 to "mitral valve", 2 to "aortic valve")
            ).isCorrect
        )

        val noErrorPayload = SpotErrorPayload(
            text = "Blood enters LV via [mitral] valve.",
            segments = listOf(
                SpotErrorSegmentPayload(null, "Blood enters LV via ", isCandidate = false, isError = false, corrections = null),
                SpotErrorSegmentPayload(0, "mitral", isCandidate = true, isError = false, corrections = null),
                SpotErrorSegmentPayload(null, " valve.", isCandidate = false, isError = false, corrections = null)
            ),
            requireFix = false,
            allowNoError = true,
            noError = true
        )
        assertTrue(
            SpotErrorEvaluator.evaluate(noErrorPayload, selectedSpans = emptySet(), selectedNoError = true).isCorrect
        )
        assertFalse(
            SpotErrorEvaluator.evaluate(noErrorPayload, selectedSpans = setOf(0), selectedNoError = false).isCorrect
        )
    }

    @Test
    fun tableColumnHelper_mapsOneBasedHideableColsToZeroBasedIndices() {
        assertEquals(
            listOf(1, 2),
            TableColumnHelper.resolveHideableColumnIndices(hideableCols = listOf(2, 3), headerCount = 3)
        )
        // Out-of-bounds (0 or > headerCount) are filtered safely
        assertEquals(
            listOf(0),
            TableColumnHelper.resolveHideableColumnIndices(hideableCols = listOf(0, 1, 5, 1), headerCount = 3)
        )
    }

    @Test
    fun flashcardPositionResolver_honorsDesktopMediaPositionValues() {
        assertEquals(FlashcardLayoutPosition.TEXT_ABOVE_IMAGE, FlashcardPositionResolver.resolve("TextAboveImage"))
        assertEquals(FlashcardLayoutPosition.TEXT_ABOVE_IMAGE, FlashcardPositionResolver.resolve("aboveImage"))
        assertEquals(FlashcardLayoutPosition.TEXT_BELOW_IMAGE, FlashcardPositionResolver.resolve("TextBelowImage"))
        assertEquals(FlashcardLayoutPosition.TEXT_BELOW_IMAGE, FlashcardPositionResolver.resolve("belowImage"))
        assertEquals(FlashcardLayoutPosition.IMAGE_LEFT, FlashcardPositionResolver.resolve("left"))
        assertEquals(FlashcardLayoutPosition.IMAGE_RIGHT, FlashcardPositionResolver.resolve("right"))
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
