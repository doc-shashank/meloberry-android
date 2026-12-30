package com.meloberry.android.ui.richtext

sealed class TeXNode {
    data class Row(val children: List<TeXNode>) : TeXNode()
    data class Symbol(val glyph: String, val isItalic: Boolean = false) : TeXNode()
    data class TextRun(val text: String, val bold: Boolean = false, val upright: Boolean = true) : TeXNode()
    data class Fraction(val numerator: TeXNode, val denominator: TeXNode) : TeXNode()
    data class Sqrt(val radicand: TeXNode, val index: TeXNode? = null) : TeXNode()
    data class Scripted(val base: TeXNode, val subscript: TeXNode? = null, val superscript: TeXNode? = null) : TeXNode()
    data class Operator(val symbol: String) : TeXNode()
    data class Matrix(val rows: List<List<TeXNode>>, val delimiter: String = "[") : TeXNode()
}

object NativeTeXParser {

    private val symbols = mapOf(
        // Greek lowercase
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "rho" to "ρ", "sigma" to "σ", "tau" to "τ",
        "upsilon" to "υ", "phi" to "φ", "varphi" to "ϕ", "chi" to "χ",
        "psi" to "ψ", "omega" to "ω",
        // Greek uppercase
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
        "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        // Arrows
        "rightarrow" to "→", "to" to "→", "leftarrow" to "←", "gets" to "←",
        "leftrightarrow" to "↔", "Rightarrow" to "⇒", "Leftarrow" to "⇐",
        "Leftrightarrow" to "⇔", "uparrow" to "↑", "downarrow" to "↓",
        "mapsto" to "↦", "rightleftharpoons" to "⇌",
        // Relations & operators
        "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥",
        "ne" to "≠", "neq" to "≠", "approx" to "≈", "equiv" to "≡",
        "sim" to "∼", "simeq" to "≃", "propto" to "∝",
        "pm" to "±", "mp" to "∓", "times" to "×", "cdot" to "·",
        "div" to "÷", "infty" to "∞", "partial" to "∂", "nabla" to "∇",
        "forall" to "∀", "exists" to "∃", "in" to "∈", "notin" to "∉",
        "subset" to "⊂", "subseteq" to "⊆", "supset" to "⊃", "supseteq" to "⊇",
        "cup" to "∪", "cap" to "∩", "emptyset" to "∅", "degree" to "°",
        "circ" to "∘", "prime" to "′", "dots" to "…", "ldots" to "…",
        "cdots" to "⋯", "perp" to "⊥", "parallel" to "∥", "angle" to "∠",
        "therefore" to "∴", "because" to "∵", "neg" to "¬",
        "quad" to "  ", "qquad" to "    "
    )

    private val bigOperators = mapOf(
        "sum" to "∑",
        "int" to "∫",
        "iint" to "∬",
        "oint" to "∮",
        "prod" to "∏",
        "bigcup" to "⋃",
        "bigcap" to "⋂"
    )

    private val uprightFunctions = setOf(
        "lim", "log", "ln", "exp", "sin", "cos", "tan", "cot", "sec", "csc",
        "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh", "max", "min", "sup", "inf", "det"
    )

    fun parse(tex: String): TeXNode {
        if (tex.isBlank()) return TeXNode.Row(emptyList())
        return Parser(tex).parseRow(stopAtBrace = false)
    }

    fun toAccessibleText(tex: String): String {
        if (tex.isBlank()) return ""
        return nodeToText(parse(tex)).replace(Regex("\\s+"), " ").trim()
    }

