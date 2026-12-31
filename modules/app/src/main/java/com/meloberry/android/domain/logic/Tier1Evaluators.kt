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
import kotlin.math.min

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
            val passed = slot.answers.any { expected ->
                matchesAnswer(raw, expected.trim(), payload.fuzzy, payload.caseSensitive)
            }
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

    internal fun matchesAnswer(
        candidate: String,
        expected: String,
        fuzzy: Boolean,
        caseSensitive: Boolean
    ): Boolean {
        if (candidate.isEmpty() || expected.isEmpty()) return false
        val c = if (caseSensitive) candidate else candidate.lowercase()
        val e = if (caseSensitive) expected else expected.lowercase()
        if (c == e) return true
        if (!fuzzy) return false
        val maxDist = if (e.length >= 5) 1 else 0
        return maxDist > 0 && levenshtein(c, e) <= maxDist
    }

    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = min(
                    min(curr[j] + 1, prev[j + 1] + 1),
                    prev[j] + cost
                )
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }
}

data class AssertionReasonChoice(val code: String, val label: String)

data class AssertionReasonEvaluation(
    val isCorrect: Boolean,
    val expectedCode: String
)

object AssertionReasonEvaluator {
    private val classic5 = listOf(
        AssertionReasonChoice("a", "Both Assertion and Reason are true, and Reason is the correct explanation of Assertion."),
        AssertionReasonChoice("b", "Both Assertion and Reason are true, but Reason is NOT the correct explanation of Assertion."),
        AssertionReasonChoice("c", "Assertion is true, but Reason is false."),
        AssertionReasonChoice("d", "Assertion is false, but Reason is true."),
        AssertionReasonChoice("e", "Both Assertion and Reason are false.")
    )

    private val trueFalse4 = listOf(
        AssertionReasonChoice("a", "Both statements are true."),
        AssertionReasonChoice("b", "Statement 1 is true, Statement 2 is false."),
        AssertionReasonChoice("c", "Statement 1 is false, Statement 2 is true."),
        AssertionReasonChoice("d", "Both statements are false.")
    )

    fun choicesForScheme(scheme: String): List<AssertionReasonChoice> =
        when (scheme.trim().lowercase()) {
            "tf4", "truefalse4" -> trueFalse4
            else -> classic5
        }

    fun choicesForPayload(payload: AssertionReasonPayload): List<AssertionReasonChoice> {
        val custom = payload.customOptions
        if (!custom.isNullOrEmpty()) {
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
    val errorSpanIndex: Int?,
    val fixMatched: Boolean
)

object SpotErrorEvaluator {
    fun evaluate(
        payload: SpotErrorPayload,
        selectedSpanIndex: Int?,
        selectedNoError: Boolean,
        fixText: String?
    ): SpotErrorEvaluation {
        if (payload.noError) {
            return SpotErrorEvaluation(
                isCorrect = selectedNoError && selectedSpanIndex == null,
                errorSpanIndex = null,
                fixMatched = selectedNoError
            )
        }

        val errorSegment = payload.segments.firstOrNull { it.isError }
            ?: return SpotErrorEvaluation(
                isCorrect = selectedNoError,
                errorSpanIndex = null,
                fixMatched = selectedNoError
            )

        if (selectedNoError || selectedSpanIndex != errorSegment.spanIndex) {
            return SpotErrorEvaluation(
                isCorrect = false,
                errorSpanIndex = errorSegment.spanIndex,
                fixMatched = false
            )
        }

        if (!payload.requireFix) {
            return SpotErrorEvaluation(
                isCorrect = true,
                errorSpanIndex = errorSegment.spanIndex,
                fixMatched = true
            )
        }

        val trimmedFix = fixText.orEmpty().trim()
        val allowedFixes = errorSegment.corrections.orEmpty()
        val fixOk = trimmedFix.isNotEmpty() && allowedFixes.any { expected ->
            expected.trim().equals(trimmedFix, ignoreCase = true)
        }
        return SpotErrorEvaluation(
            isCorrect = fixOk,
            errorSpanIndex = errorSegment.spanIndex,
            fixMatched = fixOk
        )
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
