package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryColorTokens

private data class CalloutVisualStyle(
    val accent: Color,
    val background: Color,
    val icon: ImageVector,
    val defaultLabel: String
)

/**
 * Desktop-parity .mby-callout block with 4dp left accent bar, 1dp outer border,
 * soft semantic tint, and uppercase micro-header.
 */
@Composable
fun CalloutBlockView(
    block: ArticleBlockPackageDto,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val tone = block.calloutTone?.trim()?.lowercase().orEmpty()
    val style = resolveCalloutStyle(tone, tokens)
    val heading = block.title?.takeIf { it.isNotBlank() } ?: style.defaultLabel
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(style.background)
            .border(1.dp, tokens.border, shape)
            .drawBehind {
                drawLine(
                    color = style.accent,
                    start = Offset(2.dp.toPx(), 0f),
                    end = Offset(2.dp.toPx(), size.height),
                    strokeWidth = 4.dp.toPx()
                )
            }
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = style.icon,
                    contentDescription = null,
                    tint = style.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = heading.uppercase(),
                    style = textStyles.microHeader,
                    color = style.accent
                )
            }
            if (!block.textContent.isNullOrBlank()) {
                MeloberryMarkdownText(markdown = block.textContent, textColor = tokens.text)
            }
        }
    }
}

private fun resolveCalloutStyle(
    tone: String,
    tokens: MeloberryColorTokens
): CalloutVisualStyle = when (tone) {
    "tip", "success" -> CalloutVisualStyle(tokens.ok, tokens.okSoft, Icons.Default.Lightbulb, "Tip")
    "warning", "caution" -> CalloutVisualStyle(tokens.calloutWarning, tokens.calloutWarningBg, Icons.Default.WarningAmber, "Warning")
    "danger", "alert", "pitfall" -> CalloutVisualStyle(tokens.bad, tokens.badSoft, Icons.Default.ErrorOutline, "Alert")
    "clinical", "medical" -> CalloutVisualStyle(tokens.calloutClinical, tokens.calloutClinicalBg, Icons.Default.MedicalServices, "Clinical Note")
    "pearl", "highyield" -> CalloutVisualStyle(tokens.calloutPearl, tokens.calloutPearlBg, Icons.Default.AutoAwesome, "Key Pearl")
    else -> CalloutVisualStyle(tokens.calloutClinical, tokens.calloutClinicalBg, Icons.Default.Info, "Note")
}
