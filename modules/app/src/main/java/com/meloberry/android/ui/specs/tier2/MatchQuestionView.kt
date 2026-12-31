package com.meloberry.android.ui.specs.tier2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.MatchEvaluator
import com.meloberry.android.domain.logic.Tier2Evaluation
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.specs.tier1.FeedbackAndExplanationCard
import com.meloberry.android.ui.specs.tier1.QuestionKindBadge
import com.meloberry.android.ui.specs.tier1.baseTelemetryRecord
import com.meloberry.android.ui.specs.tier1.lookupResolvedAssetFile
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun MatchQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseMatch(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Match question payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val badgePalette = listOf(
            Color(0xFF2563EB),
            Color(0xFFB8295B),
            Color(0xFF198754),
            Color(0xFFD97706),
            Color(0xFF7C3AED),
            Color(0xFF0891B2)
        )
        val rightOptions = remember(question.id, payload.pairs, payload.distractors, payload.shuffleBank) {
            val pool = MatchEvaluator.buildRightPool(payload)
            if (payload.shuffleBank) pool.shuffled() else pool
        }
        val pairings = remember(question.id) { mutableStateMapOf<Int, Int>() }
        var activeLeftId by remember(question.id) { mutableStateOf(payload.pairs.firstOrNull()?.pairId) }
        var evaluation by remember(question.id) { mutableStateOf<Tier2Evaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Match Pairs")
            if (!payload.title.isNullOrBlank()) {
                MeloberryMarkdownText(
                    markdown = payload.title,
                    baseStyle = MaterialTheme.typography.titleMedium,
                    textColor = tokens.text
                )
            }
            Text("Tap an item on the left, then tap its match on the right.", style = MaterialTheme.typography.labelMedium, color = tokens.muted)

            if (!payload.leftHeader.isNullOrBlank() || !payload.rightHeader.isNullOrBlank()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (!payload.leftHeader.isNullOrBlank()) {
                            MeloberryMarkdownText(
                                markdown = payload.leftHeader,
                                baseStyle = MaterialTheme.typography.labelMedium,
                                textColor = tokens.muted
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        if (!payload.rightHeader.isNullOrBlank()) {
                            MeloberryMarkdownText(
                                markdown = payload.rightHeader,
                                baseStyle = MaterialTheme.typography.labelMedium,
                                textColor = tokens.muted
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    payload.pairs.forEachIndexed { idx, pair ->
                        val color = badgePalette[idx % badgePalette.size]
                        val isActive = activeLeftId == pair.pairId
                        val chosen = pairings[pair.pairId]
                        val res = evaluation?.subItemResults?.firstOrNull { it.subItemId == "pair_${pair.pairId}" }
                        val border = when {
                            res?.passed == true -> tokens.ok
                            res?.passed == false -> tokens.bad
                            isActive -> color
                            chosen != null -> color.copy(alpha = 0.65f)
                            else -> tokens.border
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (isActive) color.copy(alpha = 0.14f) else tokens.background,
                            border = BorderStroke(if (isActive) 2.dp else 1.dp, border),
                            onClick = { activeLeftId = pair.pairId }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = color, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        "${idx + 1}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                MatchItemVisualContent(
                                    text = pair.left,
                                    imagePath = pair.leftImagePath,
                                    fallbackLabel = "Item ${idx + 1}",
                                    resolvedAssetPaths = resolvedAssetPaths,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rightOptions.forEach { opt ->
                        val linkedLeftIdx = payload.pairs.indexOfFirst { pairings[it.pairId] == opt.optionId }
                        val color = if (linkedLeftIdx >= 0) badgePalette[linkedLeftIdx % badgePalette.size] else tokens.border
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (linkedLeftIdx >= 0) color.copy(alpha = 0.14f) else tokens.background,
                            border = BorderStroke(1.dp, color),
                            onClick = {
                                val targetLeft = activeLeftId ?: return@Surface
                                pairings.entries.removeAll { it.value == opt.optionId }
                                pairings[targetLeft] = opt.optionId
                                evaluation = null
                                val nextUnpaired = payload.pairs.firstOrNull { pairings[it.pairId] == null }?.pairId
                                if (nextUnpaired != null) activeLeftId = nextUnpaired
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MatchItemVisualContent(
                                    text = opt.text,
                                    imagePath = opt.imagePath,
                                    fallbackLabel = "Option ${opt.optionId + 1}",
                                    resolvedAssetPaths = resolvedAssetPaths,
                                    modifier = Modifier.weight(1f)
                                )
                                if (linkedLeftIdx >= 0) {
                                    Surface(color = color, shape = RoundedCornerShape(999.dp)) {
                                        Text(
                                            "${linkedLeftIdx + 1}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val eval = MatchEvaluator.evaluate(payload, pairings.toMap())
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "match").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect,
                            subItemResults = eval.subItemResults,
                            selectedDistractors = eval.selectedDistractors.ifEmpty { null }
                        )
                    )
                },
                enabled = payload.pairs.isNotEmpty()
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

            evaluation?.let { eval ->
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = if (eval.isCorrect) "All pairs matched!" else "${eval.subItemResults.count { it.passed }}/${eval.subItemResults.size} pairs matched.",
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}

@Composable
private fun MatchItemVisualContent(
    text: String?,
    imagePath: String?,
    fallbackLabel: String,
    resolvedAssetPaths: Map<String, String>,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val thumbFile = remember(resolvedAssetPaths, imagePath) {
        lookupResolvedAssetFile(resolvedAssetPaths, imagePath)
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (thumbFile != null) {
            AsyncImage(
                model = thumbFile,
                contentDescription = text ?: fallbackLabel,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(6.dp)),
                contentScale = ContentScale.Crop
            )
        }
        val cleanText = text?.takeIf { it.isNotBlank() }
        if (cleanText != null) {
            MeloberryMarkdownText(
                markdown = cleanText,
                baseStyle = MaterialTheme.typography.bodyMedium,
                textColor = tokens.text
            )
        } else if (thumbFile == null) {
            Text(fallbackLabel, style = MaterialTheme.typography.bodyMedium, color = tokens.text)
        }
    }
}
