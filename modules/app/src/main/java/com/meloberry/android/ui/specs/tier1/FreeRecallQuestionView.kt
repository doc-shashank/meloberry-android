package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.FreeRecallPayload
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion
import com.meloberry.android.ui.theme.MeloberryShapeTokens
import kotlinx.coroutines.delay
import java.io.File

private const val MAX_ANSWER_PHOTOS = 4
private val COLLAPSED_PROMPT_HEIGHT = 54.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FreeRecallQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    draft: FreeRecallDraft,
    onDraftChanged: (FreeRecallDraft) -> Unit,
    onRequestCameraPhoto: () -> Unit,
    onRequestGalleryPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isCompactPhone =
        currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass == WindowWidthSizeClass.COMPACT
    val imeVisible = WindowInsets.isImeVisible

    val payload = remember(question.id, question.payloadJson, question.promptText) {
        question.payloadJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { SpecPayloadParser.parseFreeRecall(raw) }.getOrNull()
        } ?: FreeRecallPayload(
            prompt = question.promptText.orEmpty(),
            modelAnswer = question.explanation.orEmpty()
        )
    }

    val effectivePrompt = payload.prompt.ifBlank { question.promptText.orEmpty() }
    val effectiveImagePath = payload.imagePath ?: question.promptImagePath
    val imageBelow = payload.imagePosition.equals("below", ignoreCase = true)

    // Measure whether prompt exceeds ~2 lines (or has an image) so Collapse chevron only appears when useful
    val collapseThresholdPx = with(density) { (COLLAPSED_PROMPT_HEIGHT + 12.dp).roundToPx() }
    var promptOverflows by remember(question.id) { mutableStateOf(!effectiveImagePath.isNullOrBlank()) }
    var isCollapsed by remember(question.id) { mutableStateOf(false) }
    var userManuallyExpanded by remember(question.id) { mutableStateOf(false) }

    // Auto-collapse overflowing prompts when soft keyboard opens on compact phones
    LaunchedEffect(imeVisible, isCompactPhone, promptOverflows) {
        if (imeVisible && isCompactPhone && promptOverflows && !userManuallyExpanded) {
            isCollapsed = true
        }
    }

    // Answer Card state (TextFieldValue preserves cursor & selection across Model Answer toggles)
    var textValue by remember(question.id) { mutableStateOf(TextFieldValue(draft.text)) }
    var lastPersistedText by remember(question.id) { mutableStateOf(draft.text) }
    var showModelAnswer by remember(question.id) { mutableStateOf(false) }
    var modelAnswerRevealed by remember(question.id) { mutableStateOf(draft.modelAnswerRevealed) }
    var revealCount by remember(question.id) { mutableIntStateOf(draft.revealCount) }
    var chosenRating by remember(question.id) { mutableStateOf(draft.rating) }
    var showSavedBadge by remember(question.id) { mutableStateOf(false) }
    var lightboxPhotoPath by remember(question.id) { mutableStateOf<String?>(null) }

    // Sync external draft text changes only when our local editor hasn't diverged
    LaunchedEffect(draft.text) {
        if (draft.text != lastPersistedText && textValue.text == lastPersistedText) {
            textValue = TextFieldValue(draft.text)
            lastPersistedText = draft.text
        }
    }

    // 1-second debounced auto-save for typed text
    LaunchedEffect(textValue.text) {
        val currentText = textValue.text
        if (currentText == lastPersistedText) return@LaunchedEffect
        showSavedBadge = false
        delay(1_000L)
        lastPersistedText = currentText
        onDraftChanged(
            draft.copy(
                text = currentText,
                rating = chosenRating,
                modelAnswerRevealed = modelAnswerRevealed,
                revealCount = revealCount
            )
        )
        showSavedBadge = true
    }

    // Auto-hide the minimalist "✓ Saved!" badge after 2.4 seconds
    LaunchedEffect(showSavedBadge) {
        if (showSavedBadge) {
            delay(2_400L)
            showSavedBadge = false
        }
    }

    fun emitTelemetry(rating: String?) {
        onRecordOutcome(
            baseTelemetryRecord(slide, question, "free-recall").copy(
                flashcardRating = rating,
                userResponse = textValue.text.takeIf { it.isNotBlank() },
                modelAnswerRevealed = modelAnswerRevealed,
                revealCount = revealCount,
                ratingSource = if (rating != null) "self" else null
            )
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ── Card 1: Question Card with docked FREE RECALL tab + collapsible 2-line fade ──
        Column(modifier = Modifier.fillMaxWidth()) {
            // Docked top-edge tab badge matching FlashcardQuestionView
            Surface(
                modifier = Modifier.padding(start = 16.dp),
                shape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp),
                color = tokens.accentSoft,
                border = BorderStroke(1.dp, tokens.accentBorder)
            ) {
                Text(
                    text = "FREE RECALL",
                    style = textStyles.microHeader,
                    color = tokens.accent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = MeloberryMotion.revealTween()),
                shape = MeloberryShapeTokens.StudyCard,
                color = tokens.surface,
                border = BorderStroke(1.dp, tokens.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (promptOverflows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        val nextCollapsed = !isCollapsed
                                        isCollapsed = nextCollapsed
                                        userManuallyExpanded = !nextCollapsed
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.background,
                                border = BorderStroke(1.dp, tokens.border)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = if (isCollapsed) "Expand" else "Collapse",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.muted
                                    )
                                    Icon(
                                        imageVector = if (isCollapsed) {
                                            Icons.Default.KeyboardArrowDown
                                        } else {
                                            Icons.Default.KeyboardArrowUp
                                        },
                                        contentDescription = if (isCollapsed) "Expand question" else "Collapse question",
                                        tint = tokens.muted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    val fadeModifier = if (isCollapsed) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = COLLAPSED_PROMPT_HEIGHT)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.Black,
                                        0.52f to Color.Black,
                                        1.0f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .onSizeChanged { size ->
                                if (!promptOverflows && size.height > collapseThresholdPx) {
                                    promptOverflows = true
                                }
                            }
                    }

                    Box(modifier = fadeModifier) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!imageBelow && !effectiveImagePath.isNullOrBlank()) {
                                QuestionPromptImage(
                                    imagePath = effectiveImagePath,
                                    resolvedAssetPaths = resolvedAssetPaths
                                )
                            }
                            if (effectivePrompt.isNotBlank()) {
                                MeloberryMarkdownText(
                                    markdown = effectivePrompt,
                                    textColor = tokens.text,
                                    baseStyle = MaterialTheme.typography.bodyLarge
                                )
                            }
                            if (imageBelow && !effectiveImagePath.isNullOrBlank()) {
                                QuestionPromptImage(
                                    imagePath = effectiveImagePath,
                                    resolvedAssetPaths = resolvedAssetPaths
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Card 2: Answer Card (Editor / Model Answer toggle + Photos + 4-tier self-rating) ──
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = MeloberryMotion.revealTween()),
            shape = MeloberryShapeTokens.StudyCard,
            color = tokens.surface,
            border = BorderStroke(1.dp, tokens.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header row: YOUR ANSWER / MODEL ANSWER + single toggle button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showModelAnswer) "MODEL ANSWER" else "YOUR ANSWER",
                        style = textStyles.microHeader,
                        color = if (showModelAnswer) tokens.accent else tokens.muted
                    )

                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val nextShow = !showModelAnswer
                                showModelAnswer = nextShow
                                if (nextShow) {
                                    modelAnswerRevealed = true
                                    revealCount += 1
                                    lastPersistedText = textValue.text
                                    onDraftChanged(
                                        draft.copy(
                                            text = textValue.text,
                                            rating = chosenRating,
                                            modelAnswerRevealed = true,
                                            revealCount = revealCount
                                        )
                                    )
                                }
                            },
                        shape = RoundedCornerShape(9.dp),
                        color = if (showModelAnswer) tokens.accent else tokens.background,
                        border = BorderStroke(
                            1.dp,
                            if (showModelAnswer) tokens.accent else tokens.border
                        )
                    ) {
                        Text(
                            text = "Model Answer",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showModelAnswer) Color.White else tokens.text,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Body stage: animated swap between Answer Editor and non-editable Model Answer
                AnimatedContent(
                    targetState = showModelAnswer,
                    transitionSpec = {
                        fadeIn(MeloberryMotion.standardTween()) togetherWith
                            fadeOut(MeloberryMotion.fastTween())
                    },
                    label = "free_recall_stage"
                ) { showingModel ->
                    if (!showingModel) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = textValue,
                                onValueChange = { textValue = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 136.dp),
                                placeholder = {
                                    Text(
                                        text = payload.placeholder?.takeIf { it.isNotBlank() }
                                            ?: "Write your answer here...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.muted
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.text),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = tokens.accent,
                                    unfocusedBorderColor = tokens.border,
                                    focusedContainerColor = tokens.background,
                                    unfocusedContainerColor = tokens.background,
                                    cursorColor = tokens.accent
                                )
                            )

                            // Bottom-right minimalist "✓ Saved!" auto-save status & photo buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Camera & Gallery attachment controls (max 4 photos)
                                val canAddMore = draft.attachmentPaths.size < MAX_ANSWER_PHOTOS
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PhotoAttachChip(
                                        icon = Icons.Default.CameraAlt,
                                        label = "Camera",
                                        enabled = canAddMore,
                                        onClick = onRequestCameraPhoto
                                    )
                                    PhotoAttachChip(
                                        icon = Icons.Default.PhotoLibrary,
                                        label = if (draft.attachmentPaths.isNotEmpty()) {
                                            "Gallery (${draft.attachmentPaths.size}/$MAX_ANSWER_PHOTOS)"
                                        } else {
                                            "Gallery"
                                        },
                                        enabled = canAddMore,
                                        onClick = onRequestGalleryPhoto
                                    )
                                }

                                AnimatedVisibility(
                                    visible = showSavedBadge,
                                    enter = fadeIn(MeloberryMotion.fastTween()),
                                    exit = fadeOut(MeloberryMotion.standardTween())
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = tokens.muted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Saved!",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.muted
                                        )
                                    }
                                }
                            }

                            // Horizontal thumbnail strip for attached handwritten notebook photos
                            if (draft.attachmentPaths.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    draft.attachmentPaths.forEach { path ->
                                        AnswerPhotoThumbnail(
                                            filePath = path,
                                            onOpen = { lightboxPhotoPath = path },
                                            onRemove = { onRemovePhoto(path) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Non-editable Model Answer + optional Key Points rubric + optional Explanation
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.background)
                                .border(1.dp, tokens.accentBorder, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (payload.modelAnswer.isNotBlank()) {
                                MeloberryMarkdownText(
                                    markdown = payload.modelAnswer,
                                    textColor = tokens.text,
                                    baseStyle = MaterialTheme.typography.bodyLarge
                                )
                            } else {
                                Text(
                                    text = "No model answer provided.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.muted
                                )
                            }

                            val keyPoints = payload.keyPoints?.filter { it.isNotBlank() }.orEmpty()
                            if (keyPoints.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "KEY POINTS",
                                        style = textStyles.microHeader,
                                        color = tokens.accent
                                    )
                                    keyPoints.forEach { point ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = "•",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = tokens.accent
                                            )
                                            MeloberryMarkdownText(
                                                markdown = point,
                                                textColor = tokens.text,
                                                baseStyle = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }

                            if (!payload.explanation.isNullOrBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "EXPLANATION",
                                        style = textStyles.microHeader,
                                        color = tokens.muted
                                    )
                                    MeloberryMarkdownText(
                                        markdown = payload.explanation,
                                        textColor = tokens.muted,
                                        baseStyle = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }

                // 4-Tier Self-Rating Row (Again / Hard / Good / Easy)
                Spacer(modifier = Modifier.height(2.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "RATE YOUR RECALL",
                        style = textStyles.microHeader,
                        color = tokens.muted
                    )

                    val ratings = listOf(
                        Triple("again", "Again", tokens.bad),
                        Triple("hard", "Hard", tokens.warn),
                        Triple("good", "Good", tokens.ok),
                        Triple("easy", "Easy", tokens.accent)
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val twoRows = maxWidth < 340.dp
                        val renderTile: @Composable (Triple<String, String, Color>, Modifier) -> Unit =
                            { (key, label, toneColor), mod ->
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
                                            lastPersistedText = textValue.text
                                            onDraftChanged(
                                                draft.copy(
                                                    text = textValue.text,
                                                    rating = key,
                                                    modelAnswerRevealed = modelAnswerRevealed,
                                                    revealCount = revealCount
                                                )
                                            )
                                            emitTelemetry(key)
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    renderTile(ratings[0], Modifier.weight(1f))
                                    renderTile(ratings[1], Modifier.weight(1f))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    renderTile(ratings[2], Modifier.weight(1f))
                                    renderTile(ratings[3], Modifier.weight(1f))
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ratings.forEach { item ->
                                    renderTile(item, Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (chosenRating != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            MbyButton(
                                onClick = {
                                    chosenRating = null
                                    onDraftChanged(
                                        draft.copy(
                                            text = textValue.text,
                                            rating = null,
                                            modelAnswerRevealed = modelAnswerRevealed,
                                            revealCount = revealCount
                                        )
                                    )
                                },
                                variant = MbyButtonVariant.Ghost,
                                compact = true
                            ) {
                                Text("Clear Rating", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    val previewPath = lightboxPhotoPath
    if (previewPath != null) {
        ImageLightboxDialog(
            file = File(previewPath),
            caption = "Attached handwritten answer",
            contentDescription = "Zoomed handwritten answer photo",
            onDismiss = { lightboxPhotoPath = null }
        )
    }
}

@Composable
private fun PhotoAttachChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val fg = if (enabled) tokens.text else tokens.muted.copy(alpha = 0.5f)
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = tokens.background,
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

@Composable
private fun AnswerPhotoThumbnail(
    filePath: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    Box(modifier = Modifier.size(72.dp)) {
        AsyncImage(
            model = File(filePath),
            contentDescription = "Attached answer photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, tokens.border, RoundedCornerShape(10.dp))
                .clickable(onClick = onOpen)
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onRemove),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.72f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove photo",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
