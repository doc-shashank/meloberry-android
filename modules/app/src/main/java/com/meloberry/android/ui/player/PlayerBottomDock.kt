package com.meloberry.android.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryShapeTokens

/**
 * Adaptive study player bottom dock:
 * - Phones (compact): Thumb-friendly Prev · tappable tabular "4 / 18" Slide Grid trigger · Next/Finish
 * - Tablets (medium/expanded): Prev · scrollable numbered 36dp color-coded slide strip · Next/Finish
 */
@Composable
fun PlayerBottomDock(
    currentIndex: Int,
    totalSlides: Int,
    slideStatuses: Map<Int, SlideDockStatus>,
    showInlineStrip: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
    onSelectSlide: (Int) -> Unit,
    onOpenSlideGrid: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val isLast = currentIndex >= totalSlides - 1

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.surface)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        HorizontalDivider(thickness = 1.dp, color = tokens.border)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MbyButton(
                onClick = onPrevious,
                variant = MbyButtonVariant.Secondary,
                enabled = currentIndex > 0,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Text("Prev", style = MaterialTheme.typography.labelLarge)
            }

            if (showInlineStrip) {
                val stripState = rememberLazyListState()
                LaunchedEffect(currentIndex) {
                    if (currentIndex in 0 until totalSlides) {
                        stripState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
                    }
                }
                LazyRow(
                    state = stripState,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(List(totalSlides) { it }) { idx, _ ->
                        SlideStatusBox(
                            index = idx,
                            isActive = idx == currentIndex,
                            status = slideStatuses[idx] ?: SlideDockStatus.Unvisited,
                            size = 36.dp,
                            onClick = { onSelectSlide(idx) }
                        )
                    }
                }
            } else {
                // Phone thumb-zone slide counter pill opening visual Slide Jump Grid + Outline sheet
                val activeStatus = slideStatuses[currentIndex] ?: SlideDockStatus.Viewed
                val dotColor = when (activeStatus) {
                    SlideDockStatus.Correct -> tokens.ok
                    SlideDockStatus.Wrong -> tokens.bad
                    SlideDockStatus.Answered -> tokens.accent
                    else -> tokens.muted
                }
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(MeloberryShapeTokens.Control)
                            .clickable(role = Role.Button, onClick = onOpenSlideGrid),
                        shape = MeloberryShapeTokens.Control,
                        color = tokens.background,
                        border = BorderStroke(1.dp, tokens.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = "${currentIndex + 1} / $totalSlides",
                                style = textStyles.tabularStat,
                                color = tokens.text
                            )
                        }
                    }
                }
            }

            if (isLast) {
                MbyButton(
                    onClick = onFinish,
                    variant = MbyButtonVariant.Primary,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Finish", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                MbyButton(
                    onClick = onNext,
                    variant = MbyButtonVariant.Primary,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("Next", style = MaterialTheme.typography.labelLarge)
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Crisp 9dp-radius numbered slide status tile matching Desktop's .mby-q-box.
 */
@Composable
fun SlideStatusBox(
    index: Int,
    isActive: Boolean,
    status: SlideDockStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val shape = RoundedCornerShape(9.dp)

    val (bg, border, fg) = when {
        isActive -> Triple(tokens.accent, tokens.accent, Color.White)
        status == SlideDockStatus.Correct -> Triple(tokens.okSoft, tokens.ok, tokens.ok)
        status == SlideDockStatus.Wrong -> Triple(tokens.badSoft, tokens.bad, tokens.bad)
        status == SlideDockStatus.Answered -> Triple(tokens.accentSoft, tokens.accent, tokens.accent)
        status == SlideDockStatus.Viewed -> Triple(tokens.surface, tokens.accentBorder, tokens.text)
        else -> Triple(tokens.background, tokens.border, tokens.muted)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "${index + 1}",
            style = textStyles.tabularBadge,
            color = fg
        )
    }
}
