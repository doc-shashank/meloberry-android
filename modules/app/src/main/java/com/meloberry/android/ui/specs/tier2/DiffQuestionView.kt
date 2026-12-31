package com.meloberry.android.ui.specs.tier2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.DiffSpecialCellPayload
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.DiffEvaluator
import com.meloberry.android.domain.logic.DiffSlotKey
import com.meloberry.android.domain.logic.FillBlankPromptFormatter
import com.meloberry.android.domain.logic.Tier2Evaluation
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.specs.tier1.FeedbackAndExplanationCard
import com.meloberry.android.ui.specs.tier1.QuestionKindBadge
import com.meloberry.android.ui.specs.tier1.baseTelemetryRecord
import com.meloberry.android.ui.theme.LocalMeloberryColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiffQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseDiff(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Comparison table payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val mode = payload.mode.trim().lowercase()
        val isFillMode = mode == "fill"
        val isSpotWrongMode = mode == "spot-wrong"
        val isRearrangeMode = mode == "rearrange"

        val specialMap = remember(payload.specialCells) {
            payload.specialCells.associateBy { it.rowIndex to it.colIndex }
        }
        val allBlankKeys = remember(payload.specialCells) {
            buildList {
                payload.specialCells.filter { it.isBlank }.forEach { cell ->
                    DiffEvaluator.blankSlotsForCell(cell).forEach { slot ->
                        add(DiffSlotKey(cell.rowIndex, cell.colIndex, slot.index))
                    }
                }
            }
        }
        val fillAnswers = remember(question.id) { mutableStateMapOf<DiffSlotKey, String>() }
        var activeSlotKey by remember(question.id) { mutableStateOf(allBlankKeys.firstOrNull()) }

        var flaggedCells by remember(question.id) { mutableStateOf(setOf<Pair<Int, Int>>()) }
        val fixesByCell = remember(question.id) { mutableStateMapOf<Pair<Int, Int>, String>() }
        var selectedNoError by remember(question.id) { mutableStateOf(false) }

        val rearrRows = remember(question.id, payload.rows, payload.shuffleBank) {
            mutableStateListOf<List<String>>().apply {
                payload.rows.forEach { row ->
                    if (isRearrangeMode && row.size >= 3) {
                        val cols = row.drop(1)
                        val arranged = if (payload.shuffleBank) {
                            val shuffled = cols.shuffled()
                            if (shuffled == cols && cols.distinct().size >= 2) {
                                shuffled.drop(1) + shuffled.first()
                            } else {
                                shuffled
                            }
                        } else {
                            cols
                        }
                        add(listOf(row.first()) + arranged)
                    } else {
                        add(row)
                    }
                }
            }
        }
        var swapSource by remember(question.id) { mutableStateOf<Pair<Int, Int>?>(null) }

        var evaluation by remember(question.id) { mutableStateOf<Tier2Evaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        val bankTerms = remember(question.id, payload.specialCells, payload.distractors, payload.shuffleBank) {
            val fromBlanks = payload.specialCells
                .filter { it.isBlank }
                .flatMap { DiffEvaluator.blankSlotsForCell(it) }
                .mapNotNull { it.answers.firstOrNull()?.takeIf(String::isNotBlank) }
            val fromDistractors = payload.distractors.orEmpty().filter { it.isNotBlank() }
            val combined = fromBlanks + fromDistractors
            if (payload.shuffleBank) combined.shuffled() else combined
        }

        val handleRearrangeTap: (Int, Int) -> Unit = { r, c ->
            if (DiffEvaluator.isInteractiveColumn(c)) {
                val currentSrc = swapSource
                if (currentSrc == null || currentSrc.first != r) {
                    swapSource = r to c
                } else if (currentSrc.second == c) {
                    swapSource = null
                } else {
                    val row = rearrRows[r].toMutableList()
                    val tmp = row[currentSrc.second]
                    row[currentSrc.second] = row[c]
                    row[c] = tmp
                    rearrRows[r] = row
                    swapSource = null
                    evaluation = null
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val defaultSplit = maxWidth >= 640.dp
            var useSplitTable by remember(question.id, defaultSplit) { mutableStateOf(defaultSplit) }

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuestionKindBadge(
                        when {
                            isSpotWrongMode -> "Diff · Spot Wrong"
                            isRearrangeMode -> "Diff · Rearrange"
                            else -> "Diff · Fill Table"
                        }
                    )
                    FilterChip(
                        selected = useSplitTable,
                        onClick = { useSplitTable = !useSplitTable },
                        label = { Text(if (useSplitTable) "Table View" else "Card View") }
                    )
                }

                if (!payload.title.isNullOrBlank()) {
                    MeloberryMarkdownText(
                        markdown = payload.title,
                        baseStyle = MaterialTheme.typography.titleMedium,
                        textColor = tokens.text
                    )
                }

                if (isRearrangeMode) {
                    Text(
                        "Tap two cells in the same row to swap them horizontally (first column is fixed).",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.muted
                    )
                } else if (isSpotWrongMode) {
                    Text(
                        "Tap every erroneous cell${if (payload.requireFix) " and enter its correction" else ""} (first column is fixed).",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.muted
                    )
                }

                if (isFillMode && payload.bank && bankTerms.isNotEmpty()) {
                    Text(
                        "Tap a word bank chip to fill the active blank:",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.muted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        bankTerms.forEach { term ->
                            val isUsed = fillAnswers.values.any { it.equals(term, ignoreCase = !payload.caseSensitive) }
                            Surface(
                                color = if (isUsed) tokens.background else tokens.accentSoft,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (isUsed) tokens.border else tokens.accent.copy(alpha = 0.5f)),
                                onClick = {
                                    val target = activeSlotKey
                                        ?: allBlankKeys.firstOrNull { fillAnswers[it].isNullOrBlank() }
                                        ?: allBlankKeys.firstOrNull()
                                    if (target != null) {
                                        fillAnswers[target] = term
                                        evaluation = null
                                        val nextEmpty = allBlankKeys.firstOrNull { fillAnswers[it].isNullOrBlank() }
                                        if (nextEmpty != null) activeSlotKey = nextEmpty
                                    }
                                }
                            ) {
                                Text(
                                    term,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isUsed) tokens.muted else tokens.accent
                                )
                            }
                        }
                    }
                }

                val displayRows = if (isRearrangeMode) rearrRows.toList() else payload.rows

                if (useSplitTable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Row(modifier = Modifier.background(tokens.accentSoft, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))) {
                            payload.headers.forEach { h ->
                                Box(modifier = Modifier.widthIn(min = 128.dp, max = 230.dp).padding(10.dp)) {
                                    MeloberryMarkdownText(
                                        markdown = h,
                                        baseStyle = MaterialTheme.typography.bodyMedium,
                                        textColor = tokens.accent
                                    )
                                }
                            }
                        }
                        displayRows.forEachIndexed { rIdx, rowCells ->
                            Row {
                                rowCells.forEachIndexed { cIdx, cellText ->
                                    Box(modifier = Modifier.widthIn(min = 128.dp, max = 230.dp).padding(8.dp)) {
                                        DiffCellContent(
                                            rowIndex = rIdx,
                                            colIndex = cIdx,
                                            cellText = cellText,
                                            special = specialMap[rIdx to cIdx],
                                            isFillMode = isFillMode,
                                            isSpotWrongMode = isSpotWrongMode,
                                            isRearrangeMode = isRearrangeMode,
                                            requireFix = payload.requireFix,
                                            placeholder = payload.placeholder,
                                            fillAnswers = fillAnswers,
                                            activeSlotKey = activeSlotKey,
                                            isFlagged = (rIdx to cIdx) in flaggedCells,
                                            fixValue = fixesByCell[rIdx to cIdx].orEmpty(),
                                            isSwapSelected = swapSource == (rIdx to cIdx),
                                            evaluation = evaluation,
                                            onFocusSlot = { activeSlotKey = it },
                                            onFillChange = { key, value ->
                                                fillAnswers[key] = value
                                                evaluation = null
                                            },
                                            onToggleFlag = {
                                                if (!DiffEvaluator.isInteractiveColumn(cIdx)) return@DiffCellContent
                                                selectedNoError = false
                                                val key = rIdx to cIdx
                                                flaggedCells = if (key in flaggedCells) flaggedCells - key else flaggedCells + key
                                                evaluation = null
                                            },
                                            onFixChange = {
                                                fixesByCell[rIdx to cIdx] = it
                                                evaluation = null
                                            },
                                            onRearrangeTap = { handleRearrangeTap(rIdx, cIdx) }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = tokens.border.copy(alpha = 0.6f))
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        displayRows.forEachIndexed { rIdx, rowCells ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = tokens.background,
                                border = BorderStroke(1.dp, tokens.border)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rowCells.forEachIndexed { cIdx, cellText ->
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                payload.headers.getOrNull(cIdx).orEmpty(),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.accent
                                            )
                                            DiffCellContent(
                                                rowIndex = rIdx,
                                                colIndex = cIdx,
                                                cellText = cellText,
                                                special = specialMap[rIdx to cIdx],
                                                isFillMode = isFillMode,
                                                isSpotWrongMode = isSpotWrongMode,
                                                isRearrangeMode = isRearrangeMode,
                                                requireFix = payload.requireFix,
                                                placeholder = payload.placeholder,
                                                fillAnswers = fillAnswers,
                                                activeSlotKey = activeSlotKey,
                                                isFlagged = (rIdx to cIdx) in flaggedCells,
                                                fixValue = fixesByCell[rIdx to cIdx].orEmpty(),
                                                isSwapSelected = swapSource == (rIdx to cIdx),
                                                evaluation = evaluation,
                                                onFocusSlot = { activeSlotKey = it },
                                                onFillChange = { key, value ->
                                                    fillAnswers[key] = value
                                                    evaluation = null
                                                },
                                                onToggleFlag = {
                                                    if (!DiffEvaluator.isInteractiveColumn(cIdx)) return@DiffCellContent
                                                    selectedNoError = false
                                                    val key = rIdx to cIdx
                                                    flaggedCells = if (key in flaggedCells) flaggedCells - key else flaggedCells + key
                                                    evaluation = null
                                                },
                                                onFixChange = {
                                                    fixesByCell[rIdx to cIdx] = it
                                                    evaluation = null
                                                },
                                                onRearrangeTap = { handleRearrangeTap(rIdx, cIdx) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isSpotWrongMode && payload.allowNoError) {
                    FilterChip(
                        selected = selectedNoError,
                        onClick = {
                            selectedNoError = !selectedNoError
                            if (selectedNoError) flaggedCells = emptySet()
                            evaluation = null
                        },
                        label = { Text("No Error in Table") }
                    )
                }

                if (isFillMode || isSpotWrongMode || isRearrangeMode) {
                    Button(
                        onClick = {
                            val eval = when {
                                isFillMode -> DiffEvaluator.evaluateFill(payload, fillAnswers.toMap())
                                isSpotWrongMode -> DiffEvaluator.evaluateError(
                                    payload = payload,
                                    flaggedCells = flaggedCells,
                                    selectedNoError = selectedNoError,
                                    fixesByCell = fixesByCell.toMap()
                                )
                                else -> DiffEvaluator.evaluateRearrange(payload, rearrRows.toList())
                            }
                            checkAttempts++
                            if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                            evaluation = eval
                            onRecordOutcome(
                                baseTelemetryRecord(slide, question, "diff").copy(
                                    checkAttempts = checkAttempts,
                                    firstTryCorrect = firstTryCorrect,
                                    isCorrect = eval.isCorrect,
                                    subItemResults = eval.subItemResults
                                )
                            )
                        }
                    ) {
                        Text(if (evaluation == null) "Check Answer" else "Check Again")
                    }

                    evaluation?.let { eval ->
                        FeedbackAndExplanationCard(
                            isCorrect = eval.isCorrect,
                            headline = if (eval.isCorrect) "All cells correct!" else "${eval.subItemResults.count { it.passed }}/${eval.subItemResults.size} cells passed.",
                            explanation = payload.explanation ?: question.explanation
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffCellContent(
    rowIndex: Int,
    colIndex: Int,
    cellText: String,
    special: DiffSpecialCellPayload?,
    isFillMode: Boolean,
    isSpotWrongMode: Boolean,
    isRearrangeMode: Boolean,
    requireFix: Boolean,
    placeholder: String?,
    fillAnswers: Map<DiffSlotKey, String>,
    activeSlotKey: DiffSlotKey?,
    isFlagged: Boolean,
    fixValue: String,
    isSwapSelected: Boolean,
    evaluation: Tier2Evaluation?,
    onFocusSlot: (DiffSlotKey) -> Unit,
    onFillChange: (DiffSlotKey, String) -> Unit,
    onToggleFlag: () -> Unit,
    onFixChange: (String) -> Unit,
    onRearrangeTap: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val interactive = DiffEvaluator.isInteractiveColumn(colIndex)

    when {
        isFillMode && special?.isBlank == true -> {
            val slots = remember(special) { DiffEvaluator.blankSlotsForCell(special) }
            val maskedText = remember(cellText) { FillBlankPromptFormatter.formatPrompt(cellText) }
            val hasSurroundingProse = remember(cellText) {
                val spans = FillBlankPromptFormatter.findSpans(cellText)
                if (spans.isEmpty()) false else {
                    val stripped = buildString {
                        var p = 0
                        for (sp in spans) {
                            append(cellText, p, sp.openIndex)
                            p = sp.closeIndex + 2
                        }
                        if (p < cellText.length) append(cellText, p, cellText.length)
                    }.trim()
                    stripped.isNotEmpty()
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasSurroundingProse) {
                    MeloberryMarkdownText(
                        markdown = maskedText,
                        baseStyle = MaterialTheme.typography.bodyMedium,
                        textColor = tokens.text
                    )
                }
                slots.forEach { slot ->
                    val slotKey = DiffSlotKey(rowIndex, colIndex, slot.index)
                    val slotRes = evaluation?.subItemResults?.firstOrNull {
                        it.subItemId == "cell_${rowIndex}_${colIndex}_${slot.index}"
                    }
                    OutlinedTextField(
                        value = fillAnswers[slotKey].orEmpty(),
                        onValueChange = { onFillChange(slotKey, it) },
                        singleLine = true,
                        label = if (slots.size > 1) { { Text("Blank ${slot.index}") } } else null,
                        placeholder = { Text(placeholder?.takeIf { it.isNotBlank() } ?: "Fill...") },
                        isError = slotRes?.passed == false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) onFocusSlot(slotKey) }
                    )
                    if (activeSlotKey == slotKey && evaluation == null && slots.size > 1) {
                        Text("Active blank #${slot.index}", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    }
                    if (slotRes?.passed == false && slot.answers.isNotEmpty()) {
                        Text(
                            text = "Answer: ${slot.answers.first()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.bad
                        )
                    }
                }
            }
        }
        isSpotWrongMode && interactive -> {
            val cellRes = evaluation?.subItemResults?.firstOrNull { it.subItemId == "cell_${rowIndex}_${colIndex}" }
            val displayText = special?.wrongText?.takeIf { it.isNotBlank() } ?: cellText
            val border = when {
                cellRes?.passed == true -> tokens.ok
                cellRes?.passed == false -> tokens.bad
                isFlagged -> tokens.warn
                else -> tokens.border
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isFlagged) tokens.warn.copy(alpha = 0.16f) else tokens.surface,
                    border = BorderStroke(1.dp, border),
                    onClick = onToggleFlag
                ) {
                    Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        MeloberryMarkdownText(
                            markdown = displayText,
                            baseStyle = MaterialTheme.typography.bodyMedium,
                            textColor = tokens.text
                        )
                    }
                }
                if (requireFix && isFlagged) {
                    OutlinedTextField(
                        value = fixValue,
                        onValueChange = onFixChange,
                        singleLine = true,
                        placeholder = { Text("Type correction...") },
                        isError = cellRes?.passed == false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (evaluation != null && special?.isError == true && !special.corrections.isNullOrEmpty()) {
                    Text(
                        text = "→ ${special.corrections.first()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.ok
                    )
                }
            }
        }
        isRearrangeMode && interactive -> {
            val cellRes = evaluation?.subItemResults?.firstOrNull { it.subItemId == "cell_${rowIndex}_${colIndex}" }
            val border = when {
                cellRes?.passed == true -> tokens.ok
                cellRes?.passed == false -> tokens.bad
                isSwapSelected -> tokens.select
                else -> tokens.border
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSwapSelected) tokens.selectSoft else tokens.surface,
                border = BorderStroke(if (isSwapSelected) 2.dp else 1.dp, border),
                onClick = onRearrangeTap
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("↔", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                    MeloberryMarkdownText(
                        markdown = cellText,
                        baseStyle = MaterialTheme.typography.bodyMedium,
                        textColor = tokens.text
                    )
                }
            }
        }
        else -> {
            MeloberryMarkdownText(
                markdown = cellText,
                baseStyle = MaterialTheme.typography.bodyMedium,
                textColor = tokens.text
            )
        }
    }
}
