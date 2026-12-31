package com.meloberry.android.domain.logic

import com.meloberry.android.data.model.ClassifyPayload
import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.DiffPayload
import com.meloberry.android.data.model.MatchPayload
import com.meloberry.android.data.model.MechanismPayload
import com.meloberry.android.data.model.RelabelPayload
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.domain.model.SubItemResultDto

data class ImageDisplayBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

object DiagramCoordinateMapper {
    fun computeFitImageBounds(
        imageWidth: Float,
        imageHeight: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): ImageDisplayBounds {
        if (imageWidth <= 0f || imageHeight <= 0f || viewportWidth <= 0f || viewportHeight <= 0f) {
            return ImageDisplayBounds(0f, 0f, viewportWidth.coerceAtLeast(0f), viewportHeight.coerceAtLeast(0f))
        }
        val scale = minOf(viewportWidth / imageWidth, viewportHeight / imageHeight)
        val drawW = imageWidth * scale
        val drawH = imageHeight * scale
        val left = (viewportWidth - drawW) / 2f
        val top = (viewportHeight - drawH) / 2f
        return ImageDisplayBounds(left, top, drawW, drawH)
    }

    fun findTappedHotspot(
        tapX: Float,
        tapY: Float,
        bounds: ImageDisplayBounds,
        hotspots: List<DiagramHotspotPayload>,
        hitPaddingPx: Float = 8f
    ): DiagramHotspotPayload? {
        if (bounds.width <= 0f || bounds.height <= 0f) return null
        return hotspots.firstOrNull { hs ->
            hs.effectiveRects().any { r ->
                val rx = bounds.left + (r[0].toFloat() * bounds.width)
                val ry = bounds.top + (r[1].toFloat() * bounds.height)
                val rw = r[2].toFloat() * bounds.width
                val rh = r[3].toFloat() * bounds.height
                tapX in (rx - hitPaddingPx)..(rx + rw + hitPaddingPx) &&
                    tapY in (ry - hitPaddingPx)..(ry + rh + hitPaddingPx)
            }
        }
    }
}

data class Tier2Evaluation(
    val isCorrect: Boolean,
    val subItemResults: List<SubItemResultDto>,
    val selectedDistractors: List<String> = emptyList()
)

object RelabelEvaluator {
    fun evaluate(
        payload: RelabelPayload,
        userLabelsByBoxIndex: Map<Int, String>
    ): Tier2Evaluation {
        val distractorSet = payload.distractors.map { it.trim().lowercase() }.toSet()
        val selectedDistractors = mutableListOf<String>()

        val subResults = payload.boxes.map { box ->
            val raw = userLabelsByBoxIndex[box.index].orEmpty().trim()
            val candidates = buildList {
                add(box.label)
                addAll(box.aliases)
            }
            val passed = candidates.any { expected ->
                FillBlankEvaluator.matchesAnswer(raw, expected.trim(), payload.fuzzy, payload.caseSensitive)
            }
            if (!passed && raw.isNotEmpty() && raw.lowercase() in distractorSet) {
                selectedDistractors.add(raw)
            }
            SubItemResultDto(
                subItemId = "box_${box.index}",
                label = box.label,
                passed = passed,
                selectedValue = raw.ifBlank { null }
            )
        }

        val allPassed = subResults.isNotEmpty() && subResults.all { it.passed }
        return Tier2Evaluation(allPassed, subResults, selectedDistractors.distinct())
    }
}

object ClassifyEvaluator {
    fun evaluate(
        payload: ClassifyPayload,
        itemToBucketAssignments: Map<Int, Int>
    ): Tier2Evaluation {
        val bucketNames = payload.buckets.associateBy({ it.bucketId }, { it.name })
        val subResults = payload.items.map { item ->
            val assigned = itemToBucketAssignments[item.itemId]
            val passed = if (item.isDistractor) {
                assigned == null
            } else {
                assigned != null && assigned == item.bucketId
            }
            SubItemResultDto(
                subItemId = "item_${item.itemId}",
                label = item.text ?: item.imagePath ?: "Item ${item.itemId}",
                passed = passed,
                selectedValue = assigned?.let { bucketNames[it] ?: it.toString() }
            )
        }
        val allPassed = subResults.isNotEmpty() && subResults.all { it.passed }
        return Tier2Evaluation(allPassed, subResults)
    }
}

