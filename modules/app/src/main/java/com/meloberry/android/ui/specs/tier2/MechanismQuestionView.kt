package com.meloberry.android.ui.specs.tier2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.MechanismEvaluator
import com.meloberry.android.domain.logic.Tier2Evaluation
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.specs.tier1.FeedbackAndExplanationCard
import com.meloberry.android.ui.specs.tier1.QuestionKindBadge
import com.meloberry.android.ui.specs.tier1.QuestionPromptImage
import com.meloberry.android.ui.specs.tier1.baseTelemetryRecord
import com.meloberry.android.ui.theme.LocalMeloberryColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MechanismQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseMechanism(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Mechanism payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val orderedIds = remember(question.id) { mutableStateListOf<Int>() }
        val stepById = remember(payload.steps) { payload.steps.associateBy { it.stepId } }
        val targetCount = remember(payload.steps) { payload.steps.count { !it.isDistractor } }
        val pool = remember(question.id, payload.steps, payload.shuffleBank) {
            if (payload.shuffleBank) payload.steps.shuffled() else payload.steps
        }
        var evaluation by remember(question.id) { mutableStateOf<Tier2Evaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Mechanism Pathway")
            if (!payload.title.isNullOrBlank()) {
                MeloberryMarkdownText(
                    markdown = payload.title,
                    baseStyle = MaterialTheme.typography.titleMedium,
                    textColor = tokens.text
                )
            }
            QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)

            val seqLabel = if (payload.showTargetCount) {
                "Your sequence ($targetCount steps expected):"
            } else {
                "Your sequence:"
            }
            if (orderedIds.isNotEmpty() || payload.showTargetCount) {
                Text(seqLabel, style = MaterialTheme.typography.labelMedium, color = tokens.muted)
            }
            if (orderedIds.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    orderedIds.forEachIndexed { idx, stepId ->
                        val step = stepById[stepId] ?: return@forEachIndexed
                        val res = evaluation?.subItemResults?.firstOrNull { it.subItemId == "step_$stepId" }
                        val border = when (res?.passed) {
                            true -> tokens.ok
                            false -> tokens.bad
                            null -> tokens.border
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.background,
                            border = BorderStroke(1.dp, border)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${idx + 1}.",
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.accent,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    MeloberryMarkdownText(
                                        markdown = step.text,
                                        baseStyle = MaterialTheme.typography.bodyMedium,
                                        textColor = tokens.text
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            orderedIds.removeAt(idx)
                                            orderedIds.add(idx - 1, stepId)
                                            evaluation = null
                                        }
                                    },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < orderedIds.lastIndex) {
                                            orderedIds.removeAt(idx)
                                            orderedIds.add(idx + 1, stepId)
                                            evaluation = null
                                        }
                                    },
                                    enabled = idx < orderedIds.lastIndex
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                }
                                IconButton(
                                    onClick = {
                                        orderedIds.removeAt(idx)
                                        evaluation = null
                                    }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove step")
                                }
                            }
                        }
                    }
                }
            }

            val remaining = pool.filter { it.stepId !in orderedIds }
            if (remaining.isNotEmpty()) {
                Text("Tap steps to add to the pathway:", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    remaining.forEach { step ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.accentSoft,
                            border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.4f)),
                            onClick = {
                                orderedIds.add(step.stepId)
                                evaluation = null
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("+", style = MaterialTheme.typography.bodyMedium, color = tokens.accent)
                                MeloberryMarkdownText(
                                    markdown = step.text,
                                    baseStyle = MaterialTheme.typography.bodyMedium,
                                    textColor = tokens.text
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val eval = MechanismEvaluator.evaluate(payload, orderedIds.toList())
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "mechanism").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect,
                            subItemResults = eval.subItemResults,
                            selectedDistractors = eval.selectedDistractors.ifEmpty { null }
                        )
                    )
                },
                enabled = orderedIds.isNotEmpty()
            ) {
                Text(if (evaluation == null) "Check Sequence" else "Check Again")
            }

            evaluation?.let { eval ->
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = if (eval.isCorrect) "Pathway order is correct!" else "Review step order or remove distractor steps.",
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}
