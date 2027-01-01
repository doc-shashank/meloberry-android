package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import java.io.File

internal fun lookupResolvedAssetFile(
    resolvedAssetPaths: Map<String, String>,
    rawPath: String?
): File? {
    if (rawPath.isNullOrBlank()) return null
    val resolved = resolvedAssetPaths[rawPath] ?: resolvedAssetPaths[rawPath.trim()] ?: return null
    return File(resolved)
}

internal fun baseTelemetryRecord(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    normalizedKind: String
): SlideTelemetryRecord = SlideTelemetryRecord(
    slideIndex = slide.slideIndex,
    id = question.id,
    kind = normalizedKind,
    activeTimeSpentMs = 0L,
    refKey = question.refKey,
    componentId = slide.componentId,
    topicTitle = slide.componentTitle,
    sourceWorkspaceId = question.sourceWorkspaceId,
    sourceQuestionId = question.sourceQuestionId,
    sourceRefKey = question.sourceRefKey
)

@Composable
internal fun QuestionKindBadge(label: String) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    Surface(
        color = tokens.accentSoft,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, tokens.accentBorder)
    ) {
        Text(
            text = label.uppercase(),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = textStyles.microHeader,
            color = tokens.accent
        )
    }
}

@Composable
internal fun QuestionPromptImage(resolvedAssetPaths: Map<String, String>, imagePath: String?) {
    val tokens = LocalMeloberryColors.current
    val file = remember(resolvedAssetPaths, imagePath) { lookupResolvedAssetFile(resolvedAssetPaths, imagePath) }
    var lightbox by remember { mutableStateOf(false) }
    if (file != null) {
        AsyncImage(
            model = file,
            contentDescription = "Question figure",
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 100.dp, max = 300.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.background)
                .border(1.dp, tokens.border, RoundedCornerShape(12.dp))
                .clickable { lightbox = true },
            contentScale = ContentScale.Fit
        )
        if (lightbox) {
            ImageLightboxDialog(file = file, caption = null, contentDescription = "Question figure") {
                lightbox = false
            }
        }
    }
}

/**
 * Desktop-parity graded verdict & explanation layout:
 * 1. Crisp inline verdict row (.mby-feedback-inline)
 * 2. Calm 4dp left-accent explanation box (.mby-explanation-card)
 */
@Composable
internal fun FeedbackAndExplanationCard(
    isCorrect: Boolean,
    headline: String,
    explanation: String?
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val verdictColor = if (isCorrect) tokens.ok else tokens.bad
    val verdictBg = if (isCorrect) tokens.okSoft else tokens.badSoft
    val verdictBorder = if (isCorrect) tokens.okBorder else tokens.badBorder

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Inline verdict pill/row
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = verdictBg,
            border = BorderStroke(1.dp, verdictBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isCorrect) Icons.Default.CheckCircle else Icons.Default.Cancel,
                    contentDescription = null,
                    tint = verdictColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = verdictColor
                )
            }
        }

        // Signature Desktop .mby-explanation-card with 4dp left accent bar
        if (!explanation.isNullOrBlank()) {
            val accentBar = tokens.accent
            val shape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(tokens.background)
                    .border(1.dp, tokens.border, shape)
                    .drawBehind {
                        drawLine(
                            color = accentBar,
                            start = Offset(2.dp.toPx(), 0f),
                            end = Offset(2.dp.toPx(), size.height),
                            strokeWidth = 4.dp.toPx()
                        )
                    }
                    .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "EXPLANATION",
                        style = textStyles.microHeader,
                        color = tokens.accent
                    )
                    MeloberryMarkdownText(
                        markdown = explanation,
                        textColor = tokens.text,
                        baseStyle = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}
