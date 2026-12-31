package com.meloberry.android.domain.logic

import kotlin.math.min

enum class RecallMatchVerdict {
    EXACT,
    FUZZY,
    WRONG
}

/**
 * Pure-Kotlin mirror of Desktop WebApp `questions/recall-utils.js`.
 */
object RecallMatcher {
    private val GREEK_CHAR_MAP: Map<Char, String> = mapOf(
        'α' to "alpha", 'β' to "beta", 'γ' to "gamma", 'δ' to "delta", 'ε' to "epsilon", 'ϵ' to "epsilon",
        'ζ' to "zeta", 'η' to "eta", 'θ' to "theta", 'ϑ' to "theta", 'ι' to "iota", 'κ' to "kappa",
        'λ' to "lambda", 'μ' to "mu", 'µ' to "mu", 'ν' to "nu", 'ξ' to "xi", 'ο' to "omicron", 'π' to "pi",
        'ρ' to "rho", 'σ' to "sigma", 'ς' to "sigma", 'τ' to "tau", 'υ' to "upsilon", 'φ' to "phi", 'ϕ' to "phi",
        'χ' to "chi", 'ψ' to "psi", 'ω' to "omega",
        'Α' to "Alpha", 'Β' to "Beta", 'Γ' to "Gamma", 'Δ' to "Delta", 'Ε' to "Epsilon",
        'Ζ' to "Zeta", 'Η' to "Eta", 'Θ' to "Theta", 'Ι' to "Iota", 'Κ' to "Kappa",
        'Λ' to "Lambda", 'Μ' to "Mu", 'Ν' to "Nu", 'Ξ' to "Xi", 'Ο' to "Omicron", 'Π' to "Pi",
        'Ρ' to "Rho", 'Σ' to "Sigma", 'Τ' to "Tau", 'Υ' to "Upsilon", 'Φ' to "Phi",
        'Χ' to "Chi", 'Ψ' to "Psi", 'Ω' to "Omega"
    )

    private val WHITESPACE_RE = Regex("""\s+""")
    private val UNICODE_DASH_RE = Regex("""[‐‑‒–—−]""")
    private val PUNCT_RE = Regex("""[,.;:()]""")
    private val COMPACT_STRIP_RE = Regex("""[-\s]""")

    fun normalize(raw: String?, caseSensitive: Boolean): String {
        var s = raw.orEmpty().trim().replace(WHITESPACE_RE, " ")
        if (!caseSensitive) {
            s = s.lowercase()
        }
        val sb = StringBuilder(s.length)
        for (ch in s) {
            val greek = GREEK_CHAR_MAP[ch]
            if (greek != null) {
                sb.append(if (caseSensitive) greek else greek.lowercase())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
            .replace(UNICODE_DASH_RE, "-")
            .replace(PUNCT_RE, " ")
            .replace(WHITESPACE_RE, " ")
            .trim()
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = min(
                    min(curr[j] + 1, prev[j + 1] + 1),
                    prev[j] + cost
                )
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    fun evaluate(
        userInput: String?,
        acceptedAnswers: List<String>,
        fuzzy: Boolean,
        caseSensitive: Boolean
    ): RecallMatchVerdict {
        val uNorm = normalize(userInput, caseSensitive)
        if (uNorm.isEmpty()) return RecallMatchVerdict.WRONG
        val uCompact = uNorm.replace(COMPACT_STRIP_RE, "")

        for (ans in acceptedAnswers) {
            val aNorm = normalize(ans, caseSensitive)
            if (aNorm.isEmpty()) continue
            if (uNorm == aNorm || uCompact == aNorm.replace(COMPACT_STRIP_RE, "")) {
                return RecallMatchVerdict.EXACT
            }
        }

        if (fuzzy) {
            for (ans in acceptedAnswers) {
                val aNorm = normalize(ans, caseSensitive)
                if (aNorm.isEmpty()) continue
                if (aNorm.length >= 6 && levenshtein(uNorm, aNorm) <= 1) {
                    return RecallMatchVerdict.FUZZY
                }
                val aCompact = aNorm.replace(COMPACT_STRIP_RE, "")
                if (aCompact.length >= 6 && levenshtein(uCompact, aCompact) <= 1) {
                    return RecallMatchVerdict.FUZZY
                }
            }
        }

        return RecallMatchVerdict.WRONG
    }

    fun isMatch(
        userInput: String?,
        acceptedAnswers: List<String>,
        fuzzy: Boolean,
        caseSensitive: Boolean
    ): Boolean = evaluate(userInput, acceptedAnswers, fuzzy, caseSensitive) != RecallMatchVerdict.WRONG
}
