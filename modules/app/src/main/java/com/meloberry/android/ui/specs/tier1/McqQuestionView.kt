package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.domain.logic.McqEvaluation
import com.meloberry.android.domain.logic.McqEvaluator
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
fun McqQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val haptic = LocalHapticFeedback.current

    val options = remember(question.id, question.options, question.shuffleOptions) {
        val sorted = question.options.sortedBy { it.index }
        if (question.shuffleOptions) sorted.shuffled() else sorted
    }
    var selected by remember(question.id) { mutableStateOf(setOf<Int>()) }
    var evaluation by remember(question.id) { mutableStateOf<McqEvaluation?>(null) }
    var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
    var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

    MbyStudyCard(
        typeLabel = if (question.isMultiCorrect) "Multi-Select MCQ" else "Multiple Choice",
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
        if (!question.promptText.isNullOrBlank()) {
            MeloberryMarkdownText(
                markdown = question.promptText,
                baseStyle = textStyles.promptHeading
            )
        }
        QuestionPromptImage(resolvedAssetPaths, question.promptImagePath)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEachIndexed { displayIdx, option ->
                val isSelected = option.index in selected
                val checked = evaluation != null
                val borderColor = when {
                    checked && option.isCorrect -> tokens.ok
                    checked && isSelected && !option.isCorrect -> tokens.bad
                    isSelected -> tokens.select
                    else -> tokens.border
                }
                val bgColor = when {
                    checked && option.isCorrect -> tokens.okSoft
                    checked && isSelected && !option.isCorrect -> tokens.badSoft
                    isSelected -> tokens.selectSoft
                    else -> Color.Transparent
                }
                val badgeBg = when {
                    checked && option.isCorrect -> tokens.ok
                    checked && isSelected && !option.isCorrect -> tokens.bad
                    isSelected -> tokens.select
                    else -> tokens.background
                }
                val badgeFg = when {
                    (checked && (option.isCorrect || isSelected)) || isSelected -> Color.White
                    else -> tokens.muted
                }
                val letter = ('A' + (displayIdx % 26)).toString()

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            selected = if (question.isMultiCorrect) {
                                if (isSelected) selected - option.index else selected + option.index
                            } else {
                                if (isSelected) emptySet() else setOf(option.index)
                            }
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    border = BorderStroke(2.dp, borderColor)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Sleek letter / check badge replacing chunky RadioButton/Checkbox
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(if (question.isMultiCorrect) 7.dp else 999.dp))
                                    .background(badgeBg)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected || (checked && option.isCorrect)) badgeBg else tokens.border,
                                        shape = RoundedCornerShape(if (question.isMultiCorrect) 7.dp else 999.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (question.isMultiCorrect && isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else {
                                    Text(
                                        text = letter,
                                        style = textStyles.tabularBadge,
                                        color = badgeFg
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!option.text.isNullOrBlank()) {
                                    MeloberryMarkdownText(
                                        markdown = option.text,
                                        baseStyle = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                val optFile = remember(resolvedAssetPaths, option.imagePath) {
                                    lookupResolvedAssetFile(resolvedAssetPaths, option.imagePath)
                                }
                                if (optFile != null) {
                                    AsyncImage(
                                        model = optFile,
                                        contentDescription = option.text ?: "Option ${option.index + 1}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 180.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }

                        // Dashed top-border per-option explanation matching choice-grid.css
                        AnimatedVisibility(
                            visible = checked && !option.explanation.isNullOrBlank(),
                            enter = fadeIn(MeloberryMotion.standardTween()) + expandVertically(MeloberryMotion.revealTween())
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val dashColor = tokens.border
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                ) {
                                    drawLine(
                                        color = dashColor,
                                        start = Offset(0f, 0f),
                                        end = Offset(size.width, 0f),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                    )
                                }
                                MeloberryMarkdownText(
                                    markdown = option.explanation.orEmpty(),
                                    baseStyle = MaterialTheme.typography.bodySmall,
                                    textColor = tokens.muted
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MbyButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val eval = McqEvaluator.evaluate(options, selected, question.isMultiCorrect)
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "mcq").copy(
                            checkAttempts = checkAttempts,
                            selectedOptionIndices = selected.sorted(),
                            correctOptionIndices = eval.correctOptionIndices,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect,
                            selectedDistractors = eval.selectedDistractors.ifEmpty { null }
                        )
                    )
                },
                variant = MbyButtonVariant.Primary,
                enabled = selected.isNotEmpty()
            ) {
                Text(
                    if (evaluation == null) "Check Answer" else "Check Again",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (evaluation != null) {
                MbyButton(
                    onClick = {
                        selected = emptySet()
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
                    headline = if (eval.isCorrect) "Correct!" else "Not quite — review the highlighted answer.",
                    explanation = question.explanation
                )
            }
        }
    }
}
