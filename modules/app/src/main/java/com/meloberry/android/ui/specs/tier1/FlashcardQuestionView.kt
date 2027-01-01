package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SidePackageDto
import com.meloberry.android.domain.logic.FlashcardLayoutPosition
import com.meloberry.android.domain.logic.FlashcardPositionResolver
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion
import com.meloberry.android.ui.theme.MeloberryShapeTokens

@Composable
fun FlashcardQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    var isFlipped by remember(question.id) { mutableStateOf(false) }
    var flipCount by remember(question.id) { mutableIntStateOf(0) }
    var chosenRating by remember(question.id) { mutableStateOf<String?>(null) }

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = MeloberryMotion.FLIP_MS, easing = MeloberryMotion.EaseOutExpo),
        label = "flashcard_flip"
    )
    val showingBack = rotation >= 90f

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Clean Desktop-parity .mby-flashcard-face (surface on BOTH front and back, docked top tab)
        val faceShape = MeloberryShapeTokens.StudyCard
        val faceBorder = if (showingBack) tokens.accentBorder else tokens.border
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 250.dp)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 12f * density.density
                }
                .clip(faceShape)
                .background(tokens.surface)
                .border(1.dp, faceBorder, faceShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isFlipped = !isFlipped
                    flipCount++
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 250.dp)
                    .graphicsLayer {
                        if (showingBack) rotationY = 180f
                    }
            ) {
                // Docked top-edge tab (FRONT / BACK)
                val borderColor = tokens.border
                Box(
                    modifier = Modifier
                        .padding(start = 18.dp)
                        .clip(MeloberryShapeTokens.TopEdgeTab)
                        .background(tokens.accentSoft)
                        .drawBehind {
                            val stroke = 1.dp.toPx()
                            drawLine(borderColor, Offset(stroke / 2f, 0f), Offset(stroke / 2f, size.height), stroke)
                            drawLine(borderColor, Offset(size.width - stroke / 2f, 0f), Offset(size.width - stroke / 2f, size.height), stroke)
                            drawLine(borderColor, Offset(0f, size.height - stroke / 2f), Offset(size.width, size.height - stroke / 2f), stroke)
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (showingBack) "FLASHCARD · BACK" else "FLASHCARD · FRONT",
                        style = textStyles.microHeader,
                        color = tokens.accent
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val side = if (showingBack) question.back else question.front
                    if (side != null) {
                        FlashcardSideContent(side = side, resolvedAssetPaths = resolvedAssetPaths)
                    } else {
                        Text(
                            text = if (showingBack) "No back side content." else "No front side content.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.muted
                        )
                    }
                }

                Text(
                    text = if (showingBack) "Tap card to return to front" else "Tap card to reveal answer",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                )
            }
        }

        // Desktop-parity 4-tier recall rating tiles (.mby-rating-row / rating-row.css)
        AnimatedVisibility(
            visible = isFlipped || flipCount > 0,
            enter = fadeIn(MeloberryMotion.standardTween()) + expandVertically(MeloberryMotion.revealTween())
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "RATE YOUR RECALL",
                    style = textStyles.microHeader,
                    color = tokens.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                val ratings = listOf(
                    Triple("again", "Again", tokens.bad),
                    Triple("hard", "Hard", tokens.warn),
                    Triple("good", "Good", tokens.ok),
                    Triple("easy", "Easy", tokens.accent)
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val twoRows = maxWidth < 340.dp
                    val renderTile: @Composable (Triple<String, String, Color>, Modifier) -> Unit = { (key, label, toneColor), mod ->
                        val isSelected = chosenRating == key
                        val fillColor = if (isSelected) {
                            toneColor.copy(alpha = if (tokens.isDark) 0.22f else 0.14f)
                        } else {
                            tokens.surface
                        }
                        val strokeColor = if (isSelected) toneColor else tokens.border
                        val textColor = if (isSelected) toneColor else tokens.text

                        Surface(
                            modifier = mod
                                .defaultMinSize(minHeight = 46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    chosenRating = key
                                    onRecordOutcome(
                                        baseTelemetryRecord(slide, question, "flashcard").copy(
                                            flipCount = flipCount,
                                            flashcardRating = key
                                        )
                                    )
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = fillColor,
                            border = BorderStroke(1.5.dp, strokeColor)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = textColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (twoRows) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                renderTile(ratings[0], Modifier.weight(1f))
                                renderTile(ratings[1], Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                renderTile(ratings[2], Modifier.weight(1f))
                                renderTile(ratings[3], Modifier.weight(1f))
                            }
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ratings.forEach { item ->
                                renderTile(item, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardSideContent(side: SidePackageDto, resolvedAssetPaths: Map<String, String>) {
    val imgFile = remember(resolvedAssetPaths, side.imagePath) {
        lookupResolvedAssetFile(resolvedAssetPaths, side.imagePath)
    }
    val layoutPosition = remember(side.position) { FlashcardPositionResolver.resolve(side.position) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val useSplit = maxWidth >= 560.dp && imgFile != null &&
            (layoutPosition == FlashcardLayoutPosition.IMAGE_LEFT || layoutPosition == FlashcardLayoutPosition.IMAGE_RIGHT)
        if (useSplit) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (layoutPosition == FlashcardLayoutPosition.IMAGE_LEFT) {
                    AsyncImage(
                        model = imgFile,
                        contentDescription = "Flashcard image",
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    if (!side.text.isNullOrBlank()) {
                        MeloberryMarkdownText(markdown = side.text)
                    }
                }
                if (layoutPosition == FlashcardLayoutPosition.IMAGE_RIGHT) {
                    AsyncImage(
                        model = imgFile,
                        contentDescription = "Flashcard image",
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        } else {
            val textAbove = layoutPosition == FlashcardLayoutPosition.TEXT_ABOVE_IMAGE
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (textAbove && !side.text.isNullOrBlank()) {
                    MeloberryMarkdownText(markdown = side.text)
                }
                if (imgFile != null) {
                    AsyncImage(
                        model = imgFile,
                        contentDescription = "Flashcard image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
                if (!textAbove && !side.text.isNullOrBlank()) {
                    MeloberryMarkdownText(markdown = side.text)
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
