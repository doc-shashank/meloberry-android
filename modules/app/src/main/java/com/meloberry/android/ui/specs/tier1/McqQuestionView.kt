package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.domain.logic.McqEvaluation
import com.meloberry.android.domain.logic.McqEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun McqQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val options = remember(question.id, question.options, question.shuffleOptions) {
        val sorted = question.options.sortedBy { it.index }
        if (question.shuffleOptions) sorted.shuffled() else sorted
    }
    var selected by remember(question.id) { mutableStateOf(setOf<Int>()) }
    var evaluation by remember(question.id) { mutableStateOf<McqEvaluation?>(null) }
    var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
    var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                QuestionKindBadge(if (question.isMultiCorrect) "Multi-Select MCQ" else "Multiple Choice")
            }

            if (!question.promptText.isNullOrBlank()) {
                MeloberryMarkdownText(markdown = question.promptText)
            }
            QuestionPromptImage(resolvedAssetPaths, question.promptImagePath)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { option ->
                    val isSelected = option.index in selected
                    val checked = evaluation != null
                    val borderColor = when {
                        checked && option.isCorrect -> tokens.ok
                        checked && isSelected && !option.isCorrect -> tokens.bad
                        isSelected -> tokens.select
                        else -> tokens.border
                    }
                    val bgColor = when {
                        checked && option.isCorrect -> tokens.ok.copy(alpha = if (tokens.isDark) 0.16f else 0.08f)
                        checked && isSelected && !option.isCorrect -> tokens.bad.copy(alpha = if (tokens.isDark) 0.16f else 0.08f)
                        isSelected -> tokens.selectSoft
                        else -> tokens.background
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (question.isMultiCorrect) {
                                    if (isSelected) selected - option.index else selected + option.index
                                } else {
                                    if (isSelected) emptySet() else setOf(option.index)
                                }
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = bgColor,
                        border = BorderStroke(1.dp, borderColor)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (question.isMultiCorrect) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = {
                                        selected = if (it) selected + option.index else selected - option.index
                                    }
                                )
                            } else {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selected = if (isSelected) emptySet() else setOf(option.index) }
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                if (checked && !option.explanation.isNullOrBlank()) {
                                    MeloberryMarkdownText(
                                        markdown = option.explanation,
                                        baseStyle = MaterialTheme.typography.bodySmall.copy(color = tokens.muted)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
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
                enabled = selected.isNotEmpty()
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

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
