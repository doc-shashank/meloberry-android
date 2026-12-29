package com.meloberry.android.ui.richtext

sealed class InlineSegment {
    data class Text(val text: String) : InlineSegment()
    data class Bold(val segments: List<InlineSegment>) : InlineSegment()
    data class Italic(val segments: List<InlineSegment>) : InlineSegment()
    data class Strikethrough(val segments: List<InlineSegment>) : InlineSegment()
    data class InlineCode(val code: String) : InlineSegment()
    data class InlineMath(val tex: String) : InlineSegment()
    data class Link(val label: String, val url: String) : InlineSegment()
}

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String, val segments: List<InlineSegment>) : MarkdownBlock()
    data class Paragraph(val segments: List<InlineSegment>) : MarkdownBlock()
    data class DisplayMath(val tex: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class Blockquote(val segments: List<InlineSegment>) : MarkdownBlock()
    data class BulletList(val items: List<List<InlineSegment>>) : MarkdownBlock()
    data class OrderedList(val items: List<List<InlineSegment>>) : MarkdownBlock()
}

object MarkdownMathParser {

    private val headingRegex = Regex("""^(#{1,6})\s+(.*)$""")
    private val bulletRegex = Regex("""^[-*+]\s+(.*)$""")
    private val orderedRegex = Regex("""^\d+[.)]\s+(.*)$""")
    private val fenceRegex = Regex("""^(`{3,}|~{3,})\s*([A-Za-z0-9_+-]*)\s*$""")

    fun parse(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()

        val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block (```lang ... ``` or ~~~lang ... ~~~)
            val fenceMatch = fenceRegex.matchEntire(trimmed)
            if (fenceMatch != null) {
                val marker = fenceMatch.groupValues[1]
                val lang = fenceMatch.groupValues[2]
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size) {
                    val closeTrimmed = lines[i].trim()
                    if (closeTrimmed.startsWith(marker) && closeTrimmed.drop(marker.length).isBlank()) {
                        i++
                        break
                    }
                    codeLines.add(lines[i])
                    i++
                }
                blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
                continue
            }

            // 2. Display math block ($$ ... $$)
            if (trimmed.startsWith("$$")) {
                if (trimmed.length > 4 && trimmed.endsWith("$$")) {
                    val inner = trimmed.removePrefix("$$").removeSuffix("$$").trim()
                    blocks.add(MarkdownBlock.DisplayMath(inner))
                    i++
                    continue
                }
                val firstRemainder = trimmed.removePrefix("$$").trim()
                val mathLines = mutableListOf<String>()
                if (firstRemainder.isNotEmpty()) mathLines.add(firstRemainder)
                i++
                while (i < lines.size) {
                    val cur = lines[i].trim()
                    if (cur == "$$") {
                        i++
                        break
                    }
                    if (cur.endsWith("$$") && !isEscaped(cur, cur.length - 2)) {
                        mathLines.add(cur.removeSuffix("$$").trimEnd())
                        i++
                        break
                    }
                    mathLines.add(lines[i])
                    i++
                }
                blocks.add(MarkdownBlock.DisplayMath(mathLines.joinToString("\n").trim()))
                continue
            }

