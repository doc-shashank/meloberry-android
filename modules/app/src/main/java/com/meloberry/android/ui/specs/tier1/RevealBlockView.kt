package com.meloberry.android.ui.specs.tier1

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun RevealBlockView(
    block: ArticleBlockPackageDto,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(block.payloadJson) {
        block.payloadJson?.let { runCatching { SpecPayloadParser.parseReveal(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null || payload.steps.isEmpty()) {
            MeloberryMarkdownText(
                markdown = block.textContent ?: "No reveal steps.",
                modifier = Modifier.padding(14.dp)
            )
            return@Card
        }

        var visibleCount by remember(block.id) {
            mutableIntStateOf(if (payload.showFirst) 1 else 0)
        }
        val sortedSteps = remember(payload.steps) { payload.steps.sortedBy { it.index } }

        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = payload.title?.takeIf { it.isNotBlank() } ?: block.title
            if (!title.isNullOrBlank()) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = tokens.text)
            }

            sortedSteps.forEachIndexed { idx, step ->
                AnimatedVisibility(visible = idx < visibleCount) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.background,
                        border = BorderStroke(1.dp, tokens.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = step.heading.ifBlank { "Step ${idx + 1}" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent
                            )
                            MeloberryMarkdownText(markdown = step.body)
                        }
                    }
                }
            }

            if (visibleCount < sortedSteps.size) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { visibleCount++ }) {
                        Text("Reveal Next (${visibleCount}/${sortedSteps.size})")
                    }
                    TextButton(onClick = { visibleCount = sortedSteps.size }) {
                        Text("Reveal All")
                    }
                }
            }
        }
    }
}
