package com.meloberry.android.ui.specs.tier2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.MatchEvaluator
import com.meloberry.android.domain.logic.Tier2Evaluation
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.specs.tier1.FeedbackAndExplanationCard
import com.meloberry.android.ui.specs.tier1.QuestionKindBadge
import com.meloberry.android.ui.specs.tier1.baseTelemetryRecord
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun MatchQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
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
            val combined = (payload.pairs.mapNotNull { it.right?.takeIf(String::isNotBlank) } +
                payload.distractors.mapNotNull { it.text?.takeIf(String::isNotBlank) }).distinct()
            if (payload.shuffleBank) combined.shuffled() else combined
        }
        val pairings = remember(question.id) { mutableStateMapOf<Int, String>() }
        var activeLeftId by remember(question.id) { mutableStateOf(payload.pairs.firstOrNull()?.pairId) }
        var evaluation by remember(question.id) { mutableStateOf<Tier2Evaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Match Pairs")
            if (!payload.title.isNullOrBlank()) {
                Text(payload.title, style = MaterialTheme.typography.titleMedium, color = tokens.text)
            }
            Text("Tap an item on the left, then tap its match on the right.", style = MaterialTheme.typography.labelMedium, color = tokens.muted)

            if (!payload.leftHeader.isNullOrBlank() || !payload.rightHeader.isNullOrBlank()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        payload.leftHeader.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.muted,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        payload.rightHeader.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.muted,
                        modifier = Modifier.weight(1f)
                    )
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
                                Text(pair.left ?: "Item ${idx + 1}", style = MaterialTheme.typography.bodyMedium, color = tokens.text)
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rightOptions.forEach { rightText: String ->
                        val linkedLeftPair = payload.pairs.indexOfFirst { pairings[it.pairId] == rightText }
                        val color = if (linkedLeftPair >= 0) badgePalette[linkedLeftPair % badgePalette.size] else tokens.border
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (linkedLeftPair >= 0) color.copy(alpha = 0.14f) else tokens.background,
                            border = BorderStroke(1.dp, color),
                            onClick = {
                                val targetLeft = activeLeftId ?: return@Surface
                                // Unlink previous owner of this right option so pairings stay crisp.
                                pairings.entries.removeAll { it.value == rightText }
                                pairings[targetLeft] = rightText
                                val nextUnpaired = payload.pairs.firstOrNull { pairings[it.pairId].isNullOrBlank() }?.pairId
                                if (nextUnpaired != null) activeLeftId = nextUnpaired
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    rightText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.text,
                                    modifier = Modifier.weight(1f)
                                )
                                if (linkedLeftPair >= 0) {
                                    Surface(color = color, shape = RoundedCornerShape(999.dp)) {
                                        Text(
                                            "${linkedLeftPair + 1}",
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
