package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.TableColumnHelper
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.MeloberryShapeTokens

/**
 * Desktop-parity .mby-native-table: integrated top toolbar, hairline bordered cells,
 * hideable column headers with eye icon + 2dp bottom underline, and tap-to-peek blurred cells.
 */
@Composable
fun TableBlockView(
    block: ArticleBlockPackageDto,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(block.payloadJson) {
        block.payloadJson?.let { runCatching { SpecPayloadParser.parseTable(it) }.getOrNull() }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MeloberryShapeTokens.Card,
        color = tokens.surface,
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            MeloberryMarkdownText(
                markdown = block.textContent ?: "Table data unavailable.",
                modifier = Modifier.padding(14.dp)
            )
            return@Surface
        }

        val hideableIndices = remember(payload.hideableCols, payload.headers.size) {
            TableColumnHelper.resolveHideableColumnIndices(payload.hideableCols, payload.headers.size).toSet()
        }
        val maskedCols = remember(block.id) { mutableStateListOf<Int>() }
        val peekedCells = remember(block.id) { mutableStateMapOf<Pair<Int, Int>, Boolean>() }
        val heading = payload.title?.takeIf { it.isNotBlank() } ?: block.title

        Column(modifier = Modifier.fillMaxWidth()) {
            // Integrated .mby-table-toolbar
            if (!heading.isNullOrBlank() || hideableIndices.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.background)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!heading.isNullOrBlank()) {
                        Text(
                            text = heading,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.text,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Box(modifier = Modifier.weight(1f))
                    }
                    if (hideableIndices.isNotEmpty()) {
                        Text(
                            text = "Tap highlighted header to mask",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.muted
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = tokens.border)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                val cellBorderColor = tokens.border

                // Header row
                Row(modifier = Modifier.background(tokens.accentSoft)) {
                    payload.headers.forEachIndexed { colIdx, headerText ->
                        val isHideable = colIdx in hideableIndices
                        val isMasked = colIdx in maskedCols
                        val isLast = colIdx == payload.headers.lastIndex
                        val headerBg = if (isHideable) tokens.tableHideableBg else tokens.accentSoft
                        val headerFg = if (isHideable) tokens.tableHideableText else tokens.accent

                        Box(
                            modifier = Modifier
                                .widthIn(min = 120.dp, max = 260.dp)
                                .background(headerBg)
                                .alpha(if (isMasked) 0.82f else 1f)
                                .drawBehind {
                                    if (!isLast) {
                                        drawLine(
                                            cellBorderColor,
                                            Offset(size.width - 0.5.dp.toPx(), 0f),
                                            Offset(size.width - 0.5.dp.toPx(), size.height),
                                            1.dp.toPx()
                                        )
                                    }
                                    if (isHideable) {
                                        drawLine(
                                            headerFg,
                                            Offset(0f, size.height - 1.dp.toPx()),
                                            Offset(size.width, size.height - 1.dp.toPx()),
                                            2.dp.toPx()
                                        )
                                    }
                                }
                                .then(
                                    if (isHideable) {
                                        Modifier.clickable(role = Role.Button) {
                                            if (isMasked) {
                                                maskedCols.remove(colIdx)
                                            } else {
                                                maskedCols.add(colIdx)
                                                peekedCells.keys.filter { it.second == colIdx }.forEach { peekedCells.remove(it) }
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = headerText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = headerFg
                                )
                                if (isHideable) {
                                    Icon(
                                        imageVector = if (isMasked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (isMasked) "Reveal column" else "Mask column",
                                        tint = headerFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = tokens.border)

                // Data rows with zebra striping & tap-to-peek masked cells
                payload.rows.forEachIndexed { rowIdx, rowCells ->
                    val rowBg = if (rowIdx % 2 == 1) tokens.background else tokens.surface
                    Row(modifier = Modifier.background(rowBg)) {
                        payload.headers.indices.forEach { colIdx ->
                            val cellText = rowCells.getOrNull(colIdx).orEmpty()
                            val isLast = colIdx == payload.headers.lastIndex
                            val isColMasked = colIdx in maskedCols
                            val isPeeking = peekedCells[rowIdx to colIdx] == true
                            val showBlurred = isColMasked && !isPeeking

                            Box(
                                modifier = Modifier
                                    .widthIn(min = 120.dp, max = 260.dp)
                                    .drawBehind {
                                        if (!isLast) {
                                            drawLine(
                                                cellBorderColor,
                                                Offset(size.width - 0.5.dp.toPx(), 0f),
                                                Offset(size.width - 0.5.dp.toPx(), size.height),
                                                1.dp.toPx()
                                            )
                                        }
                                    }
                                    .then(
                                        if (isColMasked) {
                                            Modifier.clickable(role = Role.Button) {
                                                peekedCells[rowIdx to colIdx] = !isPeeking
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                if (showBlurred) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(tokens.border.copy(alpha = 0.35f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Box(modifier = Modifier.blur(6.dp).alpha(0.25f)) {
                                            MeloberryMarkdownText(
                                                markdown = cellText,
                                                baseStyle = MaterialTheme.typography.bodyMedium,
                                                textColor = tokens.text
                                            )
                                        }
                                        Text(
                                            text = "Tap to peek",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.muted,
                                            modifier = Modifier.align(Alignment.Center)
                                        )
                                    }
                                } else {
                                    MeloberryMarkdownText(
                                        markdown = cellText,
                                        baseStyle = MaterialTheme.typography.bodyMedium,
                                        textColor = tokens.text
                                    )
                                }
                            }
                        }
                    }
                    if (rowIdx < payload.rows.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = tokens.border.copy(alpha = 0.7f))
                    }
                }
            }

            if (!payload.caption.isNullOrBlank()) {
                HorizontalDivider(thickness = 1.dp, color = tokens.border)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.background)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    MeloberryMarkdownText(
                        markdown = payload.caption,
                        textColor = tokens.muted,
                        baseStyle = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (!payload.footnote.isNullOrBlank()) {
                HorizontalDivider(thickness = 1.dp, color = tokens.border)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    MeloberryMarkdownText(
                        markdown = payload.footnote,
                        textColor = tokens.muted,
                        baseStyle = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic)
                    )
                }
            }
        }
    }
}
