package com.meloberry.android.ui.richtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeTeXParserTest {

    @Test
    fun parsesFractionsRootsScriptsGreekAndTextCommandsIntoPureNativeAst() {
        val ast = NativeTeXParser.parse("""\frac{\sqrt{a^2 + b_1}}{\alpha \cdot \Delta} + \text{mEq/L}""")
        assertTrue(ast is TeXNode.Row)
        val children = (ast as TeXNode.Row).children
        val frac = children.filterIsInstance<TeXNode.Fraction>().single()
        assertTrue(frac.numerator is TeXNode.Sqrt || (frac.numerator is TeXNode.Row && frac.numerator.children.any { it is TeXNode.Sqrt }))

        val renderedPlain = NativeTeXParser.toAccessibleText("""\alpha + \beta \rightarrow \Delta \le \infty""")
        assertTrue(renderedPlain.contains("α"))
        assertTrue(renderedPlain.contains("β"))
        assertTrue(renderedPlain.contains("→"))
        assertTrue(renderedPlain.contains("Δ"))
        assertTrue(renderedPlain.contains("≤"))
        assertTrue(renderedPlain.contains("∞"))
    }

    @Test
    fun parsesBigOperatorsLimitsAndMalformedInputGracefullyWithoutThrowing() {
        val sumAst = NativeTeXParser.parse("""\sum_{i=1}^{n} x_i^2""")
        assertTrue(sumAst is TeXNode.Row)
        val hasScripted = (sumAst as TeXNode.Row).children.any { it is TeXNode.Scripted }
        assertTrue("Expected Scripted node for sum limits", hasScripted)

        val malformed = NativeTeXParser.parse("""\frac{unclosed \unknowncmd {a""")
        val fallback = NativeTeXParser.toAccessibleText("""\frac{unclosed""")
        assertTrue(malformed is TeXNode.Row)
        assertTrue(fallback.isNotBlank())
        assertEquals("", NativeTeXParser.toAccessibleText("   "))
    }
}
