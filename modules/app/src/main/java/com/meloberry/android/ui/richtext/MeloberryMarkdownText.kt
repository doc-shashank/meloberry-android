package com.meloberry.android.ui.richtext

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryReaderScale
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles

private fun TextStyle.scaledBy(factor: Float): TextStyle {
    if (factor == 1f) return this
    return copy(
        fontSize = if (fontSize.isSpecified) fontSize * factor else fontSize,
        lineHeight = if (lineHeight.isSpecified) lineHeight * factor else lineHeight
    )
}

@Composable
fun MeloberryMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = LocalMeloberryColors.current.text,
    baseStyle: TextStyle = MaterialTheme.typography.bodyLarge
) {
    val blocks = remember(markdown) { MarkdownMathParser.parse(markdown) }
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val scale = LocalMeloberryReaderScale.current.factor
    val scaledBase = remember(baseStyle, scale) { baseStyle.scaledBy(scale) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineMedium.scaledBy(scale)
                        2 -> MaterialTheme.typography.titleLarge.scaledBy(scale)
                        3 -> MaterialTheme.typography.titleMedium.scaledBy(scale)
                        else -> scaledBase.copy(fontWeight = FontWeight.Bold)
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
                        textStyle = scaledBase
                    )
                }
                is MarkdownBlock.DisplayMath -> {
                    DisplayMathCard(tex = block.tex, textColor = textColor, scale = scale)
                }
                is MarkdownBlock.CodeBlock -> {
                    val accentBar = tokens.accent
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(tokens.codeBlockBg)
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
                        Column {
                            if (block.language.isNotBlank()) {
                                Text(
                                    text = block.language.uppercase(),
                                    style = textStyles.microHeader,
                                    color = tokens.accent
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            Text(
                                text = block.code,
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                style = textStyles.codeBlock.scaledBy(scale),
                                color = textColor
                            )
                        }
                    }
                }
                is MarkdownBlock.Blockquote -> {
                    val borderColor = tokens.accent
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(tokens.codeBlockBg)
                            .border(1.dp, tokens.border, shape)
                            .drawBehind {
                                drawLine(
                                    color = borderColor,
                                    start = Offset(2.dp.toPx(), 0f),
                                    end = Offset(2.dp.toPx(), size.height),
                                    strokeWidth = 4.dp.toPx()
                                )
                            }
                            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        RichInlineText(
                            segments = block.segments,
                            textColor = textColor,
                            textStyle = scaledBase.copy(fontStyle = FontStyle.Italic)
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
                                    style = scaledBase.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                RichInlineText(
                                    segments = item,
                                    textColor = textColor,
                                    textStyle = scaledBase,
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
                                    style = scaledBase.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.width(24.dp)
                                )
                                RichInlineText(
                                    segments = item,
                                    textColor = textColor,
                                    textStyle = scaledBase,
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
private fun DisplayMathCard(tex: String, textColor: Color, scale: Float) {
    val tokens = LocalMeloberryColors.current
    val density = LocalDensity.current
    val textSizePx = with(density) { (19f * scale).sp.toPx() }
    val rendered = remember(tex, textSizePx, textColor.toArgb()) {
        NativeTeXRenderer.render(tex, textSizePx, textColor.toArgb(), isDisplay = true)
    }
    val accessible = remember(tex) { NativeTeXParser.toAccessibleText(tex) }
    val widthDp = with(density) { rendered.widthPx.toDp() }
    val heightDp = with(density) { rendered.heightPx.toDp() }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = tokens.background,
        border = BorderStroke(1.dp, tokens.border)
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
    val codeBg = tokens.accentSoft
    val codeFg = tokens.accent

    val (annotated, inlineContent) = remember(segments, mathSizePx, textColor.toArgb(), codeBg, codeFg) {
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
                            fontWeight = FontWeight.SemiBold,
                            color = codeFg,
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
