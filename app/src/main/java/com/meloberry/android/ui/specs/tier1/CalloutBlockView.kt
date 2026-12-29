package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun CalloutBlockView(
    block: ArticleBlockPackageDto,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val tone = block.calloutTone?.trim()?.lowercase().orEmpty()
    val (accent, icon, defaultLabel) = resolveCalloutStyle(tone, tokens.accent, tokens.select, tokens.ok, tokens.warn, tokens.bad)
    val heading = block.title?.takeIf { it.isNotBlank() } ?: defaultLabel

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = if (tokens.isDark) 0.16f else 0.09f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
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
    accent: Color,
    select: Color,
    ok: Color,
    warn: Color,
    bad: Color
): Triple<Color, ImageVector, String> = when (tone) {
    "tip", "success" -> Triple(ok, Icons.Default.Lightbulb, "Tip")
    "warning", "caution" -> Triple(warn, Icons.Default.WarningAmber, "Warning")
    "danger", "alert", "pitfall" -> Triple(bad, Icons.Default.ErrorOutline, "Alert")
    "clinical", "medical" -> Triple(accent, Icons.Default.MedicalServices, "Clinical Note")
    "pearl", "highyield" -> Triple(accent, Icons.Default.AutoAwesome, "Key Pearl")
    else -> Triple(select, Icons.Default.Info, "Note")
}
