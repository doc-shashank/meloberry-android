package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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

@Composable
fun FlashcardQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val density = LocalDensity.current
    var isFlipped by remember(question.id) { mutableStateOf(false) }
    var flipCount by remember(question.id) { mutableIntStateOf(0) }
    var chosenRating by remember(question.id) { mutableStateOf<String?>(null) }

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "flashcard_flip"
    )
    val showingBack = rotation >= 90f

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuestionKindBadge("Flashcard")
            Text(
                text = if (isFlipped) "Back · Tap to flip" else "Front · Tap to reveal",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 12f * density.density
                }
                .clickable {
                    isFlipped = !isFlipped
                    flipCount++
                },
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (showingBack) tokens.accentSoft.copy(alpha = if (tokens.isDark) 0.55f else 0.45f) else tokens.surface
            ),
            border = BorderStroke(1.5.dp, if (showingBack) tokens.accent else tokens.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp)
                    .padding(20.dp)
                    .graphicsLayer {
                        if (showingBack) rotationY = 180f
                    },
                contentAlignment = Alignment.Center
            ) {
                val side = if (showingBack) question.back else question.front
                if (side != null) {
                    FlashcardSideContent(side = side, resolvedAssetPaths = resolvedAssetPaths)
                } else {
                    Text(
                        text = if (showingBack) "No back side content." else "No front side content.",
                        color = tokens.muted
                    )
                }
            }
        }

        if (isFlipped || flipCount > 0) {
            Text(
                "How well did you recall this?",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val ratings = listOf(
                    "again" to ("Again" to tokens.bad),
                    "hard" to ("Hard" to tokens.warn),
                    "good" to ("Good" to tokens.ok),
                    "easy" to ("Easy" to tokens.select)
                )
                ratings.forEach { (key, labelAndColor) ->
                    val (label, color) = labelAndColor
                    val selected = chosenRating == key
                    if (selected) {
                        Button(
                            onClick = {
                                chosenRating = key
                                onRecordOutcome(
                                    baseTelemetryRecord(slide, question, "flashcard").copy(
                                        flipCount = flipCount,
                                        flashcardRating = key
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
                        ) {
                            Text(label, maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                chosenRating = key
                                onRecordOutcome(
                                    baseTelemetryRecord(slide, question, "flashcard").copy(
                                        flipCount = flipCount,
                                        flashcardRating = key
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
                        ) {
                            Text(label, color = color, maxLines = 1)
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
