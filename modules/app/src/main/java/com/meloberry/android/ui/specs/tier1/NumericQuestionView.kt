package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.NumericEvaluation
import com.meloberry.android.domain.logic.NumericEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyPill
import com.meloberry.android.ui.components.MbyPillTone
import com.meloberry.android.ui.components.MbyStudyCard
import com.meloberry.android.ui.components.MbyTextField
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion

@Composable
fun NumericQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val haptic = LocalHapticFeedback.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseNumeric(it) }.getOrNull() }
    }

    if (payload == null) {
        MbyStudyCard(typeLabel = "Numeric", modifier = modifier) {
            Text("Numeric question payload missing.", color = tokens.muted)
        }
        return
    }

    var rawInput by remember(question.id) { mutableStateOf("") }
    var evaluation by remember(question.id) { mutableStateOf<NumericEvaluation?>(null) }
    var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
    var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

    MbyStudyCard(
        typeLabel = "Numeric",
        modifier = modifier,
        trailingEdgeContent = evaluation?.takeIf { it.isValidNumber }?.let { eval ->
            {
                MbyPill(
                    text = if (eval.isCorrect) "Correct" else "Review",
                    tone = if (eval.isCorrect) MbyPillTone.Ok else MbyPillTone.Bad
                )
            }
        }
    ) {
        val imageBelow = payload.imagePosition.equals("below", ignoreCase = true)
        if (!imageBelow) {
            QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)
        }
        MeloberryMarkdownText(
            markdown = payload.prompt.ifBlank { question.promptText.orEmpty() },
            baseStyle = textStyles.promptHeading
        )
        if (imageBelow) {
            QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)
        }

        MbyTextField(
            value = rawInput,
            onValueChange = { rawInput = it },
            label = "Enter value",
            placeholder = payload.placeholder ?: "0",
            trailingIcon = payload.unit?.takeIf { it.isNotBlank() }?.let { unit ->
                {
                    Text(
                        text = unit,
                        style = textStyles.tabularBadge,
                        color = tokens.muted
                    )
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )

        if (evaluation?.isValidNumber == false) {
            Text("Please enter a valid number.", color = tokens.bad, style = MaterialTheme.typography.labelMedium)
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MbyButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val eval = NumericEvaluator.evaluate(payload, rawInput)
                    evaluation = eval
                    if (!eval.isValidNumber) return@MbyButton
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
                variant = MbyButtonVariant.Primary,
                enabled = rawInput.isNotBlank()
            ) {
                Text(
                    if (evaluation == null) "Check Answer" else "Check Again",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            if (evaluation != null) {
                MbyButton(
                    onClick = {
                        rawInput = ""
                        evaluation = null
                    },
                    variant = MbyButtonVariant.Secondary
                ) {
                    Text("Retry", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        AnimatedVisibility(
            visible = evaluation?.isValidNumber == true,
            enter = fadeIn(MeloberryMotion.standardTween()) + expandVertically(MeloberryMotion.revealTween())
        ) {
            evaluation?.takeIf { it.isValidNumber }?.let { eval ->
                val tolText = if (payload.tolerance > 0.0) {
                    val unit = if (payload.toleranceMode.equals("percent", ignoreCase = true)) "%" else " ${payload.unit.orEmpty()}"
                    " (±${payload.tolerance}$unit)"
                } else {
                    ""
                }
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = if (eval.isCorrect) {
                        "Correct!"
                    } else {
                        "Expected ${payload.answer}${payload.unit?.let { " $it" }.orEmpty()}$tolText"
                    },
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}