object MatchEvaluator {
    fun evaluate(
        payload: MatchPayload,
        leftPairIdToSelectedRight: Map<Int, String>
    ): Tier2Evaluation {
        val distractorSet = payload.distractors
            .mapNotNull { (it.text ?: it.imagePath)?.trim()?.lowercase() }
            .toSet()
        val selectedDistractors = mutableListOf<String>()

        val subResults = payload.pairs.map { pair ->
            val chosen = leftPairIdToSelectedRight[pair.pairId].orEmpty().trim()
            val expectedKey = (pair.right ?: pair.rightImagePath).orEmpty().trim()
            val passed = chosen.isNotEmpty() && chosen.equals(expectedKey, ignoreCase = true)
            if (!passed && chosen.isNotEmpty() && chosen.lowercase() in distractorSet) {
                selectedDistractors.add(chosen)
            }
            SubItemResultDto(
                subItemId = "pair_${pair.pairId}",
                label = pair.left ?: pair.leftImagePath ?: "Pair ${pair.pairId}",
                passed = passed,
                selectedValue = chosen.ifBlank { null }
            )
        }

        val allPassed = subResults.isNotEmpty() && subResults.all { it.passed }
        return Tier2Evaluation(allPassed, subResults, selectedDistractors.distinct())
    }
}

object MechanismEvaluator {
    fun evaluate(
        payload: MechanismPayload,
        orderedStepIds: List<Int>
    ): Tier2Evaluation {
        val byId = payload.steps.associateBy { it.stepId }
        val requiredSteps = payload.steps.filter { !it.isDistractor }
        val requiredIds = requiredSteps.map { it.stepId }.toSet()
        val chosenDistractors = mutableListOf<String>()

        val subResults = mutableListOf<SubItemResultDto>()
        var lastGroup = Int.MIN_VALUE
        var orderValid = true

        for (stepId in orderedStepIds) {
            val step = byId[stepId] ?: continue
            if (step.isDistractor) {
                orderValid = false
                chosenDistractors.add(step.text)
                subResults.add(
                    SubItemResultDto(
                        subItemId = "step_${step.stepId}",
                        label = step.text,
                        passed = false,
                        selectedValue = "distractor"
                    )
                )
            } else {
                val inOrder = step.orderGroup >= lastGroup
                if (!inOrder) orderValid = false
                lastGroup = maxOf(lastGroup, step.orderGroup)
                subResults.add(
                    SubItemResultDto(
                        subItemId = "step_${step.stepId}",
                        label = step.text,
                        passed = inOrder,
                        selectedValue = "group_${step.orderGroup}"
                    )
                )
            }
        }

        val chosenRequiredSet = orderedStepIds.filter { it in requiredIds }.toSet()
        val allRequiredIncluded = chosenRequiredSet.size == requiredIds.size
        for (req in requiredSteps) {
            if (req.stepId !in chosenRequiredSet) {
                subResults.add(
                    SubItemResultDto(
                        subItemId = "step_${req.stepId}",
                        label = req.text,
                        passed = false,
                        selectedValue = null
                    )
                )
            }
        }

        val isCorrect = orderValid && allRequiredIncluded && chosenDistractors.isEmpty() && requiredSteps.isNotEmpty()
        return Tier2Evaluation(isCorrect, subResults, chosenDistractors.distinct())
    }
}

object DiffEvaluator {
    fun evaluateFill(
        payload: DiffPayload,
        userAnswersByCell: Map<Pair<Int, Int>, String>
    ): Tier2Evaluation {
        val blankCells = payload.specialCells.filter { it.isBlank }
        val subResults = blankCells.map { cell ->
            val key = cell.rowIndex to cell.colIndex
            val raw = userAnswersByCell[key].orEmpty().trim()
            val expectedList = cell.blankAnswers.orEmpty()
            val passed = expectedList.any { expected ->
                FillBlankEvaluator.matchesAnswer(raw, expected.trim(), payload.fuzzy, payload.caseSensitive)
            }
            SubItemResultDto(
                subItemId = "cell_${cell.rowIndex}_${cell.colIndex}",
                label = "Row ${cell.rowIndex + 1}, Col ${cell.colIndex + 1}",
                passed = passed,
                selectedValue = raw.ifBlank { null }
            )
        }
        val allPassed = subResults.isNotEmpty() && subResults.all { it.passed }
        return Tier2Evaluation(allPassed, subResults)
    }

