package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.AssertionReasonEvaluation
import com.meloberry.android.domain.logic.AssertionReasonEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyPill
import com.meloberry.android.ui.components.MbyPillTone
import com.meloberry.android.ui.components.MbyStudyCard
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion

@Composable
fun AssertionReasonQuestionView(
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
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseAssertionReason(it) }.getOrNull() }
    }

    if (payload == null) {
        MbyStudyCard(typeLabel = "Assertion & Reason", modifier = modifier) {
            Text("Assertion-Reason payload missing.", color = tokens.muted)
        }
        return
    }

    val choices = remember(payload.scheme, payload.customOptions) {
        AssertionReasonEvaluator.choicesForPayload(payload)
    }
    var selectedCode by remember(question.id) { mutableStateOf<String?>(null) }
    var evaluation by remember(question.id) { mutableStateOf<AssertionReasonEvaluation?>(null) }
    var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
    var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

    MbyStudyCard(
        typeLabel = "Assertion & Reason",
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

        // Statement boxes with 4dp left bars
        StatementBox(label = "ASSERTION (A)", accent = tokens.accent, markdown = payload.assertion)
        StatementBox(label = "REASON (R)", accent = tokens.select, markdown = payload.reason)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEachIndexed { idx, choice ->
                val isSelected = selectedCode.equals(choice.code, ignoreCase = true)
                val checked = evaluation != null
                val isExpected = evaluation?.expectedCode.equals(choice.code, ignoreCase = true)
                val border = when {
                    checked && isExpected -> tokens.ok
                    checked && isSelected && !isExpected -> tokens.bad
                    isSelected -> tokens.select
                    else -> tokens.border
                }
                val bg = when {
                    checked && isExpected -> tokens.okSoft
                    checked && isSelected && !isExpected -> tokens.badSoft
                    isSelected -> tokens.selectSoft
                    else -> Color.Transparent
                }
                val badgeBg = when {
                    checked && isExpected -> tokens.ok
                    checked && isSelected && !isExpected -> tokens.bad
                    isSelected -> tokens.select
                    else -> tokens.background
                }
                val badgeFg = if (isSelected || (checked && isExpected)) Color.White else tokens.muted
                val letter = ('A' + (idx % 26)).toString()

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { selectedCode = if (isSelected) null else choice.code },
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = BorderStroke(2.dp, border)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(badgeBg)
                                .border(1.dp, if (isSelected || (checked && isExpected)) badgeBg else tokens.border, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = letter, style = textStyles.tabularBadge, color = badgeFg)
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            MeloberryMarkdownText(
                                markdown = choice.label,
                                baseStyle = MaterialTheme.typography.bodyMedium,
                                textColor = tokens.text
                            )
                        }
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
                    val code = selectedCode ?: return@MbyButton
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val eval = AssertionReasonEvaluator.evaluate(payload, code)
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    val chosenIdx = choices.indexOfFirst { it.code.equals(code, ignoreCase = true) }
                    val expectedIdx = choices.indexOfFirst { it.code.equals(eval.expectedCode, ignoreCase = true) }
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "assertion-reason").copy(
                            checkAttempts = checkAttempts,
                            selectedOptionIndices = if (chosenIdx >= 0) listOf(chosenIdx) else null,
                            correctOptionIndices = if (expectedIdx >= 0) listOf(expectedIdx) else null,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect
                        )
                    )
                },
                variant = MbyButtonVariant.Primary,
                enabled = selectedCode != null
            ) {
                Text(
                    if (evaluation == null) "Check Answer" else "Check Again",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            if (evaluation != null) {
                MbyButton(
                    onClick = {
                        selectedCode = null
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
                val expectedChoice = choices.firstOrNull { it.code.equals(eval.expectedCode, ignoreCase = true) }
                val headline = if (eval.isCorrect) {
                    "Correct!"
                } else if (expectedChoice != null) {
                    "Correct option: ${expectedChoice.label}"
                } else {
                    "Incorrect — review the highlighted option."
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

@Composable
private fun StatementBox(label: String, accent: Color, markdown: String) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.background)
            .border(1.dp, tokens.border, shape)
            .drawBehind {
                drawLine(
                    color = accent,
                    start = Offset(2.dp.toPx(), 0f),
                    end = Offset(2.dp.toPx(), size.height),
                    strokeWidth = 4.dp.toPx()
                )
            }
            .padding(start = 16.dp, end = 12.dp, top = 11.dp, bottom = 11.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(text = label, style = textStyles.microHeader, color = accent)
            MeloberryMarkdownText(markdown = markdown)
        }
    }
}