    private fun nodeToText(node: TeXNode): String = when (node) {
        is TeXNode.Row -> node.children.joinToString("") { nodeToText(it) }
        is TeXNode.Symbol -> node.glyph
        is TeXNode.TextRun -> node.text
        is TeXNode.Fraction -> "(${nodeToText(node.numerator)})/(${nodeToText(node.denominator)})"
        is TeXNode.Sqrt -> if (node.index != null) {
            "root[${nodeToText(node.index)}](${nodeToText(node.radicand)})"
        } else {
            "√(${nodeToText(node.radicand)})"
        }
        is TeXNode.Scripted -> buildString {
            append(nodeToText(node.base))
            node.subscript?.let { append("_${nodeToText(it)}") }
            node.superscript?.let { append("^${nodeToText(it)}") }
        }
        is TeXNode.Operator -> node.symbol
        is TeXNode.Matrix -> node.rows.joinToString("; ") { row ->
            row.joinToString(", ") { nodeToText(it) }
        }
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseRow(stopAtBrace: Boolean, stopToken: String? = null): TeXNode.Row {
            val items = mutableListOf<TeXNode>()

            while (pos < src.length) {
                skipWhitespace(preserveSpace = false)
                if (pos >= src.length) break
                if (stopToken != null && src.startsWith(stopToken, pos)) break

                val ch = src[pos]
                if (ch == '}') {
                    if (stopAtBrace) pos++
                    break
                }

                // Scripts attach to the preceding node cleanly (supports both x_1^2 and x^2_1).
                if (ch == '_' || ch == '^') {
                    val isSub = ch == '_'
                    pos++
                    val arg = parseGroupOrAtom()
                    val base = if (items.isNotEmpty()) items.removeAt(items.lastIndex) else TeXNode.Symbol("")
                    val merged = when (base) {
                        is TeXNode.Scripted -> if (isSub) base.copy(subscript = arg) else base.copy(superscript = arg)
                        else -> if (isSub) TeXNode.Scripted(base, subscript = arg) else TeXNode.Scripted(base, superscript = arg)
                    }
                    items.add(merged)
                    continue
                }

                val atom = parseGroupOrAtom()
                items.add(atom)
            }

            return TeXNode.Row(items)
        }

        private fun parseGroupOrAtom(): TeXNode {
            skipWhitespace(preserveSpace = false)
            if (pos >= src.length) return TeXNode.Symbol("")

            val ch = src[pos]
            return when {
                ch == '{' -> {
                    pos++
                    parseRow(stopAtBrace = true)
                }
                ch == '\\' -> parseCommand()
                ch == ' ' || ch == '\t' || ch == '\n' -> {
                    pos++
                    TeXNode.Symbol(" ")
                }
                ch.isLetter() -> {
                    pos++
                    TeXNode.Symbol(ch.toString(), isItalic = true)
                }
                ch.isDigit() -> {
                    val start = pos
                    while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                    TeXNode.TextRun(src.substring(start, pos), upright = true)
                }
                ch in charArrayOf('+', '-', '=', '<', '>', ',', ';', ':', '(', ')', '[', ']', '/', '|', '!', '?', '.') -> {
                    pos++
                    val spaced = when (ch) {
                        '+' -> " + "
                        '-' -> " − "
                        '=' -> " = "
                        '<' -> " < "
                        '>' -> " > "
                        else -> ch.toString()
                    }
                    TeXNode.Symbol(spaced, isItalic = false)
                }
                else -> {
                    pos++
                    TeXNode.Symbol(ch.toString(), isItalic = false)
                }
            }
        }

        private fun parseCommand(): TeXNode {
            pos++ // skip '\'
            if (pos >= src.length) return TeXNode.Symbol("")

            val first = src[pos]
            if (!first.isLetter()) {
                pos++
                return when (first) {
                    ',', ';', ':' -> TeXNode.Symbol(" ")
                    '!' -> TeXNode.Symbol("")
                    '{', '}', '$', '%', '&', '#', '_' -> TeXNode.TextRun(first.toString())
                    '\\' -> TeXNode.Symbol(" ")
                    else -> TeXNode.Symbol(first.toString())
                }
            }

            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            val cmd = src.substring(start, pos)

            return when (cmd) {
                "frac", "dfrac", "tfrac" -> {
                    val num = parseGroupOrAtom()
                    val den = parseGroupOrAtom()
                    TeXNode.Fraction(num, den)
                }
                "sqrt" -> {
                    skipWhitespace(preserveSpace = false)
                    var index: TeXNode? = null
                    if (pos < src.length && src[pos] == '[') {
                        pos++
                        val idxEnd = src.indexOf(']', pos)
                        if (idxEnd >= pos) {
                            index = Parser(src.substring(pos, idxEnd)).parseRow(stopAtBrace = false)
                            pos = idxEnd + 1
                        }
                    }
                    val radicand = parseGroupOrAtom()
                    TeXNode.Sqrt(radicand, index)
                }
                "text", "textrm", "mathrm" -> {
                    TeXNode.TextRun(readRawBracedText(), bold = false, upright = true)
                }
                "mathbf", "textbf" -> {
                    TeXNode.TextRun(readRawBracedText(), bold = true, upright = true)
                }
                "mathit", "textit" -> {
                    TeXNode.TextRun(readRawBracedText(), bold = false, upright = false)
                }
                "left", "right" -> {
                    skipWhitespace(preserveSpace = false)
                    if (pos < src.length) {
                        val delim = src[pos]
                        if (delim == '.') {
                            pos++
                            TeXNode.Symbol("")
                        } else if (delim == '\\') {
                            parseCommand()
                        } else {
                            pos++
                            TeXNode.Symbol(delim.toString())
                        }
                    } else {
                        TeXNode.Symbol("")
                    }
                }
                "begin" -> {
                    val env = readRawBracedText().trim()
                    parseEnvironment(env)
                }
                else -> {
                    bigOperators[cmd]?.let { return TeXNode.Operator(it) }
                    if (cmd in uprightFunctions) return TeXNode.Operator(cmd)
                    symbols[cmd]?.let { sym ->
                        val padded = if (cmd in setOf("rightarrow", "to", "leftarrow", "gets", "leftrightarrow", "Rightarrow", "Leftarrow", "Leftrightarrow", "le", "leq", "ge", "geq", "ne", "neq", "approx", "equiv", "pm", "mp", "times", "cdot", "div", "in", "notin", "subset", "subseteq", "cup", "cap")) {
                            " $sym "
                        } else {
                            sym
                        }
                        return TeXNode.Symbol(padded, isItalic = false)
                    }
                    // Graceful fallback for unknown commands: preserve label text without crashing.
                    TeXNode.TextRun(cmd, upright = true)
                }
            }
        }

        private fun parseEnvironment(env: String): TeXNode {
            val endTag = "\\end{$env}"
            val endIdx = src.indexOf(endTag, pos)
            val body = if (endIdx >= pos) {
                val slice = src.substring(pos, endIdx)
                pos = endIdx + endTag.length
                slice
            } else {
                val slice = src.substring(pos)
                pos = src.length
                slice
            }

            val delim = when (env) {
                "pmatrix" -> "("
                "vmatrix" -> "|"
                "cases" -> "{"
                else -> "["
            }

            val rows = body.split("""\\""")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { rowStr ->
                    rowStr.split('&').map { cell -> Parser(cell.trim()).parseRow(stopAtBrace = false) }
                }
            return TeXNode.Matrix(rows = rows, delimiter = delim)
        }

        private fun readRawBracedText(): String {
            skipWhitespace(preserveSpace = false)
            if (pos >= src.length) return ""
            if (src[pos] != '{') {
                return src[pos++].toString()
            }
            pos++ // skip '{'
            val start = pos
            var depth = 1
            while (pos < src.length && depth > 0) {
                when (src[pos]) {
                    '{' -> depth++
                    '}' -> depth--
                }
                if (depth > 0) pos++
            }
            val result = src.substring(start, pos)
            if (pos < src.length && src[pos] == '}') pos++
            return result
        }

        private fun skipWhitespace(preserveSpace: Boolean) {
            if (preserveSpace) return
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
