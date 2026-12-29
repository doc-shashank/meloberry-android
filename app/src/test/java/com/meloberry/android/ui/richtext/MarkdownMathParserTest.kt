package com.meloberry.android.ui.richtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownMathParserTest {

    @Test
    fun parsesInlineAndDisplayMathWithoutBreakingEscapedDollarsOrCodeBlocks() {
        val md = """
            # Hemodynamics

            Cardiac output is ${'$'}CO = HR \times SV${'$'} and costs \$100 to \$200.

            $${'$'}
            \frac{P_1 - P_2}{R} = Q
            $${'$'}

            Inline code `${'$'}HOME` stays literal.

            ```bash
            echo ${'$'}HOME ${'$'}PATH
            ```

            - First bullet with **bold**
            - Second bullet
        """.trimIndent()

        val blocks = MarkdownMathParser.parse(md)

        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 1 && it.text.contains("Hemodynamics") })

        val paragraph = blocks.filterIsInstance<MarkdownBlock.Paragraph>().first()
        assertTrue(paragraph.segments.any { it is InlineSegment.InlineMath && it.tex == """CO = HR \times SV""" })
        val fullPlain = paragraph.segments.filterIsInstance<InlineSegment.Text>().joinToString("") { it.text }
        assertTrue("Escaped dollars must remain literal: $fullPlain", fullPlain.contains("$100") && fullPlain.contains("$200"))

        val displayMath = blocks.filterIsInstance<MarkdownBlock.DisplayMath>().single()
        assertTrue(displayMath.tex.contains("""\frac{P_1 - P_2}{R} = Q"""))

        val codeBlock = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().single()
        assertEquals("bash", codeBlock.language)
        assertTrue(codeBlock.code.contains("\$HOME"))

        val codeParagraph = blocks.filterIsInstance<MarkdownBlock.Paragraph>()
            .first { p -> p.segments.any { it is InlineSegment.InlineCode && it.code == "\$HOME" } }
        assertTrue(codeParagraph.segments.none { it is InlineSegment.InlineMath })

        val listBlock = blocks.filterIsInstance<MarkdownBlock.BulletList>().single()
        assertEquals(2, listBlock.items.size)
    }

    @Test
    fun parsesBlockquotesAndOrderedLists() {
        val md = """
            > Clinical pearl: watch for hyperkalemia.

            1. Measure serum K+
            2. Obtain 12-lead ECG
        """.trimIndent()

        val blocks = MarkdownMathParser.parse(md)
        assertTrue(blocks.any { it is MarkdownBlock.Blockquote })
        val ordered = blocks.filterIsInstance<MarkdownBlock.OrderedList>().single()
        assertEquals(2, ordered.items.size)
    }
}
