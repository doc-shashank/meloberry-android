package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.SpotErrorEvaluation
import com.meloberry.android.domain.logic.SpotErrorEvaluator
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
import com.meloberry.android.ui.theme.MeloberryMotion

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
    val haptic = LocalHapticFeedback.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseSpotError(it) }.getOrNull() }
    }

    if (payload == null) {
        MbyStudyCard(typeLabel = "Spot the Error", modifier = modifier) {
            Text("Spot-the-Error payload missing.", color = tokens.muted)
        }
        return
    }

    val candidateSegments = remember(payload.segments) {
        payload.segments.filter { (it.isCandidate || it.isError) && it.spanIndex != null }
    }
    val assembledStatement = remember(payload.segments, payload.text) {
        if (payload.segments.isNotEmpty()) {
            payload.segments.joinToString(separator = "") { seg ->
                if (seg.isCandidate || seg.isError) "**${seg.text}**" else seg.text
            }
        } else {
            payload.text
        }
    }

    var selectedSpans by remember(question.id) { mutableStateOf(setOf<Int>()) }
    var selectedNoError by remember(question.id) { mutableStateOf(false) }
    val fixesBySpan = remember(question.id) { mutableStateMapOf<Int, String>() }
    var evaluation by remember(question.id) { mutableStateOf<SpotErrorEvaluation?>(null) }
    var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
    var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

    MbyStudyCard(
        typeLabel = "Spot the Error",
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

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = tokens.background,
            border = BorderStroke(1.dp, tokens.border)
        ) {
            MeloberryMarkdownText(
                markdown = assembledStatement,
                modifier = Modifier.padding(14.dp)
            )
        }

        Text(
            "Tap all erroneous phrase(s) below${if (payload.allowNoError) " or choose No Error" else ""}:",
            style = MaterialTheme.typography.labelMedium,
            color = tokens.muted
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            candidateSegments.forEach { seg ->
                val spanIdx = seg.spanIndex ?: return@forEach
                val isSelected = !selectedNoError && spanIdx in selectedSpans
                val eval = evaluation
                val (bg, border, fg) = when {
                    eval == null && isSelected -> Triple(tokens.selectSoft, tokens.select, tokens.select)
                    eval == null -> Triple(tokens.background, tokens.border, tokens.text)
                    seg.isError && isSelected && (eval.fixMatchedBySpan[spanIdx] != false) -> Triple(tokens.okSoft, tokens.ok, tokens.ok)
                    seg.isError && !isSelected -> Triple(tokens.warnSoft, tokens.warn, tokens.warn)
                    isSelected -> Triple(tokens.badSoft, tokens.bad, tokens.bad)
                    else -> Triple(tokens.background, tokens.border, tokens.muted)
                }

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            selectedNoError = false
                            selectedSpans = if (spanIdx in selectedSpans) {
                                selectedSpans - spanIdx
                            } else {
                                selectedSpans + spanIdx
                            }
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = bg,
                    border = BorderStroke(if (isSelected || eval != null) 1.5.dp else 1.dp, border)
                ) {
                    Text(
                        text = seg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (payload.allowNoError) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            selectedNoError = !selectedNoError
                            if (selectedNoError) selectedSpans = emptySet()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selectedNoError) tokens.accentSoft else tokens.background,
                    border = BorderStroke(
                        if (selectedNoError) 1.5.dp else 1.dp,
                        if (selectedNoError) tokens.accent else tokens.border
                    )
                ) {
                    Text(
                        text = "No Error",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selectedNoError) FontWeight.Bold else FontWeight.Medium,
                        color = if (selectedNoError) tokens.accent else tokens.text,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (payload.requireFix && !selectedNoError && selectedSpans.isNotEmpty()) {
            val orderedSelected = selectedSpans.sorted()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                orderedSelected.forEach { spanIdx ->
                    val seg = candidateSegments.firstOrNull { it.spanIndex == spanIdx }
                    MbyTextField(
                        value = fixesBySpan[spanIdx].orEmpty(),
                        onValueChange = { fixesBySpan[spanIdx] = it },
                        label = "Correction for \"${seg?.text ?: "#$spanIdx"}\"",
                        placeholder = "Type the corrected wording...",
                        modifier = Modifier.fillMaxWidth()
                    )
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
                    val eval = SpotErrorEvaluator.evaluate(
                        payload = payload,
                        selectedSpans = selectedSpans,
                        selectedNoError = selectedNoError,
                        fixesBySpan = fixesBySpan.toMap()
                    )
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "spot-error").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect,
                            subItemResults = eval.subItemResults
                        )
                    )
                },
                variant = MbyButtonVariant.Primary,
                enabled = selectedNoError || selectedSpans.isNotEmpty()
            ) {
                Text(
                    if (evaluation == null) "Check Answer" else "Check Again",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            if (evaluation != null) {
                MbyButton(
                    onClick = {
                        selectedSpans = emptySet()
                        selectedNoError = false
                        fixesBySpan.clear()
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
                val errorSummary = candidateSegments
                    .filter { it.isError }
                    .joinToString("; ") { seg ->
                        val fix = seg.corrections?.takeIf { it.isNotEmpty() }?.joinToString(" / ")
                        if (fix != null) "\"${seg.text}\" → $fix" else "\"${seg.text}\""
                    }
                val headline = when {
                    eval.isCorrect -> "Correct!"
                    payload.noError -> "There is no error in this statement."
                    errorSummary.isNotBlank() -> "Corrections: $errorSummary"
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
