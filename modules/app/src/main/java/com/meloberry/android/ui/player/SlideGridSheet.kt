package com.meloberry.android.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.ui.components.MbySegmentedControl
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles

enum class SlideNavigatorTab(val label: String) {
    Grid("Slide Grid"),
    Outline("Outline")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SlideOutlineAndGridContent(
    slides: List<PlayableSlide>,
    currentIndex: Int,
    slideStatuses: Map<Int, SlideDockStatus>,
    onSelectSlide: (Int) -> Unit,
    modifier: Modifier = Modifier,
    initialTab: SlideNavigatorTab = SlideNavigatorTab.Outline
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Session Navigator",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.text
            )
            Text(
                text = "${currentIndex + 1} / ${slides.size}",
                style = textStyles.tabularBadge,
                color = tokens.muted
            )
        }

        MbySegmentedControl(
            options = SlideNavigatorTab.entries,
            selected = activeTab,
            onSelect = { activeTab = it },
            labelFor = { it.label },
            fillWidth = true
        )

        if (activeTab == SlideNavigatorTab.Grid) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    slides.forEach { slide ->
                        SlideStatusBox(
                            index = slide.slideIndex,
                            isActive = slide.slideIndex == currentIndex,
                            status = slideStatuses[slide.slideIndex] ?: SlideDockStatus.Unvisited,
                            size = 42.dp,
                            onClick = { onSelectSlide(slide.slideIndex) }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LegendDot("Current", tokens.accent)
                    LegendDot("Correct", tokens.ok)
                    LegendDot("Incorrect", tokens.bad)
                    LegendDot("Viewed", tokens.accentBorder)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(slides, key = { it.slideIndex }) { slide ->
                    val selected = slide.slideIndex == currentIndex
                    val status = slideStatuses[slide.slideIndex] ?: SlideDockStatus.Unvisited
                    val statusDotColor = when (status) {
                        SlideDockStatus.Correct -> tokens.ok
                        SlideDockStatus.Wrong -> tokens.bad
                        SlideDockStatus.Answered -> tokens.accent
                        SlideDockStatus.Viewed -> tokens.muted.copy(alpha = 0.55f)
                        SlideDockStatus.Unvisited -> Color.Transparent
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectSlide(slide.slideIndex) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) tokens.accentSoft else tokens.background,
                        border = BorderStroke(1.dp, if (selected) tokens.accent else tokens.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${slide.slideIndex + 1}.",
                                style = textStyles.tabularBadge,
                                color = if (selected) tokens.accent else tokens.muted,
                                modifier = Modifier.width(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = slide.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) tokens.accent else tokens.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = when (slide) {
                                    is PlayableSlide.ArticleSlide -> "Article · ${slide.blocks.size} blocks"
                                    is PlayableSlide.QuestionSlide -> slide.question.questionType
                                    is PlayableSlide.CaseStudySlide -> "Case Study · ${slide.questions.size} q"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.muted
                                )
                            }
                            if (statusDotColor != Color.Transparent) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusDotColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val tokens = LocalMeloberryColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.muted
        )
    }
}
