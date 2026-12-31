package com.meloberry.android.domain.logic

import com.meloberry.android.data.model.ClassifyPayload
import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.DiffPayload
import com.meloberry.android.data.model.DiffSpecialCellPayload
import com.meloberry.android.data.model.FillBlankSlotPayload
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

    /**
     * Consistent 1-based display pin number shared by canvas badges and inspector headers.
     */
    fun displayPinNumber(
        hotspots: List<DiagramHotspotPayload>,
        hotspot: DiagramHotspotPayload
    ): Int {
        val listIdx = hotspots.indexOfFirst { it.index == hotspot.index }
        return if (listIdx >= 0) listIdx + 1 else (hotspot.index + 1).coerceAtLeast(1)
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
        val mode = payload.mode.trim().lowercase()
        val useFuzzy = mode != "bank" && payload.fuzzy
        val distractorSet = payload.distractors
            .map { RecallMatcher.normalize(it, payload.caseSensitive) }
            .filter { it.isNotEmpty() }
            .toSet()
        val selectedDistractors = mutableListOf<String>()

        val subResults = payload.boxes.map { box ->
            val raw = userLabelsByBoxIndex[box.index].orEmpty().trim()
            val candidates = buildList {
                add(box.label)
                addAll(box.aliases)
            }
            val passed = RecallMatcher.isMatch(raw, candidates, fuzzy = useFuzzy, caseSensitive = payload.caseSensitive)
            if (!passed && raw.isNotEmpty()) {
                val normRaw = RecallMatcher.normalize(raw, payload.caseSensitive)
                if (normRaw in distractorSet) {
                    selectedDistractors.add(raw)
                }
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

    fun evaluateReveal(ratingKey: String): Boolean {
        val norm = ratingKey.trim().lowercase()
        return norm.isNotEmpty() && norm != "again" && norm != "needsreview"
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
            val isDistractor = item.isDistractor || item.bucketId == null
            val passed = if (isDistractor) {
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

data class MatchBankOption(
    val optionId: Int,
    val text: String?,
    val imagePath: String?,
    val correctPairId: Int?
)

object MatchEvaluator {
    fun buildRightPool(payload: MatchPayload): List<MatchBankOption> {
        val pool = mutableListOf<MatchBankOption>()
        payload.pairs.forEachIndexed { idx, pair ->
            pool.add(
                MatchBankOption(
                    optionId = idx,
                    text = pair.right?.takeIf { it.isNotBlank() },
                    imagePath = pair.rightImagePath?.takeIf { it.isNotBlank() },
                    correctPairId = pair.pairId
                )
            )
        }
        var nextOptId = pool.size
        for (dist in payload.distractors) {
            val txt = dist.text?.takeIf { it.isNotBlank() }
            val img = dist.imagePath?.takeIf { it.isNotBlank() }
            if (txt != null || img != null) {
                pool.add(
                    MatchBankOption(
                        optionId = nextOptId++,
                        text = txt,
                        imagePath = img,
                        correctPairId = null
                    )
                )
            }
        }
        return pool
    }

    fun evaluate(
        payload: MatchPayload,
        pairIdToOptionId: Map<Int, Int>
    ): Tier2Evaluation {
        val pool = buildRightPool(payload)
        val optById = pool.associateBy { it.optionId }
        val selectedDistractors = mutableListOf<String>()

        val subResults = payload.pairs.map { pair ->
            val assignedOpt = pairIdToOptionId[pair.pairId]?.let { optById[it] }
            val passed = assignedOpt != null && assignedOpt.correctPairId == pair.pairId
            if (!passed && assignedOpt != null && assignedOpt.correctPairId == null) {
                val distLabel = assignedOpt.text ?: assignedOpt.imagePath ?: "Option ${assignedOpt.optionId}"
                selectedDistractors.add(distLabel)
            }
            SubItemResultDto(
                subItemId = "pair_${pair.pairId}",
                label = pair.left ?: pair.leftImagePath ?: "Pair ${pair.pairId}",
                passed = passed,
                selectedValue = assignedOpt?.let { it.text ?: it.imagePath }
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

data class DiffSlotKey(
    val rowIndex: Int,
    val colIndex: Int,
    val slotIndex: Int = 1
)

object DiffEvaluator {
    fun isInteractiveColumn(colIndex: Int): Boolean = colIndex > 0

    fun blankSlotsForCell(cell: DiffSpecialCellPayload): List<FillBlankSlotPayload> {
        val explicit = cell.blankSlots
        if (!explicit.isNullOrEmpty()) return explicit
        val fallback = cell.blankAnswers
        if (!fallback.isNullOrEmpty()) return listOf(FillBlankSlotPayload(index = 1, answers = fallback))
        return emptyList()
    }

    fun evaluateFill(
        payload: DiffPayload,
        userAnswersBySlot: Map<DiffSlotKey, String>
    ): Tier2Evaluation {
        val blankCells = payload.specialCells.filter { it.isBlank }
        val subResults = mutableListOf<SubItemResultDto>()
        for (cell in blankCells) {
            val slots = blankSlotsForCell(cell)
            for (slot in slots) {
                val key = DiffSlotKey(cell.rowIndex, cell.colIndex, slot.index)
                val raw = userAnswersBySlot[key].orEmpty().trim()
                val passed = RecallMatcher.isMatch(raw, slot.answers, payload.fuzzy, payload.caseSensitive)
                subResults.add(
                    SubItemResultDto(
                        subItemId = "cell_${cell.rowIndex}_${cell.colIndex}_${slot.index}",
                        label = "Row ${cell.rowIndex + 1}, Col ${cell.colIndex + 1} (#${slot.index})",
                        passed = passed,
                        selectedValue = raw.ifBlank { null }
                    )
                )
            }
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
        val errorCells = payload.specialCells.filter { it.isError && isInteractiveColumn(it.colIndex) }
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
                RecallMatcher.isMatch(rawFix, c.corrections.orEmpty(), payload.fuzzy, payload.caseSensitive)
            }
            SubItemResultDto(
                subItemId = "cell_${c.rowIndex}_${c.colIndex}",
                label = c.wrongText ?: "Row ${c.rowIndex + 1}, Col ${c.colIndex + 1}",
                passed = hit && fixOk,
                selectedValue = if (hit) (fixesByCell[key]?.trim()?.ifEmpty { null } ?: "flagged") else null
            )
        }
        val noFalsePositives = flaggedCells.all { isInteractiveColumn(it.second) && it in errorKeySet }
        val isCorrect = noFalsePositives && subResults.all { it.passed }
        return Tier2Evaluation(isCorrect, subResults)
    }

    fun evaluateRearrange(
        payload: DiffPayload,
        arrangedRows: List<List<String>>
    ): Tier2Evaluation {
        val subResults = mutableListOf<SubItemResultDto>()
        for (r in payload.rows.indices) {
            val expectedRow = payload.rows[r]
            val actualRow = arrangedRows.getOrNull(r).orEmpty()
            for (c in 1 until expectedRow.size) {
                val expectedVal = expectedRow[c]
                val actualVal = actualRow.getOrNull(c).orEmpty()
                val passed = actualVal == expectedVal
                val rowLabel = expectedRow.firstOrNull()?.ifBlank { null } ?: "Row ${r + 1}"
                val colLabel = payload.headers.getOrNull(c)?.ifBlank { null } ?: "Col ${c + 1}"
                subResults.add(
                    SubItemResultDto(
                        subItemId = "cell_${r}_${c}",
                        label = "$rowLabel · $colLabel",
                        passed = passed,
                        selectedValue = actualVal
                    )
                )
            }
        }
        val allPassed = subResults.isNotEmpty() && subResults.all { it.passed }
        return Tier2Evaluation(allPassed, subResults)
    }
}

/**
 * Emits per-child-question leaf telemetry records for Case Study slides, matching Desktop
 * `player.js` + `SlideOutcomeMapper` (`SessionAnalysisReport` v1.0).
 */
object CaseStudyTelemetryBuilder {
    fun buildLeafRecords(
        slide: PlayableSlide.CaseStudySlide,
        subRecords: Map<String, SlideTelemetryRecord>,
        slideActiveTimeMs: Long,
        slideIdlePausedMs: Long,
        slideVisitedCount: Int,
        startingSlideIndex: Int
    ): List<SlideTelemetryRecord> {
        if (slide.questions.isEmpty()) return emptyList()
        val count = slide.questions.size
        val perQActive = slideActiveTimeMs / count
        val activeRemainder = slideActiveTimeMs % count
        val perQIdle = slideIdlePausedMs / count
        val idleRemainder = slideIdlePausedMs % count

        return slide.questions.mapIndexed { idx, q ->
            val activeShare = perQActive + if (idx == 0) activeRemainder else 0L
            val idleShare = perQIdle + if (idx == 0) idleRemainder else 0L
            val recorded = subRecords[q.id]
            val canonicalKind = QuestionKindNormalizer.toCanonicalKind(q.questionType)
            (recorded ?: SlideTelemetryRecord(
                slideIndex = startingSlideIndex + idx,
                id = q.id,
                kind = canonicalKind,
                activeTimeSpentMs = activeShare,
                idlePausedMs = idleShare,
                visitedCount = slideVisitedCount,
                refKey = q.refKey ?: slide.refKey,
                componentId = slide.componentId,
                topicTitle = slide.title,
                sourceWorkspaceId = q.sourceWorkspaceId,
                sourceQuestionId = q.sourceQuestionId,
                sourceRefKey = q.sourceRefKey
            )).copy(
                slideIndex = startingSlideIndex + idx,
                id = q.id,
                kind = canonicalKind,
                activeTimeSpentMs = activeShare,
                idlePausedMs = idleShare,
                visitedCount = slideVisitedCount.coerceAtLeast(recorded?.visitedCount ?: 0),
                componentId = slide.componentId,
                topicTitle = slide.title
            )
        }
    }
}
