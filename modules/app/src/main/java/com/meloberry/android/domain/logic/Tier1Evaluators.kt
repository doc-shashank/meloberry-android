package com.meloberry.android.domain.logic

import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.data.model.AssertionReasonPayload
import com.meloberry.android.data.model.FillBlankPayload
import com.meloberry.android.data.model.NumericPayload
import com.meloberry.android.data.model.OptionPackageDto
import com.meloberry.android.data.model.SpotErrorPayload
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SubItemResultDto
import kotlin.math.abs

object QuestionKindNormalizer {
    fun toCanonicalKind(raw: String): String =
        when (raw.trim().replace("-", "").replace("_", "").lowercase()) {
            "mcq", "multiplechoice" -> "mcq"
            "flashcard" -> "flashcard"
            "fillblank", "fillintheblank" -> "fill-blank"
            "assertionreason" -> "assertion-reason"
            "spoterror", "spottheerror" -> "spot-error"
            "diff", "differentiation" -> "diff"
            "mechanism" -> "mechanism"
            "relabel", "relabelimage" -> "relabel"
            "classify" -> "classify"
            "match" -> "match"
            "numeric" -> "numeric"
            "freerecall" -> "free-recall"
            else -> raw.trim().lowercase()
        }
}

data class McqEvaluation(
    val isCorrect: Boolean,
    val correctOptionIndices: List<Int>,
    val selectedDistractors: List<String>
)

object McqEvaluator {
    fun evaluate(
        options: List<OptionPackageDto>,
        selectedIndices: Set<Int>,
        isMultiCorrect: Boolean
    ): McqEvaluation {
        val correctSet = options.filter { it.isCorrect }.map { it.index }.toSet()
        val isCorrect = if (isMultiCorrect) {
            selectedIndices.isNotEmpty() && selectedIndices == correctSet
        } else {
            selectedIndices.size == 1 && selectedIndices.first() in correctSet
        }

        val distractors = options
            .filter { it.index in selectedIndices && !it.isCorrect }
            .mapNotNull { it.text?.trim()?.takeIf { t -> t.isNotEmpty() } }

        return McqEvaluation(
            isCorrect = isCorrect,
            correctOptionIndices = correctSet.sorted(),
            selectedDistractors = distractors
        )
    }
}

data class FillBlankEvaluation(
    val isCorrect: Boolean,
    val subItemResults: List<SubItemResultDto>
)

object FillBlankEvaluator {
    fun evaluate(
        payload: FillBlankPayload,
        userAnswers: Map<Int, String>
    ): FillBlankEvaluation {
        val results = payload.blanks.map { slot ->
            val raw = userAnswers[slot.index].orEmpty().trim()
            val passed = RecallMatcher.isMatch(raw, slot.answers, payload.fuzzy, payload.caseSensitive)
            SubItemResultDto(
                subItemId = "blank_${slot.index}",
                label = "Blank ${slot.index}",
                passed = passed,
                selectedValue = raw.ifBlank { null }
            )
        }
        val allPassed = results.isNotEmpty() && results.all { it.passed }
        return FillBlankEvaluation(isCorrect = allPassed, subItemResults = results)
    }
}

data class AssertionReasonChoice(val code: String, val label: String)

data class AssertionReasonEvaluation(
    val isCorrect: Boolean,
    val expectedCode: String
)

object AssertionReasonEvaluator {
    private val options4 = listOf(
        AssertionReasonChoice(
            "both-explain",
            "Both Assertion (A) and Reason (R) are true, and R is the correct explanation of A."
        ),
        AssertionReasonChoice(
            "both-no-explain",
            "Both Assertion (A) and Reason (R) are true, but R is NOT the correct explanation of A."
        ),
        AssertionReasonChoice(
            "a-true-r-false",
            "Assertion (A) is true, but Reason (R) is false."
        ),
        AssertionReasonChoice(
            "a-false-r-true",
            "Assertion (A) is false, but Reason (R) is true."
        )
    )

