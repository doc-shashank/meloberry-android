package com.meloberry.android.domain.logic

data class FillBlankSpan(val openIndex: Int, val closeIndex: Int)

/**
 * Pure-Kotlin mirror of Desktop `PayloadRules.FindFillBlankSpans` that masks `{{answer | alias}}`
 * placeholders while preserving inline code spans and LaTeX `$...$` / `$$...$$` expressions.
 */
object FillBlankPromptFormatter {

    fun findSpans(template: String): List<FillBlankSpan> {
        if (template.isEmpty()) return emptyList()
        val spans = mutableListOf<FillBlankSpan>()
        var i = 0
        while (i < template.length) {
            val afterCode = trySkipInlineCodeSpan(template, i)
            if (afterCode > i) {
                i = afterCode
                continue
            }
            val afterMath = trySkipMathSpan(template, i)
            if (afterMath > i) {
                i = afterMath
                continue
            }

            if (i + 1 < template.length && template[i] == '{' && template[i + 1] == '{') {
                val openIdx = i
                var j = i + 2
                var closeIdx = -1
                while (j < template.length) {
                    val innerCode = trySkipInlineCodeSpan(template, j)
                    if (innerCode > j) {
                        j = innerCode
                        continue
                    }
                    val innerMath = trySkipMathSpan(template, j)
                    if (innerMath > j) {
                        j = innerMath
                        continue
                    }
                    if (j + 1 < template.length && template[j] == '{' && template[j + 1] == '{') {
                        return spans
                    }
                    if (j + 1 < template.length && template[j] == '}' && template[j + 1] == '}') {
                        closeIdx = j
                        break
                    }
                    j++
                }
                if (closeIdx < 0) return spans
                spans.add(FillBlankSpan(openIdx, closeIdx))
                i = closeIdx + 2
                continue
            }
            i++
        }
        return spans
    }

    fun formatPrompt(template: String, startNumber: Int = 1): String {
        val spans = findSpans(template)
        if (spans.isEmpty()) return template
        val sb = StringBuilder(template.length)
        var pos = 0
        spans.forEachIndexed { idx, span ->
            sb.append(template, pos, span.openIndex)
            sb.append("_____ (${startNumber + idx}) _____")
            pos = span.closeIndex + 2
        }
        if (pos < template.length) {
            sb.append(template, pos, template.length)
        }
        return sb.toString()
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

    private fun trySkipInlineCodeSpan(text: String, index: Int): Int {
        if (index < 0 || index >= text.length || text[index] != '`' || isEscaped(text, index)) return index
        var runLen = 0
        while (index + runLen < text.length && text[index + runLen] == '`') runLen++
        var j = index + runLen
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
        return index
    }

    private fun trySkipMathSpan(text: String, index: Int): Int {
        if (index < 0 || index >= text.length || text[index] != '$' || isEscaped(text, index)) return index

        // Display math: $$...$$
        if (index + 1 < text.length && text[index + 1] == '$') {
            var j = index + 2
            while (j + 1 < text.length) {
                if (text[j] == '$' && text[j + 1] == '$' && !isEscaped(text, j)) {
                    return j + 2
                }
                j++
            }
            return index
        }

        // Inline math: $...$
        if (index + 1 >= text.length || text[index + 1].isWhitespace()) return index
        var j = index + 1
        while (j < text.length) {
            if (text[j] == '\n' && j + 1 < text.length && text[j + 1] == '\n') return index
            if (text[j] == '\r' && j + 3 < text.length && text[j + 1] == '\n' && text[j + 2] == '\r' && text[j + 3] == '\n') {
                return index
            }
            if (text[j] == '$' && !isEscaped(text, j)) {
                val prevNotSpace = j > index + 1 && !text[j - 1].isWhitespace()
                val nextNotDigit = !(j + 1 < text.length && text[j + 1] in '0'..'9')
                return if (prevNotSpace && nextNotDigit) j + 1 else index
            }
            j++
        }
        return index
    }
}
