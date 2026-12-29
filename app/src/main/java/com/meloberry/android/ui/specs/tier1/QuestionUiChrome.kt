package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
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
    Surface(color = tokens.accentSoft, shape = RoundedCornerShape(999.dp)) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.accent
        )
    }
}

@Composable
internal fun QuestionPromptImage(resolvedAssetPaths: Map<String, String>, imagePath: String?) {
    val file = remember(resolvedAssetPaths, imagePath) { lookupResolvedAssetFile(resolvedAssetPaths, imagePath) }
    var lightbox by remember { mutableStateOf(false) }
    if (file != null) {
        AsyncImage(
            model = file,
            contentDescription = "Question figure",
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 100.dp, max = 300.dp)
                .clip(RoundedCornerShape(10.dp))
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

@Composable
internal fun FeedbackAndExplanationCard(
    isCorrect: Boolean,
    headline: String,
    explanation: String?
) {
    val tokens = LocalMeloberryColors.current
    val accent = if (isCorrect) tokens.ok else tokens.bad
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = if (tokens.isDark) 0.16f else 0.09f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (isCorrect) Icons.Default.CheckCircle else Icons.Default.Cancel,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(headline, style = MaterialTheme.typography.titleMedium, color = accent)
            }
            if (!explanation.isNullOrBlank()) {
                MeloberryMarkdownText(
                    markdown = explanation,
                    textColor = tokens.text,
                    baseStyle = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
