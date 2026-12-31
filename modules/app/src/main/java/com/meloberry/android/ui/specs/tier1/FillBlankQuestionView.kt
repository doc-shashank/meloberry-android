package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.FillBlankEvaluation
import com.meloberry.android.domain.logic.FillBlankEvaluator
import com.meloberry.android.domain.logic.FillBlankPromptFormatter
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun FillBlankQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseFillBlank(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Fill-in-the-blank payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val maskedPrompt = remember(payload.text) {
            FillBlankPromptFormatter.formatPrompt(payload.text)
        }
        val answers = remember(question.id) { mutableStateMapOf<Int, String>() }
        var evaluation by remember(question.id) { mutableStateOf<FillBlankEvaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Fill in the Blank")
            QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)
            MeloberryMarkdownText(markdown = maskedPrompt)

            payload.blanks.sortedBy { it.index }.forEach { slot ->
                val slotResult = evaluation?.subItemResults?.firstOrNull { it.subItemId == "blank_${slot.index}" }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = answers[slot.index].orEmpty(),
                        onValueChange = { answers[slot.index] = it },
                        label = { Text("Blank ${slot.index}") },
                        placeholder = payload.placeholder?.takeIf { it.isNotBlank() }?.let { ph -> { Text(ph) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = slotResult?.passed == false
                    )
                    slotResult?.let { sr ->
                        val color = if (sr.passed) tokens.ok else tokens.bad
                        Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (sr.passed) "Correct" else "Accepted: ${slot.answers.joinToString(" / ")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val eval = FillBlankEvaluator.evaluate(payload, answers.toMap())
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "fill-blank").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect,
                            subItemResults = eval.subItemResults
                        )
                    )
                },
                enabled = payload.blanks.isNotEmpty()
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

            evaluation?.let { eval ->
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = if (eval.isCorrect) "All blanks correct!" else "${eval.subItemResults.count { it.passed }}/${eval.subItemResults.size} blanks matched.",
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}
