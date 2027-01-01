package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.FillBlankEvaluation
import com.meloberry.android.domain.logic.FillBlankEvaluator
import com.meloberry.android.domain.logic.FillBlankPromptFormatter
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
fun FillBlankQuestionView(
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
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseFillBlank(it) }.getOrNull() }
    }

    if (payload == null) {
        MbyStudyCard(typeLabel = "Fill in the Blank", modifier = modifier) {
            Text("Fill-in-the-blank payload missing.", color = tokens.muted)
        }
        return
    }

    val maskedPrompt = remember(payload.text) {
        FillBlankPromptFormatter.formatPrompt(payload.text)
    }
    val answers = remember(question.id) { mutableStateMapOf<Int, String>() }
    var evaluation by remember(question.id) { mutableStateOf<FillBlankEvaluation?>(null) }
    var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
    var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

    MbyStudyCard(
        typeLabel = "Fill in the Blank",
        modifier = modifier,
        trailingEdgeContent = evaluation?.let { eval ->
            {
                MbyPill(
                    text = if (eval.isCorrect) "Correct" else "Review",
                    tone = if (eval.isCorrect) MbyPillTone.Ok else MbyPillTone.Bad
                )
            }
        }
    ) {
        QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)
        MeloberryMarkdownText(
            markdown = maskedPrompt,
            baseStyle = textStyles.promptHeading
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            payload.blanks.sortedBy { it.index }.forEach { slot ->
                val slotResult = evaluation?.subItemResults?.firstOrNull { it.subItemId == "blank_${slot.index}" }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MbyTextField(
                        value = answers[slot.index].orEmpty(),
                        onValueChange = { answers[slot.index] = it },
                        label = "Blank ${slot.index}",
                        placeholder = payload.placeholder?.takeIf { it.isNotBlank() } ?: "Type your answer...",
                        modifier = Modifier.fillMaxWidth()
                    )
                    slotResult?.let { sr ->
                        MbyPill(
                            text = if (sr.passed) "Correct" else "Accepted: ${slot.answers.joinToString(" / ")}",
                            tone = if (sr.passed) MbyPillTone.Ok else MbyPillTone.Bad
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MbyButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                variant = MbyButtonVariant.Primary,
                enabled = payload.blanks.isNotEmpty()
            ) {
                Text(
                    if (evaluation == null) "Check Answer" else "Check Again",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            if (evaluation != null) {
                MbyButton(
                    onClick = {
                        answers.clear()
                        evaluation = null
                    },
                    variant = MbyButtonVariant.Secondary
                ) {
                    Text("Retry", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        AnimatedVisibility(
            visible = evaluation != null,
            enter = fadeIn(MeloberryMotion.standardTween()) + expandVertically(MeloberryMotion.revealTween())
        ) {
            evaluation?.let { eval ->
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = if (eval.isCorrect) {
                        "All blanks correct!"
                    } else {
                        "${eval.subItemResults.count { it.passed }}/${eval.subItemResults.size} blanks matched."
                    },
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}
