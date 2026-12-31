package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.SpotErrorEvaluation
import com.meloberry.android.domain.logic.SpotErrorEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpotErrorQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseSpotError(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Spot-the-Error payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val candidateSegments = remember(payload.segments) {
            payload.segments.filter { (it.isCandidate || it.isError) && it.spanIndex != null }
        }
        val assembledStatement = remember(payload.segments, payload.text) {
            if (payload.segments.isNotEmpty()) {
                payload.segments.joinToString(separator = "") { seg ->
                    if (seg.isCandidate || seg.isError) "**${seg.text}**" else seg.text
                }
            } else {
                payload.text
            }
        }

        var selectedSpans by remember(question.id) { mutableStateOf(setOf<Int>()) }
        var selectedNoError by remember(question.id) { mutableStateOf(false) }
        val fixesBySpan = remember(question.id) { mutableStateMapOf<Int, String>() }
        var evaluation by remember(question.id) { mutableStateOf<SpotErrorEvaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Spot the Error")
            QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = tokens.background,
                border = BorderStroke(1.dp, tokens.border)
            ) {
                MeloberryMarkdownText(
                    markdown = assembledStatement,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Text(
                "Tap all erroneous phrase(s) below${if (payload.allowNoError) " or choose No Error" else ""}:",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                candidateSegments.forEach { seg ->
                    val spanIdx = seg.spanIndex ?: return@forEach
                    val isSelected = !selectedNoError && spanIdx in selectedSpans
                    val eval = evaluation
                    val borderColor = when {
                        eval == null -> if (isSelected) tokens.select else tokens.border
                        seg.isError && isSelected && (eval.fixMatchedBySpan[spanIdx] != false) -> tokens.ok
                        seg.isError && !isSelected -> tokens.warn
                        isSelected -> tokens.bad
                        else -> tokens.border
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedNoError = false
                            selectedSpans = if (spanIdx in selectedSpans) {
                                selectedSpans - spanIdx
                            } else {
                                selectedSpans + spanIdx
                            }
                        },
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = borderColor,
                            selectedBorderColor = borderColor
                        ),
                        label = { Text(seg.text) }
                    )
                }
                if (payload.allowNoError) {
                    FilterChip(
                        selected = selectedNoError,
                        onClick = {
                            selectedNoError = !selectedNoError
                            if (selectedNoError) selectedSpans = emptySet()
                        },
                        label = { Text("No Error") }
                    )
                }
            }

            if (payload.requireFix && !selectedNoError && selectedSpans.isNotEmpty()) {
                val orderedSelected = selectedSpans.sorted()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    orderedSelected.forEach { spanIdx ->
                        val seg = candidateSegments.firstOrNull { it.spanIndex == spanIdx }
                        val fixFailed = evaluation != null && evaluation?.fixMatchedBySpan?.get(spanIdx) == false
                        OutlinedTextField(
                            value = fixesBySpan[spanIdx].orEmpty(),
                            onValueChange = { fixesBySpan[spanIdx] = it },
                            label = { Text("Correction for \"${seg?.text ?: "#$spanIdx"}\"") },
                            placeholder = { Text("Type the corrected wording...") },
                            singleLine = true,
                            isError = fixFailed,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val eval = SpotErrorEvaluator.evaluate(
                        payload = payload,
                        selectedSpans = selectedSpans,
                        selectedNoError = selectedNoError,
                        fixesBySpan = fixesBySpan.toMap()
                    )
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "spot-error").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect,
                            subItemResults = eval.subItemResults
                        )
                    )
                },
                enabled = selectedNoError || selectedSpans.isNotEmpty()
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

            evaluation?.let { eval ->
                val errorSummary = candidateSegments
                    .filter { it.isError }
                    .joinToString("; ") { seg ->
                        val fix = seg.corrections?.takeIf { it.isNotEmpty() }?.joinToString(" / ")
                        if (fix != null) "\"${seg.text}\" → $fix" else "\"${seg.text}\""
                    }
                val headline = when {
                    eval.isCorrect -> "Correct!"
                    payload.noError -> "There is no error in this statement."
                    errorSummary.isNotBlank() -> "Corrections: $errorSummary"
                    else -> "Try inspecting the highlighted phrases again."
                }
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = headline,
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}