    private val options5 = options4 + AssertionReasonChoice(
        "both-false",
        "Both Assertion (A) and Reason (R) are false."
    )

    fun choicesForScheme(scheme: String): List<AssertionReasonChoice> =
        when (scheme.trim().lowercase()) {
            "5opt" -> options5
            else -> options4
        }

    fun choicesForPayload(payload: AssertionReasonPayload): List<AssertionReasonChoice> {
        val custom = payload.customOptions
        if (custom != null && custom.size >= 2) {
            return custom.map { AssertionReasonChoice(it.code, it.label) }
        }
        return choicesForScheme(payload.scheme)
    }

    fun evaluate(payload: AssertionReasonPayload, selectedChoice: String): AssertionReasonEvaluation {
        val expected = payload.answer.trim().lowercase()
        val chosen = selectedChoice.trim().lowercase()
        return AssertionReasonEvaluation(
            isCorrect = chosen.isNotEmpty() && chosen == expected,
            expectedCode = expected
        )
    }
}

data class NumericEvaluation(
    val isValidNumber: Boolean,
    val isCorrect: Boolean,
    val parsedValue: Double? = null
)

object NumericEvaluator {
    fun evaluate(payload: NumericPayload, rawInput: String): NumericEvaluation {
        var cleaned = rawInput.trim().replace(",", "")
        val allUnits = buildList {
            payload.unit?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            payload.unitAliases?.mapNotNull { it.trim().takeIf { u -> u.isNotEmpty() } }?.let { addAll(it) }
        }.sortedByDescending { it.length }
        for (u in allUnits) {
            if (cleaned.endsWith(u, ignoreCase = true)) {
                cleaned = cleaned.dropLast(u.length).trim()
                break
            }
        }
        val parsed = cleaned.toDoubleOrNull()
            ?: return NumericEvaluation(isValidNumber = false, isCorrect = false, parsedValue = null)
        if (!parsed.isFinite()) {
            return NumericEvaluation(isValidNumber = false, isCorrect = false, parsedValue = null)
        }

        val tol = abs(payload.tolerance)
        val allowedDelta = when (payload.toleranceMode.trim().lowercase()) {
            "percent", "relative", "%" -> abs(payload.answer) * (tol / 100.0)
            else -> tol
        }

        val diff = abs(parsed - payload.answer)
        return NumericEvaluation(
            isValidNumber = true,
            isCorrect = diff <= allowedDelta + 1e-9,
            parsedValue = parsed
        )
    }
}

data class SpotErrorEvaluation(
    val isCorrect: Boolean,
    val errorSpanIndices: Set<Int>,
    val fixMatchedBySpan: Map<Int, Boolean>,
    val subItemResults: List<SubItemResultDto>
)