    fun evaluateError(
        payload: DiffPayload,
        flaggedCells: Set<Pair<Int, Int>>,
        selectedNoError: Boolean,
        fixesByCell: Map<Pair<Int, Int>, String> = emptyMap()
    ): Tier2Evaluation {
        val errorCells = payload.specialCells.filter { it.isError }
        if (errorCells.isEmpty()) {
            val passed = selectedNoError && flaggedCells.isEmpty()
            return Tier2Evaluation(
                isCorrect = passed,
                subItemResults = listOf(SubItemResultDto("diff_no_error", "No Error", passed, selectedNoError.toString()))
            )
        }

        if (selectedNoError) {
            return Tier2Evaluation(
                isCorrect = false,
                subItemResults = errorCells.map { c ->
                    SubItemResultDto(
                        subItemId = "cell_${c.rowIndex}_${c.colIndex}",
                        label = c.wrongText ?: "Row ${c.rowIndex + 1}, Col ${c.colIndex + 1}",
                        passed = false,
                        selectedValue = "no_error"
                    )
                }
            )
        }

        val errorKeySet = errorCells.map { it.rowIndex to it.colIndex }.toSet()
        val subResults = errorCells.map { c ->
            val key = c.rowIndex to c.colIndex
            val hit = key in flaggedCells
            val fixOk = if (!payload.requireFix) true else {
                val rawFix = fixesByCell[key].orEmpty().trim()
                c.corrections.orEmpty().any { expected ->
                    FillBlankEvaluator.matchesAnswer(rawFix, expected.trim(), payload.fuzzy, payload.caseSensitive)
                }
            }
            SubItemResultDto(
                subItemId = "cell_${c.rowIndex}_${c.colIndex}",
                label = c.wrongText ?: "Row ${c.rowIndex + 1}, Col ${c.colIndex + 1}",
                passed = hit && fixOk,
                selectedValue = if (hit) (fixesByCell[key]?.ifBlank { null } ?: "flagged") else null
            )
        }
        val noFalsePositives = flaggedCells.all { it in errorKeySet }
        val isCorrect = noFalsePositives && subResults.all { it.passed }
        return Tier2Evaluation(isCorrect, subResults)
    }
}

object CaseStudyTelemetryAggregator {
    fun aggregate(
        slide: PlayableSlide.CaseStudySlide,
        subRecords: Map<String, SlideTelemetryRecord>,
        activeTimeSpentMs: Long,
        idlePausedMs: Long,
        visitedCount: Int
    ): SlideTelemetryRecord {
        val subItemResults = mutableListOf<SubItemResultDto>()
        val distractors = mutableListOf<String>()
        var allCorrect = slide.questions.isNotEmpty()
        var allFirstTry = slide.questions.isNotEmpty()
        var totalAttempts = 0

        for (q in slide.questions) {
            val rec = subRecords[q.id]
            val passed = rec?.isCorrect == true
            val firstTry = rec?.firstTryCorrect == true
            if (!passed) allCorrect = false
            if (!firstTry) allFirstTry = false
            totalAttempts += rec?.checkAttempts ?: 0
            rec?.selectedDistractors?.let { distractors.addAll(it) }

            subItemResults.add(
                SubItemResultDto(
                    subItemId = q.id,
                    label = q.questionType,
                    passed = passed,
                    selectedValue = rec?.flashcardRating ?: rec?.isCorrect?.toString()
                )
            )
        }

        return SlideTelemetryRecord(
            slideIndex = slide.slideIndex,
            id = slide.componentId,
            kind = "case",
            activeTimeSpentMs = activeTimeSpentMs,
            idlePausedMs = idlePausedMs,
            visitedCount = visitedCount,
            checkAttempts = totalAttempts,
            firstTryCorrect = if (slide.questions.isNotEmpty()) allFirstTry else null,
            isCorrect = if (slide.questions.isNotEmpty()) allCorrect else null,
            refKey = slide.refKey,
            componentId = slide.componentId,
            topicTitle = slide.title,
            subItemResults = subItemResults,
            selectedDistractors = distractors.distinct().ifEmpty { null }
        )
    }
}
