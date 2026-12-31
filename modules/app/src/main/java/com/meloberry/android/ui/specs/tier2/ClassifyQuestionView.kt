package com.meloberry.android.ui.specs.tier2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.ClassifyEvaluator
import com.meloberry.android.domain.logic.Tier2Evaluation
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.specs.tier1.FeedbackAndExplanationCard
import com.meloberry.android.ui.specs.tier1.QuestionKindBadge
import com.meloberry.android.ui.specs.tier1.baseTelemetryRecord
import com.meloberry.android.ui.theme.LocalMeloberryColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassifyQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseClassify(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Classify question payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val orderedItems = remember(question.id, payload.items, payload.shuffleBank) {
            if (payload.shuffleBank) payload.items.shuffled() else payload.items
        }
        val assignments = remember(question.id) { mutableStateMapOf<Int, Int>() }
        var selectedItemId by remember(question.id) { mutableStateOf<Int?>(null) }
        var evaluation by remember(question.id) { mutableStateOf<Tier2Evaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }

        val unassigned = orderedItems.filter { it.itemId !in assignments }
        val hasDistractors = payload.items.any { it.isDistractor || it.bucketId == null }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Classify")
            if (!payload.title.isNullOrBlank()) {
                Text(payload.title, style = MaterialTheme.typography.titleMedium, color = tokens.text)
            }
            Text(
                if (hasDistractors) "Tap an item chip, then tap its category bucket (leave distractors unsorted)."
                else "Tap an item chip, then tap its category bucket.",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted
            )

            if (unassigned.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    unassigned.forEach { item ->
                        FilterChip(
                            selected = selectedItemId == item.itemId,
                            onClick = { selectedItemId = if (selectedItemId == item.itemId) null else item.itemId },
                            label = { Text(item.text ?: "Item ${item.itemId}") }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                payload.buckets.forEach { bucket ->
                    val bucketItems = orderedItems.filter { assignments[it.itemId] == bucket.bucketId }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.background,
                        border = BorderStroke(1.dp, if (selectedItemId != null) tokens.select else tokens.border),
                        onClick = {
                            val item = selectedItemId ?: return@Surface
                            assignments[item] = bucket.bucketId
                            selectedItemId = null
                        }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = bucket.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent
                            )
                            if (bucketItems.isEmpty()) {
                                Text("Tap here to assign selected item", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    bucketItems.forEach { item ->
                                        val res = evaluation?.subItemResults?.firstOrNull { it.subItemId == "item_${item.itemId}" }
                                        val chipBorder = when (res?.passed) {
                                            true -> tokens.ok
                                            false -> tokens.bad
                                            null -> tokens.border
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = tokens.surface,
                                            border = BorderStroke(1.dp, chipBorder),
                                            onClick = { assignments.remove(item.itemId) }
                                        ) {
                                            Text(
                                                "${item.text ?: "Item ${item.itemId}"} ×",
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = tokens.text
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val eval = ClassifyEvaluator.evaluate(payload, assignments.toMap())
                    checkAttempts++
                    if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                    evaluation = eval
                    onRecordOutcome(
                        baseTelemetryRecord(slide, question, "classify").copy(
                            checkAttempts = checkAttempts,
                            firstTryCorrect = firstTryCorrect,
                            isCorrect = eval.isCorrect,
                            subItemResults = eval.subItemResults
                        )
                    )
                },
                enabled = payload.items.isNotEmpty()
            ) {
                Text(if (evaluation == null) "Check Answer" else "Check Again")
            }

            evaluation?.let { eval ->
                FeedbackAndExplanationCard(
                    isCorrect = eval.isCorrect,
                    headline = if (eval.isCorrect) "All items classified correctly!" else "${eval.subItemResults.count { it.passed }}/${eval.subItemResults.size} items placed correctly.",
                    explanation = payload.explanation ?: question.explanation
                )
            }
        }
    }
}
