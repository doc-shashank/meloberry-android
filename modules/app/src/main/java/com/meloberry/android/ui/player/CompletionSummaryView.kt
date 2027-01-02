package com.meloberry.android.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SessionAnalysisReportDto
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyPill
import com.meloberry.android.ui.components.MbyPillTone
import com.meloberry.android.ui.components.MbyStudyCard
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompletionSummaryView(
    report: SessionAnalysisReportDto,
    slides: List<PlayableSlide>,
    slideStatuses: Map<Int, SlideDockStatus>,
    onShareAnalysis: () -> Unit,
    onDone: () -> Unit,
    onKeepReviewing: () -> Unit,
    onJumpToSlide: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val summary = report.summary
    var selectedGridIndex by remember { mutableStateOf<Int?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        MbyStudyCard(
            typeLabel = "Session Summary",
            modifier = Modifier.widthIn(max = 760.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Session Complete",
                    style = textStyles.sectionHero,
                    color = tokens.text
                )
                Text(
                    text = "Saved locally & queued for Meloberry Studio sync",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.muted
                )
            }

            // 2x2 Stats Grid (.mby-stats-grid)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatTile(
                        label = "ACTIVE TIME",
                        value = formatStudyDuration(report.totalDurationMs),
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        label = "GRADED ACCURACY",
                        value = if (summary.gradedTotal > 0) {
                            "${summary.gradedAccuracyPercent.toInt()}%"
                        } else {
                            "—"
                        },
                        subtext = if (summary.gradedTotal > 0) {
                            "${summary.gradedCorrectFinal}/${summary.gradedTotal} correct"
                        } else {
                            "No graded items"
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatTile(
                        label = if (report.slides.any { it.kind == "free-recall" }) "SELF-RATED" else "FLASHCARDS RATED",
                        value = "${summary.flashcardTotal}",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        label = "ARTICLES VIEWED",
                        value = "${summary.articleSlidesViewed}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Interactive visual slide result grid (.mby-sum-grid)
            if (slides.isNotEmpty()) {
                HorizontalDivider(thickness = 1.dp, color = tokens.border)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "SLIDE OVERVIEW (TAP TO INSPECT)",
                        style = textStyles.microHeader,
                        color = tokens.muted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        slides.forEach { slide ->
                            SlideStatusBox(
                                index = slide.slideIndex,
                                isActive = selectedGridIndex == slide.slideIndex,
                                status = slideStatuses[slide.slideIndex] ?: SlideDockStatus.Unvisited,
                                size = 36.dp,
                                onClick = {
                                    selectedGridIndex = if (selectedGridIndex == slide.slideIndex) null else slide.slideIndex
                                }
                            )
                        }
                    }

                    AnimatedVisibility(visible = selectedGridIndex != null) {
                        val idx = selectedGridIndex ?: return@AnimatedVisibility
                        val slide = slides.getOrNull(idx) ?: return@AnimatedVisibility
                        val status = slideStatuses[idx] ?: SlideDockStatus.Unvisited
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.background,
                            border = BorderStroke(1.dp, tokens.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = when (slide) {
                                            is PlayableSlide.ArticleSlide -> "SLIDE ${idx + 1} · ARTICLE"
                                            is PlayableSlide.QuestionSlide -> "SLIDE ${idx + 1} · ${slide.question.questionType.uppercase()}"
                                            is PlayableSlide.CaseStudySlide -> "SLIDE ${idx + 1} · CASE STUDY"
                                        },
                                        style = textStyles.microHeader,
                                        color = tokens.accent
                                    )
                                    Text(
                                        text = slide.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.text
                                    )
                                    val statusLabel = when (status) {
                                        SlideDockStatus.Correct -> "Correct"
                                        SlideDockStatus.Wrong -> "Needs review"
                                        SlideDockStatus.Answered -> "Answered"
                                        SlideDockStatus.Viewed -> "Viewed"
                                        SlideDockStatus.Unvisited -> "Not visited"
                                    }
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.muted
                                    )
                                }
                                MbyButton(
                                    onClick = { onJumpToSlide(idx) },
                                    variant = MbyButtonVariant.SoftAccent,
                                    compact = true
                                ) {
                                    Text("Review", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Weak items review box (.mby-review-box)
            if (report.weakItemIds.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.okSoft,
                    border = BorderStroke(1.dp, tokens.okBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = tokens.ok,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "No weak items flagged in this session.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.ok
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.badSoft,
                    border = BorderStroke(1.dp, tokens.badBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${report.weakItemIds.size} Weak Item(s) Flagged for Review",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.bad
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            report.weakItemIds.forEach { weakId ->
                                MbyPill(text = weakId, tone = MbyPillTone.Bad)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = tokens.border)

            // Action stack (thumb-friendly full-width primary + side-by-side secondary actions)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MbyButton(
                    onClick = onDone,
                    variant = MbyButtonVariant.Primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back to Library", style = MaterialTheme.typography.labelLarge)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MbyButton(
                        onClick = onShareAnalysis,
                        variant = MbyButtonVariant.Secondary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("Share JSON", style = MaterialTheme.typography.labelLarge)
                    }
                    MbyButton(
                        onClick = onKeepReviewing,
                        variant = MbyButtonVariant.Ghost,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Keep Reviewing", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subtext: String? = null
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    Column(
        modifier = modifier
            .background(tokens.background, RoundedCornerShape(12.dp))
            .border(1.dp, tokens.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = textStyles.microHeader,
            color = tokens.muted
        )
        Text(
            text = value,
            style = textStyles.kpiValue,
            color = tokens.accent
        )
        if (!subtext.isNullOrBlank()) {
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.muted
            )
        }
    }
}

internal fun formatStudyDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}

internal fun formatCompactTimer(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
