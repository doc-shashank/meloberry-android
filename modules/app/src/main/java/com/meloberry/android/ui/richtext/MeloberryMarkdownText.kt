package com.meloberry.android.ui.richtext

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun MeloberryMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = LocalMeloberryColors.current.text,
    baseStyle: TextStyle = MaterialTheme.typography.bodyLarge
) {
    val blocks = remember(markdown) { MarkdownMathParser.parse(markdown) }
    val tokens = LocalMeloberryColors.current

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineMedium
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> baseStyle.copy(fontWeight = FontWeight.SemiBold)
                    }
                    RichInlineText(
                        segments = block.segments,
                        textColor = textColor,
                        textStyle = style
                    )
                }
                is MarkdownBlock.Paragraph -> {
                    RichInlineText(
                        segments = block.segments,
                        textColor = textColor,
                        textStyle = baseStyle
                    )
                }
                is MarkdownBlock.DisplayMath -> {
                    DisplayMathCard(tex = block.tex, textColor = textColor)
                }
                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = if (tokens.isDark) Color(0xFF11141C) else Color(0xFFF3F4F6)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (block.language.isNotBlank()) {
                                Text(
                                    text = block.language.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.muted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = block.code,
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = textColor
                            )
                        }
                    }
                }
                is MarkdownBlock.Blockquote -> {
                    val borderColor = tokens.accent
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tokens.accentSoft.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .drawBehind {
                                drawLine(
                                    color = borderColor,
                                    start = Offset(0f, 0f),
                                    end = Offset(0f, size.height),
                                    strokeWidth = 4.dp.toPx()
                                )
                            }
                            .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        RichInlineText(
                            segments = block.segments,
                            textColor = textColor,
                            textStyle = baseStyle.copy(fontStyle = FontStyle.Italic)
                        )
                    }
                }
                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { item ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    text = "•",
                                    color = tokens.accent,
                                    style = baseStyle.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                RichInlineText(
                                    segments = item,
                                    textColor = textColor,
                                    textStyle = baseStyle,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { idx, item ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    text = "${idx + 1}.",
                                    color = tokens.accent,
                                    style = baseStyle.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.width(24.dp)
                                )
                                RichInlineText(
                                    segments = item,
                                    textColor = textColor,
                                    textStyle = baseStyle,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayMathCard(tex: String, textColor: Color) {
    val tokens = LocalMeloberryColors.current
    val density = LocalDensity.current
    val textSizePx = with(density) { 19.sp.toPx() }
    val rendered = remember(tex, textSizePx, textColor.toArgb()) {
        NativeTeXRenderer.render(tex, textSizePx, textColor.toArgb(), isDisplay = true)
    }
    val accessible = remember(tex) { NativeTeXParser.toAccessibleText(tex) }
    val widthDp = with(density) { rendered.widthPx.toDp() }
    val heightDp = with(density) { rendered.heightPx.toDp() }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = tokens.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = rendered.imageBitmap,
                contentDescription = accessible.ifBlank { tex },
                modifier = Modifier
                    .width(widthDp)
                    .height(heightDp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun RichInlineText(
    segments: List<InlineSegment>,
    textColor: Color,
    textStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val density = LocalDensity.current
    val mathSizePx = with(density) { textStyle.fontSize.toPx() }
    val codeBg = if (tokens.isDark) Color(0xFF222736) else Color(0xFFECEFF4)

    val (annotated, inlineContent) = remember(segments, mathSizePx, textColor.toArgb(), codeBg) {
        val contentMap = linkedMapOf<String, InlineTextContent>()
        var mathCounter = 0

        val builder = AnnotatedString.Builder()
        fun appendAll(list: List<InlineSegment>) {
            for (seg in list) {
                when (seg) {
                    is InlineSegment.Text -> builder.append(seg.text)
                    is InlineSegment.Bold -> builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendAll(seg.segments)
                    }
                    is InlineSegment.Italic -> builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendAll(seg.segments)
                    }
                    is InlineSegment.Strikethrough -> builder.withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendAll(seg.segments)
                    }
                    is InlineSegment.InlineCode -> builder.withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBg,
                            fontSize = (textStyle.fontSize.value * 0.9f).sp
                        )
                    ) {
                        append(" ${seg.code} ")
                    }
                    is InlineSegment.Link -> builder.withStyle(
                        SpanStyle(
                            color = tokens.select,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append(seg.label)
                    }
                    is InlineSegment.InlineMath -> {
                        val key = "m_${mathCounter++}"
                        val rendered = NativeTeXRenderer.render(seg.tex, mathSizePx, textColor.toArgb(), isDisplay = false)
                        val accessible = NativeTeXParser.toAccessibleText(seg.tex)
                        val widthSp = with(density) { rendered.widthPx.toSp() }
                        val heightSp = with(density) { rendered.heightPx.toSp() }
                        builder.appendInlineContent(key, alternateText = accessible.ifBlank { seg.tex })
                        contentMap[key] = InlineTextContent(
                            placeholder = Placeholder(
                                width = widthSp,
                                height = heightSp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                            )
                        ) {
                            Image(
                                bitmap = rendered.imageBitmap,
                                contentDescription = accessible.ifBlank { seg.tex },
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
            }
        }
        appendAll(segments)
        builder.toAnnotatedString() to contentMap
    }

    Text(
        text = annotated,
        inlineContent = inlineContent,
        color = textColor,
        style = textStyle,
        modifier = modifier
    )
}
