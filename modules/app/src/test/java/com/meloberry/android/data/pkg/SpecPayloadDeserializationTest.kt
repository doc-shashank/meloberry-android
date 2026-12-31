package com.meloberry.android.data.pkg

import com.meloberry.android.data.model.SpecPayloadParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecPayloadDeserializationTest {

    @Test
    fun deserializesAllStructuredContentSpecPayloadsMatchingDesktopWireFormat() {
        val parser = SpecPayloadParser

        val ar = parser.parseAssertionReason(
            """{"assertion":"A","reason":"R","answer":"a","scheme":"classic5","explanation":"Exp"}"""
        )
        assertEquals("A", ar.assertion)
        assertEquals("a", ar.answer)

        val classify = parser.parseClassify(
            """{"title":"Organelles","buckets":[{"bucketId":1,"name":"Single"},{"bucketId":2,"name":"Double"}],"items":[{"itemId":10,"bucketId":2,"text":"Mitochondria"}],"explanation":null}"""
        )
        assertEquals(2, classify.buckets.size)
        assertEquals("Mitochondria", classify.items[0].text)

        val diagram = parser.parseDiagramExplore(
            """{"imagePath":"assets/fig1.png","title":"Nephron","caption":"Key segments","hotspots":[{"index":1,"label":"PCT","note":"Reabsorption","rect":[0.1,0.2,0.3,0.4]}]}"""
        )
        assertEquals("assets/fig1.png", diagram.imagePath)
        assertEquals(4, diagram.hotspots[0].rect.size)

        val diff = parser.parseDiff(
            """{"mode":"fill","title":"T1 vs T2","bank":true,"fuzzy":true,"caseSensitive":false,"allowNoError":false,"headers":["Feature","T1","T2"],"alignments":["left","left","left"],"rows":[["Onset","Young","Older"]],"specialCells":[{"rowIndex":0,"colIndex":1,"rawText":"{{Young}}","isBlank":true,"blankAnswers":["Young"],"isError":false,"wrongText":null,"corrections":null}],"explanation":null}"""
        )
        assertEquals("fill", diff.mode)
        assertTrue(diff.specialCells[0].isBlank)

        val fill = parser.parseFillBlank(
            """{"text":"The {{1}} pumps blood.","blanks":[{"index":1,"answers":["heart","LV"]}],"fuzzy":true,"caseSensitive":false,"explanation":"Pump"}"""
        )
        assertEquals(1, fill.blanks.size)
        assertEquals(listOf("heart", "LV"), fill.blanks[0].answers)

        val match = parser.parseMatch(
            """{"title":"Enzymes","pairs":[{"pairId":1,"left":"Hexokinase","right":"Glycolysis"}],"distractors":["Urea"],"explanation":null}"""
        )
        assertEquals("Hexokinase", match.pairs[0].left)
        assertEquals(listOf("Urea"), match.distractors.map { it.text })

        val mech = parser.parseMechanism(
            """{"title":"RAAS","steps":[{"stepId":1,"orderGroup":1,"text":"Renin release","isDistractor":false},{"stepId":2,"orderGroup":0,"text":"Insulin surge","isDistractor":true}],"explanation":null}"""
        )
        assertEquals(2, mech.steps.size)
        assertFalse(mech.steps[0].isDistractor)
        assertTrue(mech.steps[1].isDistractor)

        val numeric = parser.parseNumeric(
            """{"prompt":"Normal serum Na+?","answer":140.0,"tolerance":5.0,"toleranceMode":"absolute","unit":"mEq/L","placeholder":"140","explanation":null}"""
        )
        assertEquals(140.0, numeric.answer, 0.001)
        assertEquals("mEq/L", numeric.unit)

        val relabel = parser.parseRelabel(
            """{"imagePath":"assets/brain.png","prompt":"Label lobes","mode":"bank","style":"mask","boxes":[{"index":1,"label":"Frontal","aliases":["Frontal lobe"],"rect":[0.2,0.1,0.3,0.2]}],"distractors":["Pons"],"fuzzy":true,"caseSensitive":false,"explanation":null}"""
        )
        assertEquals("Frontal", relabel.boxes[0].label)
        assertEquals(listOf("Pons"), relabel.distractors)

        val reveal = parser.parseReveal(
            """{"title":"Steps","showFirst":true,"steps":[{"index":0,"heading":"Step 1","body":"Body 1"}]}"""
        )
        assertTrue(reveal.showFirst)
        assertEquals("Step 1", reveal.steps[0].heading)

        val spot = parser.parseSpotError(
            """{"text":"Blood enters LV via tricuspid valve.","segments":[{"spanIndex":0,"text":"tricuspid","isCandidate":true,"isError":true,"corrections":["mitral"]}],"requireFix":true,"allowNoError":true,"noError":false,"explanation":null}"""
        )
        assertTrue(spot.requireFix)
        assertEquals(listOf("mitral"), spot.segments[0].corrections)

        val table = parser.parseTable(
            """{"title":"Electrolytes","caption":"Normal ranges","stickyFirstCol":true,"hideableCols":[2],"headers":["Ion","Range","Note"],"alignments":["left","right","left"],"rows":[["Na+","135-145","ECF"]],"footnote":"mEq/L"}"""
        )
        assertTrue(table.stickyFirstCol)
        assertEquals(listOf(2), table.hideableCols)
    }
}
