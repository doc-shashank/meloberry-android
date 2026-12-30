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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

        var selectedSpan by remember(question.id) { mutableStateOf<Int?>(null) }
        var selectedNoError by remember(question.id) { mutableStateOf(false) }
        var fixText by remember(question.id) { mutableStateOf("") }
        var evaluation by remember(question.id) { mutableStateOf<SpotErrorEvaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Spot the Error")
            MeloberryMarkdownText(markdown = payload.text)
            QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)

            Text(
                "Tap the erroneous phrase below${if (payload.allowNoError) " or choose No Error" else ""}:",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                payload.segments.filter { it.isCandidate || it.isError }.forEach { seg ->
                    val isSelected = !selectedNoError && selectedSpan == seg.spanIndex
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedNoError = false
                            selectedSpan = seg.spanIndex
                        },
                        label = { Text(seg.text) }
                    )
                }
                if (payload.allowNoError) {
                    FilterChip(
                        selected = selectedNoError,
                        onClick = {
                            selectedNoError = true
                            selectedSpan = null
                        },
                        label = { Text("No Error") }
                    )
                }
            }

            if (payload.requireFix && !selectedNoError && selectedSpan != null) {
                OutlinedTextField(
                    value = fixText,
                    onValueChange = { fixText = it },
                    label = { Text("Enter correction") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    val eval = SpotErrorEvaluator.evaluate(payload, selectedSpan, selectedNoError, fixText)
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "spot-error").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect
                        )
                    )
                },
                enabled = selectedNoError || selectedSpan != null
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

            evaluation?.let { eval ->
                val errorSeg = payload.segments.firstOrNull { it.spanIndex == eval.errorSpanIndex }
                val headline = when {
                    eval.isCorrect -> "Correct!"
                    payload.noError -> "There is no error in this statement."
                    errorSeg != null && !errorSeg.corrections.isNullOrEmpty() ->
                        "Error: \"${errorSeg.text}\" → ${errorSeg.corrections.joinToString(" / ")}"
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