            // 3. Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val rawText = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, rawText, parseInline(rawText)))
                i++
                continue
            }

            // 4. Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                val text = quoteLines.joinToString("\n").trim()
                blocks.add(MarkdownBlock.Blockquote(parseInline(text)))
                continue
            }

            // 5. Bullet list
            if (bulletRegex.matches(trimmed)) {
                val items = mutableListOf<List<InlineSegment>>()
                while (i < lines.size) {
                    val m = bulletRegex.matchEntire(lines[i].trim()) ?: break
                    items.add(parseInline(m.groupValues[1].trim()))
                    i++
                }
                blocks.add(MarkdownBlock.BulletList(items))
                continue
            }

            // 6. Ordered list
            if (orderedRegex.matches(trimmed)) {
                val items = mutableListOf<List<InlineSegment>>()
                while (i < lines.size) {
                    val m = orderedRegex.matchEntire(lines[i].trim()) ?: break
                    items.add(parseInline(m.groupValues[1].trim()))
                    i++
                }
                blocks.add(MarkdownBlock.OrderedList(items))
                continue
            }

            // 7. Paragraph (accumulate until blank line or next block start)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val curTrim = lines[i].trim()
                if (curTrim.isEmpty()) break
                if (paraLines.isNotEmpty() && (
                        fenceRegex.matches(curTrim) ||
                            curTrim.startsWith("$$") ||
                            headingRegex.matches(curTrim) ||
                            curTrim.startsWith(">") ||
                            bulletRegex.matches(curTrim) ||
                            orderedRegex.matches(curTrim)
                        )
                ) {
                    break
                }
                paraLines.add(lines[i])
                i++
            }
            val joined = paraLines.joinToString(" ").trim()
            if (joined.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(parseInline(joined)))
            }
        }

        return blocks
    }

    fun parseInline(input: String): List<InlineSegment> {
        if (input.isEmpty()) return emptyList()
        val out = mutableListOf<InlineSegment>()
        val textBuf = StringBuilder()

        fun flushText() {
            if (textBuf.isNotEmpty()) {
                val s = textBuf.toString()
                val prev = out.lastOrNull()
                if (prev is InlineSegment.Text) {
                    out[out.lastIndex] = InlineSegment.Text(prev.text + s)
                } else {
                    out.add(InlineSegment.Text(s))
                }
                textBuf.clear()
            }
        }

        var i = 0
        while (i < input.length) {
            val ch = input[i]

            // Backslash escape (e.g., \$ -> literal '$', \* -> '*')
            if (ch == '\\' && i + 1 < input.length) {
                val next = input[i + 1]
                if (next in charArrayOf('$', '*', '_', '`', '\\', '[', ']', '~')) {
                    textBuf.append(next)
                    i += 2
                    continue
                }
            }

            // Inline code span (`...` or ``...``)
            if (ch == '`') {
                val endIdx = findClosingCodeSpan(input, i)
                if (endIdx != null) {
                    var runLen = 0
                    while (i + runLen < input.length && input[i + runLen] == '`') runLen++
                    flushText()
                    val code = input.substring(i + runLen, endIdx - runLen)
                    out.add(InlineSegment.InlineCode(code))
                    i = endIdx
                    continue
                }
            }

            // Inline / embedded math ($...$ or $$...$$)
            if (ch == '$' && !isEscaped(input, i)) {
                val mathEnd = findClosingMathSpan(input, i)
                if (mathEnd != null) {
                    val isDouble = i + 1 < input.length && input[i + 1] == '$'
                    val openLen = if (isDouble) 2 else 1
                    val tex = input.substring(i + openLen, mathEnd - openLen).trim()
                    flushText()
                    out.add(InlineSegment.InlineMath(tex))
                    i = mathEnd
                    continue
                }
            }

            // Bold (**...**)
            if (ch == '*' && i + 1 < input.length && input[i + 1] == '*') {
                val close = findClosingMarker(input, i + 2, "**")
                if (close != -1 && close > i + 2) {
                    flushText()
                    out.add(InlineSegment.Bold(parseInline(input.substring(i + 2, close))))
                    i = close + 2
                    continue
                }
            }

            // Strikethrough (~~...~~)
            if (ch == '~' && i + 1 < input.length && input[i + 1] == '~') {
                val close = findClosingMarker(input, i + 2, "~~")
                if (close != -1 && close > i + 2) {
                    flushText()
                    out.add(InlineSegment.Strikethrough(parseInline(input.substring(i + 2, close))))
                    i = close + 2
                    continue
                }
            }

            // Italic (*...*)
            if (ch == '*') {
                val close = findClosingMarker(input, i + 1, "*")
                if (close != -1 && close > i + 1) {
                    flushText()
                    out.add(InlineSegment.Italic(parseInline(input.substring(i + 1, close))))
                    i = close + 1
                    continue
                }
            }

            // Italic (_..._) bounded safely so snake_case stays literal
            if (ch == '_' && (i == 0 || input[i - 1].isWhitespace())) {
                val close = findClosingMarker(input, i + 1, "_")
                if (close != -1 && close > i + 1 && (close + 1 >= input.length || !input[close + 1].isLetterOrDigit())) {
                    flushText()
                    out.add(InlineSegment.Italic(parseInline(input.substring(i + 1, close))))
                    i = close + 1
                    continue
                }
            }

            // Markdown link [label](url)
            if (ch == '[') {
                val closeBracket = input.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < input.length && input[closeBracket + 1] == '(') {
                    val closeParen = input.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        flushText()
                        val label = input.substring(i + 1, closeBracket)
                        val url = input.substring(closeBracket + 2, closeParen).trim()
                        out.add(InlineSegment.Link(label, url))
                        i = closeParen + 1
                        continue
                    }
                }
            }

            textBuf.append(ch)
            i++
        }

        flushText()
        return out
    }

    private fun isEscaped(text: String, index: Int): Boolean {
        var backslashes = 0
        var k = index - 1
        while (k >= 0 && text[k] == '\\') {
            backslashes++
            k--
        }
        return (backslashes and 1) == 1
    }

    private fun findClosingCodeSpan(text: String, startIndex: Int): Int? {
        var runLen = 0
        while (startIndex + runLen < text.length && text[startIndex + runLen] == '`') {
            runLen++
        }
        var j = startIndex + runLen
        while (j < text.length) {
            if (text[j] == '`') {
                var closeLen = 0
                while (j + closeLen < text.length && text[j + closeLen] == '`') closeLen++
                if (closeLen == runLen) return j + closeLen
                j += closeLen
                continue
            }
            j++
        }
        return null
    }

    private fun findClosingMathSpan(text: String, startIndex: Int): Int? {
        if (startIndex + 1 < text.length && text[startIndex + 1] == '$') {
            var j = startIndex + 2
            while (j + 1 < text.length) {
                if (text[j] == '$' && text[j + 1] == '$' && !isEscaped(text, j)) {
                    return j + 2
                }
                j++
            }
            return null
        }

        if (startIndex + 1 >= text.length || text[startIndex + 1].isWhitespace()) return null

        var j = startIndex + 1
        while (j < text.length) {
            if (text[j] == '\n' && j + 1 < text.length && text[j + 1] == '\n') return null
            if (text[j] == '$' && !isEscaped(text, j)) {
                if (j > startIndex + 1 && !text[j - 1].isWhitespace()) {
                    val nextChar = text.getOrNull(j + 1)
                    if (nextChar == null || !nextChar.isDigit()) {
                        return j + 1
                    }
                }
                return null
            }
            j++
        }
        return null
    }

    private fun findClosingMarker(text: String, from: Int, marker: String): Int {
        var j = from
        while (j <= text.length - marker.length) {
            if (text.startsWith(marker, j) && !isEscaped(text, j)) return j
            j++
        }
        return -1
    }
}
