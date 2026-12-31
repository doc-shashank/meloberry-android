package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.TableColumnHelper
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun TableBlockView(
    block: ArticleBlockPackageDto,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(block.payloadJson) {
        block.payloadJson?.let { runCatching { SpecPayloadParser.parseTable(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            MeloberryMarkdownText(
                markdown = block.textContent ?: "Table data unavailable.",
                modifier = Modifier.padding(14.dp)
            )
            return@Card
        }

        val hiddenCols = remember(block.id) { mutableStateListOf<Int>() }
        val visibleIndices = payload.headers.indices.filter { it !in hiddenCols }

        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val heading = payload.title?.takeIf { it.isNotBlank() } ?: block.title
            if (!heading.isNullOrBlank()) {
                Text(heading, style = MaterialTheme.typography.titleMedium, color = tokens.text)
            }
            if (!payload.caption.isNullOrBlank()) {
                MeloberryMarkdownText(
                    markdown = payload.caption,
                    textColor = tokens.muted,
                    baseStyle = MaterialTheme.typography.bodyMedium
                )
            }

            val hideableIndices = remember(payload.hideableCols, payload.headers.size) {
                TableColumnHelper.resolveHideableColumnIndices(payload.hideableCols, payload.headers.size)
            }
            if (hideableIndices.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(hideableIndices) { colIdx ->
                        val isHidden = colIdx in hiddenCols
                        FilterChip(
                            selected = !isHidden,
                            onClick = {
                                if (isHidden) hiddenCols.remove(colIdx) else hiddenCols.add(colIdx)
                            },
                            label = { Text(payload.headers[colIdx]) }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                // Header row
                Row(
                    modifier = Modifier
                        .background(tokens.accentSoft, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                ) {
                    visibleIndices.forEach { colIdx ->
                        Box(
                            modifier = Modifier
                                .widthIn(min = 110.dp, max = 260.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = payload.headers[colIdx],
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent
                            )
                        }
                    }
                }

                // Data rows with zebra striping
                payload.rows.forEachIndexed { rowIdx, rowCells ->
                    val rowBg = if (rowIdx % 2 == 1) tokens.background.copy(alpha = 0.7f) else tokens.surface
                    Row(modifier = Modifier.background(rowBg)) {
                        visibleIndices.forEach { colIdx ->
                            val cellText = rowCells.getOrNull(colIdx).orEmpty()
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 110.dp, max = 260.dp)
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                MeloberryMarkdownText(
                                    markdown = cellText,
                                    baseStyle = MaterialTheme.typography.bodyMedium,
                                    textColor = tokens.text
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = tokens.border.copy(alpha = 0.6f))
                }
            }

            if (!payload.footnote.isNullOrBlank()) {
                MeloberryMarkdownText(
                    markdown = payload.footnote,
                    textColor = tokens.muted,
                    baseStyle = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}
