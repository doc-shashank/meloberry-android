package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion
import com.meloberry.android.ui.theme.MeloberryShapeTokens

/**
 * Desktop-parity .mby-reveal-block: shows all steps in sequence with unlocked cards
 * on crisp surface, the next unlockable step highlighted in selectSoft with a pill CTA,
 * and remaining future steps shown as locked dashed-border previews.
 */
@Composable
fun RevealBlockView(
    block: ArticleBlockPackageDto,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val payload = remember(block.payloadJson) {
        block.payloadJson?.let { runCatching { SpecPayloadParser.parseReveal(it) }.getOrNull() }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MeloberryShapeTokens.Card,
        color = tokens.background,
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null || payload.steps.isEmpty()) {
            MeloberryMarkdownText(
                markdown = block.textContent ?: "No reveal steps.",
                modifier = Modifier.padding(14.dp)
            )
            return@Surface
        }

        val initialVisible = if (payload.showFirst) 1 else 0
        var visibleCount by remember(block.id) { mutableIntStateOf(initialVisible) }
        val sortedSteps = remember(payload.steps) { payload.steps.sortedBy { it.index } }

        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = payload.title?.takeIf { it.isNotBlank() } ?: block.title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!title.isNullOrBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.text
                        )
                    }
                    Text(
                        text = "$visibleCount / ${sortedSteps.size} REVEALED",
                        style = textStyles.tabularBadge,
                        color = tokens.muted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (visibleCount < sortedSteps.size) {
                        MbyButton(
                            onClick = { visibleCount = sortedSteps.size },
                            variant = MbyButtonVariant.Secondary,
                            compact = true
                        ) {
                            Text("Reveal All", style = MaterialTheme.typography.labelMedium)
                        }
                    } else if (sortedSteps.size > initialVisible) {
                        MbyButton(
                            onClick = { visibleCount = initialVisible },
                            variant = MbyButtonVariant.Ghost,
                            compact = true
                        ) {
                            Text("Reset", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            sortedSteps.forEachIndexed { idx, step ->
                val isUnlocked = idx < visibleCount
                val isNext = idx == visibleCount
                val isLocked = idx > visibleCount
                val stepShape = RoundedCornerShape(12.dp)
                val stepHeading = step.heading.ifBlank { "Step ${idx + 1}" }

                val borderColor = when {
                    isNext -> tokens.select
                    else -> tokens.border
                }
                val bgColor = when {
                    isNext -> tokens.selectSoft
                    else -> tokens.surface
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isLocked) 0.56f else 1f)
                        .clip(stepShape)
                        .background(bgColor)
                        .then(
                            if (isLocked) {
                                Modifier.drawBehind {
                                    drawRoundRect(
                                        color = borderColor,
                                        cornerRadius = CornerRadius(12.dp.toPx()),
                                        style = Stroke(
                                            width = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                        )
                                    )
                                }
                            } else {
                                Modifier.border(1.dp, borderColor, stepShape)
                            }
                        )
                        .then(
                            if (isNext) {
                                Modifier.clickable(role = Role.Button) { visibleCount++ }
                            } else {
                                Modifier
                            }
                        )
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stepHeading,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isNext) tokens.select else tokens.text,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "#${idx + 1}",
                                style = textStyles.tabularBadge,
                                color = if (isUnlocked) tokens.accent else tokens.muted
                            )
                        }

                        AnimatedVisibility(
                            visible = isUnlocked,
                            enter = fadeIn(MeloberryMotion.revealTween()) + expandVertically(MeloberryMotion.revealTween())
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                HorizontalDivider(thickness = 1.dp, color = tokens.border)
                                MeloberryMarkdownText(
                                    markdown = step.body,
                                    baseStyle = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        if (isNext) {
                            Surface(
                                shape = MeloberryShapeTokens.Pill,
                                color = tokens.surface,
                                border = BorderStroke(1.5.dp, tokens.select)
                            ) {
                                Text(
                                    text = "Tap to Unlock Step ${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.select,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
