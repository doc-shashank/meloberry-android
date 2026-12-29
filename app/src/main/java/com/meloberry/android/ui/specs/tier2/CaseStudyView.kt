package com.meloberry.android.ui.specs.tier2

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.meloberry.android.domain.logic.CaseStudyTelemetryAggregator
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.player.ArticleBlockDispatcher
import com.meloberry.android.ui.player.QuestionSlideDispatcher
import com.meloberry.android.ui.specs.tier1.LinkBlockView
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun CaseStudyView(
    slide: PlayableSlide.CaseStudySlide,
    allSlides: List<PlayableSlide>,
    resolvedAssetPaths: Map<String, String>,
    onJumpToSlide: (Int) -> Unit,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    var activeSubIndex by remember(slide.componentId) { mutableIntStateOf(0) }
    var vignetteExpanded by remember(slide.componentId) { mutableStateOf(true) }
    val subRecords = remember(slide.componentId) { mutableStateMapOf<String, SlideTelemetryRecord>() }

    val recordSubOutcome: (String, SlideTelemetryRecord) -> Unit = { questionId, rec ->
        subRecords[questionId] = rec
        onRecordOutcome(
            CaseStudyTelemetryAggregator.aggregate(
                slide = slide,
                subRecords = subRecords.toMap(),
                activeTimeSpentMs = 0L,
                idlePausedMs = 0L,
                visitedCount = 1
            )
        )
    }

    val vignetteContent: @Composable () -> Unit = {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = tokens.surface),
            border = BorderStroke(1.dp, tokens.border)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Clinical Vignette", style = MaterialTheme.typography.titleMedium, color = tokens.accent)
                slide.vignetteBlocks.forEach { block ->
                    ArticleBlockDispatcher(
                        block = block,
                        resolvedAssetPaths = resolvedAssetPaths,
                        allSlides = allSlides,
                        onJumpToSlide = onJumpToSlide
                    )
                }
                if (slide.links.isNotEmpty()) {
                    LinkBlockView(cards = slide.links, allSlides = allSlides, onJumpToSlide = onJumpToSlide)
                }
            }
        }
    }

    val questionsContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (slide.questions.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slide.questions.forEachIndexed { idx, q ->
                        val answered = subRecords[q.id]?.isCorrect
                        FilterChip(
                            selected = idx == activeSubIndex,
                            onClick = { activeSubIndex = idx },
                            label = {
                                Text(
                                    when (answered) {
                                        true -> "Q${idx + 1} ✓"
                                        false -> "Q${idx + 1} •"
                                        null -> "Q${idx + 1}"
                                    }
                                )
                            }
                        )
                    }
                }

                val activeQ = slide.questions[activeSubIndex.coerceIn(0, slide.questions.lastIndex)]
                QuestionSlideDispatcher(
                    slide = PlayableSlide.QuestionSlide(
                        slideIndex = slide.slideIndex,
                        componentId = slide.componentId,
                        componentTitle = slide.title,
                        question = activeQ,
                        refKey = activeQ.refKey ?: slide.refKey
                    ),
                    question = activeQ,
                    resolvedAssetPaths = resolvedAssetPaths,
                    onRecordOutcome = { rec -> recordSubOutcome(activeQ.id, rec) }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(
                        onClick = { activeSubIndex = (activeSubIndex - 1).coerceAtLeast(0) },
                        enabled = activeSubIndex > 0
                    ) {
                        Text("Prev Q")
                    }
                    OutlinedButton(
                        onClick = { activeSubIndex = (activeSubIndex + 1).coerceAtMost(slide.questions.lastIndex) },
                        enabled = activeSubIndex < slide.questions.lastIndex
                    ) {
                        Text("Next Q")
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(slide.title, style = MaterialTheme.typography.headlineMedium, color = tokens.text)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useSplitPane = maxWidth >= 840.dp
            if (useSplitPane) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(modifier = Modifier.weight(1f)) { vignetteContent() }
                    Column(modifier = Modifier.weight(1.1f)) { questionsContent() }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.accentSoft,
                        onClick = { vignetteExpanded = !vignetteExpanded }
                    ) {
                        Text(
                            text = if (vignetteExpanded) "Hide Vignette ▲" else "Show Vignette ▼",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accent
                        )
                    }
                    AnimatedVisibility(visible = vignetteExpanded) {
                        vignetteContent()
                    }
                    questionsContent()
                }
            }
        }
    }
}
