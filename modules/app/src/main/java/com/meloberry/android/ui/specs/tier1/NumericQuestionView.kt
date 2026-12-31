package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.NumericEvaluation
import com.meloberry.android.domain.logic.NumericEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun NumericQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseNumeric(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Numeric question payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        var rawInput by remember(question.id) { mutableStateOf("") }
        var evaluation by remember(question.id) { mutableStateOf<NumericEvaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Numeric")
            val imageBelow = payload.imagePosition.equals("below", ignoreCase = true)
            if (!imageBelow) {
                QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)
            }
            MeloberryMarkdownText(markdown = payload.prompt.ifBlank { question.promptText.orEmpty() })
            if (imageBelow) {
                QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)
            }

            OutlinedTextField(
                value = rawInput,
                onValueChange = { rawInput = it },
                label = { Text("Enter value") },
                placeholder = payload.placeholder?.let { { Text(it) } },
                suffix = payload.unit?.takeIf { it.isNotBlank() }?.let { { Text(it, color = tokens.muted) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                isError = evaluation != null && !evaluation!!.isValidNumber
            )

            if (evaluation?.isValidNumber == false) {
                Text("Please enter a valid number.", color = tokens.bad, style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = {
                    val eval = NumericEvaluator.evaluate(payload, rawInput)
                    evaluation = eval
                    if (!eval.isValidNumber) return@Button
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "numeric").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect
                        )
                    )
                },
                enabled = rawInput.isNotBlank()
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

            evaluation?.takeIf { it.isValidNumber }?.let { eval ->
                val tolText = if (payload.tolerance > 0.0) {
                    val unit = if (payload.toleranceMode.equals("percent", ignoreCase = true)) "%" else " ${payload.unit.orEmpty()}"
                    " (±${payload.tolerance}$unit)"
                } else {
                    ""
                }
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = if (eval.isCorrect) "Correct!" else "Expected ${payload.answer}${payload.unit?.let { " $it" }.orEmpty()}$tolText",
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}
