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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.DiffSpecialCellPayload
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.DiffEvaluator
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
        val isErrorMode = mode == "error" || mode == "spot-error" || mode == "spoterror"
        val isFillMode = mode == "fill"

        val specialMap = remember(payload.specialCells) {
            payload.specialCells.associateBy { it.rowIndex to it.colIndex }
        }
        val fillAnswers = remember(question.id) { mutableStateMapOf<Pair<Int, Int>, String>() }
        var flaggedCells by remember(question.id) { mutableStateOf(setOf<Pair<Int, Int>>()) }
        var selectedNoError by remember(question.id) { mutableStateOf(false) }
        var evaluation by remember(question.id) { mutableStateOf<Tier2Evaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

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
                            isErrorMode -> "Diff · Spot Error"
                            isFillMode -> "Diff · Fill Table"
                            else -> "Comparison"
                        }
                    )
                    FilterChip(
                        selected = useSplitTable,
                        onClick = { useSplitTable = !useSplitTable },
                        label = { Text(if (useSplitTable) "Table View" else "Card View") }
                    )
                }

                if (!payload.title.isNullOrBlank()) {
                    Text(payload.title, style = MaterialTheme.typography.titleMedium, color = tokens.text)
                }

                if (isFillMode && payload.bank) {
                    val bankTerms = remember(payload.specialCells) {
                        payload.specialCells
                            .filter { it.isBlank }
                            .mapNotNull { it.blankAnswers?.firstOrNull() }
                            .distinct()
                            .sorted()
                    }
                    if (bankTerms.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            bankTerms.forEach { term ->
                                Surface(color = tokens.accentSoft, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        term,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.accent
                                    )
                                }
                            }
                        }
                    }
                }

                if (useSplitTable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Row(modifier = Modifier.background(tokens.accentSoft, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))) {
                            payload.headers.forEach { h ->
                                Box(modifier = Modifier.widthIn(min = 120.dp, max = 220.dp).padding(10.dp)) {
                                    Text(h, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.accent)
                                }
                            }
                        }
                        payload.rows.forEachIndexed { rIdx, rowCells ->
                            Row {
                                rowCells.forEachIndexed { cIdx, cellText ->
                                    Box(modifier = Modifier.widthIn(min = 120.dp, max = 220.dp).padding(8.dp)) {
                                        DiffCellContent(
                                            rowIndex = rIdx,
                                            colIndex = cIdx,
                                            cellText = cellText,
                                            special = specialMap[rIdx to cIdx],
                                            isFillMode = isFillMode,
                                            isErrorMode = isErrorMode,
                                            fillValue = fillAnswers[rIdx to cIdx].orEmpty(),
                                            isFlagged = (rIdx to cIdx) in flaggedCells,
                                            evaluation = evaluation,
                                            onFillChange = { fillAnswers[rIdx to cIdx] = it },
                                            onToggleFlag = {
                                                selectedNoError = false
                                                val key = rIdx to cIdx
                                                flaggedCells = if (key in flaggedCells) flaggedCells - key else flaggedCells + key
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = tokens.border.copy(alpha = 0.6f))
                        }
                    }
                } else {
                    // Unified stacked cards for narrow phone screens.
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        payload.rows.forEachIndexed { rIdx, rowCells ->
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
                                                isErrorMode = isErrorMode,
                                                fillValue = fillAnswers[rIdx to cIdx].orEmpty(),
                                                isFlagged = (rIdx to cIdx) in flaggedCells,
                                                evaluation = evaluation,
                                                onFillChange = { fillAnswers[rIdx to cIdx] = it },
                                                onToggleFlag = {
                                                    selectedNoError = false
                                                    val key = rIdx to cIdx
                                                    flaggedCells = if (key in flaggedCells) flaggedCells - key else flaggedCells + key
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isErrorMode && payload.allowNoError) {
                    FilterChip(
                        selected = selectedNoError,
                        onClick = {
                            selectedNoError = !selectedNoError
                            if (selectedNoError) flaggedCells = emptySet()
                        },
                        label = { Text("No Error in Table") }
                    )
                }

                if (isFillMode || isErrorMode) {
                    Button(
                        onClick = {
                            val eval = if (isFillMode) {
                                DiffEvaluator.evaluateFill(payload, fillAnswers.toMap())
                            } else {
                                DiffEvaluator.evaluateError(payload, flaggedCells, selectedNoError)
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
    isErrorMode: Boolean,
    fillValue: String,
    isFlagged: Boolean,
    evaluation: Tier2Evaluation?,
    onFillChange: (String) -> Unit,
    onToggleFlag: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val cellRes = evaluation?.subItemResults?.firstOrNull { it.subItemId == "cell_${rowIndex}_${colIndex}" }

    when {
        isFillMode && special?.isBlank == true -> {
            OutlinedTextField(
                value = fillValue,
                onValueChange = onFillChange,
                singleLine = true,
                placeholder = { Text("Fill...") },
                isError = cellRes?.passed == false,
                modifier = Modifier.fillMaxWidth()
            )
        }
        isErrorMode -> {
            val border = when {
                cellRes?.passed == true -> tokens.ok
                cellRes?.passed == false -> tokens.bad
                isFlagged -> tokens.warn
                else -> tokens.border
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isFlagged) tokens.warn.copy(alpha = 0.16f) else tokens.surface,
                border = BorderStroke(1.dp, border),
                onClick = onToggleFlag
            ) {
                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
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
