package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.AssertionReasonEvaluation
import com.meloberry.android.domain.logic.AssertionReasonEvaluator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun AssertionReasonQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseAssertionReason(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Assertion-Reason payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val choices = remember(payload.scheme, payload.customOptions) {
            AssertionReasonEvaluator.choicesForPayload(payload)
        }
        var selectedCode by remember(question.id) { mutableStateOf<String?>(null) }
        var evaluation by remember(question.id) { mutableStateOf<AssertionReasonEvaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Assertion & Reason")
            QuestionPromptImage(resolvedAssetPaths, payload.imagePath ?: question.promptImagePath)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = tokens.background,
                border = BorderStroke(1.dp, tokens.border)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "ASSERTION (A)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.accent
                    )
                    MeloberryMarkdownText(markdown = payload.assertion)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = tokens.background,
                border = BorderStroke(1.dp, tokens.border)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "REASON (R)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.select
                    )
                    MeloberryMarkdownText(markdown = payload.reason)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { choice ->
                    val isSelected = selectedCode.equals(choice.code, ignoreCase = true)
                    val checked = evaluation != null
                    val isExpected = evaluation?.expectedCode.equals(choice.code, ignoreCase = true)
                    val border = when {
                        checked && isExpected -> tokens.ok
                        checked && isSelected && !isExpected -> tokens.bad
                        isSelected -> tokens.select
                        else -> tokens.border
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedCode = if (isSelected) null else choice.code },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) tokens.selectSoft else tokens.background,
                        border = BorderStroke(1.dp, border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedCode = if (isSelected) null else choice.code }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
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

            Button(
                onClick = {
                    val code = selectedCode ?: return@Button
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
                enabled = selectedCode != null
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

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