object SpotErrorEvaluator {
    fun evaluate(
        payload: SpotErrorPayload,
        selectedSpans: Set<Int>,
        selectedNoError: Boolean,
        fixesBySpan: Map<Int, String> = emptyMap()
    ): SpotErrorEvaluation {
        val candidateSegments = payload.segments.filter { (it.isCandidate || it.isError) && it.spanIndex != null }
        val errorSegments = candidateSegments.filter { it.isError }
        val errorIndices = errorSegments.mapNotNull { it.spanIndex }.toSet()

        if (payload.noError || errorSegments.isEmpty()) {
            val ok = selectedNoError && selectedSpans.isEmpty()
            return SpotErrorEvaluation(
                isCorrect = ok,
                errorSpanIndices = emptySet(),
                fixMatchedBySpan = emptyMap(),
                subItemResults = listOf(
                    SubItemResultDto(
                        subItemId = "no_error",
                        label = "No Error",
                        passed = ok,
                        selectedValue = if (selectedNoError) "no-error" else null
                    )
                )
            )
        }

        var allOk = !selectedNoError
        val fixMatchedBySpan = linkedMapOf<Int, Boolean>()
        val subResults = mutableListOf<SubItemResultDto>()

        for (seg in candidateSegments) {
            val idx = seg.spanIndex ?: continue
            val picked = idx in selectedSpans
            if (seg.isError) {
                val fixOk = if (!payload.requireFix) {
                    picked
                } else {
                    picked && RecallMatcher.isMatch(
                        fixesBySpan[idx],
                        seg.corrections.orEmpty(),
                        fuzzy = true,
                        caseSensitive = false
                    )
                }
                fixMatchedBySpan[idx] = fixOk
                val passed = picked && fixOk
                if (!passed) allOk = false
                subResults.add(
                    SubItemResultDto(
                        subItemId = "span_$idx",
                        label = seg.text,
                        passed = passed,
                        selectedValue = if (picked) (fixesBySpan[idx]?.trim()?.ifEmpty { null } ?: "flagged") else null
                    )
                )
            } else if (picked) {
                allOk = false
                subResults.add(
                    SubItemResultDto(
                        subItemId = "fp_$idx",
                        label = seg.text,
                        passed = false,
                        selectedValue = "false-positive"
                    )
                )
            }
        }

        return SpotErrorEvaluation(
            isCorrect = allOk,
            errorSpanIndices = errorIndices,
            fixMatchedBySpan = fixMatchedBySpan,
            subItemResults = subResults
        )
    }
}

object TableColumnHelper {
    /**
     * Desktop `TableBlockPayload.HideableCols` uses 1-based column indices.
     * Maps valid 1-based numbers into distinct 0-based indices within `0 until headerCount`.
     */
    fun resolveHideableColumnIndices(hideableCols: List<Int>, headerCount: Int): List<Int> {
        if (headerCount <= 0) return emptyList()
        return hideableCols
            .map { it - 1 }
            .filter { it in 0 until headerCount }
            .distinct()
    }
}

enum class FlashcardLayoutPosition {
    TEXT_ABOVE_IMAGE,
    TEXT_BELOW_IMAGE,
    IMAGE_LEFT,
    IMAGE_RIGHT
}

object FlashcardPositionResolver {
    fun resolve(position: String?): FlashcardLayoutPosition =
        when (position.orEmpty().trim().replace("-", "").replace("_", "").lowercase()) {
            "textaboveimage", "aboveimage", "above", "top" -> FlashcardLayoutPosition.TEXT_ABOVE_IMAGE
            "left", "imageleft" -> FlashcardLayoutPosition.IMAGE_LEFT
            "right", "imageright" -> FlashcardLayoutPosition.IMAGE_RIGHT
            else -> FlashcardLayoutPosition.TEXT_BELOW_IMAGE
        }
}

object LinkTargetResolver {
    fun resolveSlideIndex(card: ArticleLinkCardDto, slides: List<PlayableSlide>): Int? {
        val rawId = card.id.trim()
        if (rawId.isEmpty() || rawId.contains('#')) return null

        for (slide in slides) {
            if (slide.componentId.equals(rawId, ignoreCase = true)) return slide.slideIndex
            if (slide.refKey?.equals(rawId, ignoreCase = true) == true) return slide.slideIndex
            when (slide) {
                is PlayableSlide.QuestionSlide -> {
                    if (slide.question.id.equals(rawId, ignoreCase = true)) return slide.slideIndex
                    if (slide.question.refKey?.equals(rawId, ignoreCase = true) == true) return slide.slideIndex
                }
                is PlayableSlide.CaseStudySlide -> {
                    if (slide.questions.any { it.id.equals(rawId, ignoreCase = true) || it.refKey?.equals(rawId, ignoreCase = true) == true }) {
                        return slide.slideIndex
                    }
                }
                is PlayableSlide.ArticleSlide -> Unit
            }
        }
        return null
    }
}
