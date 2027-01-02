package com.meloberry.android.ui.specs.tier2

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyStudyCard
import com.meloberry.android.ui.player.ArticleBlockDispatcher
import com.meloberry.android.ui.player.QuestionSlideDispatcher
import com.meloberry.android.ui.specs.tier1.LinkBlockView
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion

@Composable
fun CaseStudyView(
    slide: PlayableSlide.CaseStudySlide,
    allSlides: List<PlayableSlide>,
    resolvedAssetPaths: Map<String, String>,
    onJumpToSlide: (Int) -> Unit,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    freeRecallDrafts: Map<String, FreeRecallDraft> = emptyMap(),
    onFreeRecallDraftChanged: (String, FreeRecallDraft) -> Unit = { _, _ -> },
    onRequestCameraPhoto: (String) -> Unit = {},
    onRequestGalleryPhoto: (String) -> Unit = {},
    onRemoveAnswerPhoto: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    var activeSubIndex by remember(slide.componentId) { mutableIntStateOf(0) }
    var vignetteExpanded by remember(slide.componentId) { mutableStateOf(true) }
    val subRecords = remember(slide.componentId) { mutableStateMapOf<String, SlideTelemetryRecord>() }

    val recordSubOutcome: (String, SlideTelemetryRecord) -> Unit = { questionId, rec ->
        subRecords[questionId] = rec
        onRecordOutcome(rec)
    }

    val vignetteContent: @Composable () -> Unit = {
        MbyStudyCard(typeLabel = "Clinical Vignette") {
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

    val questionsContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (slide.questions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slide.questions.forEachIndexed { idx, q ->
                        val selected = idx == activeSubIndex
                        val answered = subRecords[q.id]?.isCorrect
                        val (bg, border, fg) = when {
                            selected -> Triple(tokens.accent, tokens.accent, Color.White)
                            answered == true -> Triple(tokens.okSoft, tokens.ok, tokens.ok)
                            answered == false -> Triple(tokens.badSoft, tokens.bad, tokens.bad)
                            else -> Triple(tokens.surface, tokens.border, tokens.text)
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable(role = Role.Tab) { activeSubIndex = idx },
                            shape = RoundedCornerShape(9.dp),
                            color = bg,
                            border = BorderStroke(1.dp, border)
                        ) {
                            Text(
                                text = when (answered) {
                                    true -> "Q${idx + 1} ✓"
                                    false -> "Q${idx + 1} •"
                                    null -> "Q${idx + 1}"
                                },
                                style = textStyles.tabularBadge,
                                color = fg,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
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
                    onRecordOutcome = { rec -> recordSubOutcome(activeQ.id, rec) },
                    freeRecallDrafts = freeRecallDrafts,
                    onFreeRecallDraftChanged = onFreeRecallDraftChanged,
                    onRequestCameraPhoto = onRequestCameraPhoto,
                    onRequestGalleryPhoto = onRequestGalleryPhoto,
                    onRemoveAnswerPhoto = onRemoveAnswerPhoto
                )

                if (slide.questions.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MbyButton(
                            onClick = { activeSubIndex = (activeSubIndex - 1).coerceAtLeast(0) },
                            variant = MbyButtonVariant.Secondary,
                            enabled = activeSubIndex > 0,
                            compact = true
                        ) {
                            Text("Prev Q", style = MaterialTheme.typography.labelLarge)
                        }
                        MbyButton(
                            onClick = { activeSubIndex = (activeSubIndex + 1).coerceAtMost(slide.questions.lastIndex) },
                            variant = MbyButtonVariant.Secondary,
                            enabled = activeSubIndex < slide.questions.lastIndex,
                            compact = true
                        ) {
                            Text("Next Q", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(slide.title, style = MaterialTheme.typography.headlineMedium, color = tokens.text)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useSplitPane = maxWidth >= 820.dp
            if (useSplitPane) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(modifier = Modifier.weight(1f)) { vignetteContent() }
                    Column(modifier = Modifier.weight(1.1f)) { questionsContent() }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { vignetteExpanded = !vignetteExpanded },
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.accentSoft,
                        border = BorderStroke(1.dp, tokens.accentBorder)
                    ) {
                        Text(
                            text = if (vignetteExpanded) "Hide Vignette ▲" else "Show Vignette ▼",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = tokens.accent
                        )
                    }
                    AnimatedVisibility(
                        visible = vignetteExpanded,
                        enter = fadeIn(MeloberryMotion.revealTween()) + expandVertically(MeloberryMotion.revealTween()),
                        exit = fadeOut(MeloberryMotion.fastTween()) + shrinkVertically(MeloberryMotion.fastTween())
                    ) {
                        vignetteContent()
                    }
                    questionsContent()
                }
            }
        }
    }
}
