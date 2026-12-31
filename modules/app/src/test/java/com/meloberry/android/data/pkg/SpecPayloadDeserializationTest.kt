package com.meloberry.android.data.pkg

import com.meloberry.android.data.model.MatchDistractorPayload
import com.meloberry.android.data.model.SpecPayloadParser
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecPayloadDeserializationTest {

    @Test
    fun deserializesAllStructuredContentSpecPayloadsMatchingExactDesktopWireFormat() {
        val parser = SpecPayloadParser

        // 1. Assertion-Reason: canonical Desktop 4opt / 5opt codes + imagePath + customOptions
        val ar4 = parser.parseAssertionReason(
            """{"assertion":"Loop diuretics cause hypokalemia.","reason":"They inhibit NKCC2 in the thick ascending limb.","answer":"both-explain","scheme":"4opt","explanation":"Both true and R explains A.","imagePath":"assets/nephron_tal.png","customOptions":null}"""
        )
        assertEquals("both-explain", ar4.answer)
        assertEquals("4opt", ar4.scheme)
        assertEquals("assets/nephron_tal.png", ar4.imagePath)

        val ar5Custom = parser.parseAssertionReason(
            """{"assertion":"A","reason":"R","answer":"both-false","scheme":"5opt","explanation":null,"imagePath":null,"customOptions":[{"code":"opt-1","label":"Custom **1**"},{"code":"opt-2","label":"Custom **2**"}]}"""
        )
        assertEquals("both-false", ar5Custom.answer)
        assertEquals("5opt", ar5Custom.scheme)
        assertEquals(2, ar5Custom.customOptions?.size)
        assertEquals("opt-1", ar5Custom.customOptions?.first()?.code)

        // 2. Classify: text + image items + distractor (bucketId = null, isDistractor = true)
        val classify = parser.parseClassify(
            """{"title":"Organelles","buckets":[{"bucketId":1,"name":"Single"},{"bucketId":2,"name":"Double"}],"items":[{"itemId":10,"bucketId":2,"text":"Mitochondria","imagePath":"assets/mito.png","isDistractor":false},{"itemId":11,"bucketId":null,"text":"Ribosome","imagePath":null,"isDistractor":true}],"explanation":null,"shuffleBank":false}"""
        )
        assertEquals(2, classify.buckets.size)
        assertEquals("assets/mito.png", classify.items[0].imagePath)
        assertTrue(classify.items[1].isDistractor)
        assertNull(classify.items[1].bucketId)
        assertFalse(classify.shuffleBank)

        // 3. DiagramExplore: 0-based Desktop hotspot indices + avoidRects
        val diagram = parser.parseDiagramExplore(
            """{"imagePath":"assets/fig1.png","title":"Nephron","caption":"Key segments","hotspots":[{"index":0,"label":"PCT","note":"Reabsorption","rect":[0.1,0.2,0.3,0.4],"rects":null,"masks":null}],"masksPath":null,"avoidRects":[[0.0,0.0,0.2,0.1]]}"""
        )
        assertEquals("assets/fig1.png", diagram.imagePath)
        assertEquals(0, diagram.hotspots[0].index)
        assertEquals(1, diagram.avoidRects?.size)

        // 4. Diff: canonical modes fill / spot-wrong / rearrange + blankSlots + distractors + requireFix + shuffleBank
        val diffFill = parser.parseDiff(
            """{"mode":"fill","title":"T1 vs T2","bank":true,"fuzzy":true,"caseSensitive":false,"allowNoError":false,"headers":["Feature","T1","T2"],"alignments":["left","left","left"],"rows":[["Onset","{{Young}} and {{Acute}}","{{Older}}"]],"specialCells":[{"rowIndex":0,"colIndex":1,"rawText":"{{Young}} and {{Acute}}","isBlank":true,"blankAnswers":["Young"],"isError":false,"wrongText":null,"corrections":null,"blankSlots":[{"index":1,"answers":["Young","Childhood"]},{"index":2,"answers":["Acute"]}]}],"explanation":null,"placeholder":"Type here","distractors":["Subacute"],"requireFix":false,"shuffleBank":false}"""
        )
        assertEquals("fill", diffFill.mode)
        assertEquals(2, diffFill.specialCells[0].blankSlots?.size)
        assertEquals(listOf("Subacute"), diffFill.distractors)
        assertEquals("Type here", diffFill.placeholder)
        assertFalse(diffFill.shuffleBank)

        val diffSpotWrong = parser.parseDiff(
            """{"mode":"spot-wrong","title":"Errors","bank":false,"fuzzy":true,"caseSensitive":false,"allowNoError":true,"headers":["Feature","T1"],"alignments":["left","left"],"rows":[["C-peptide","~~High~~ -> Low | Absent"]],"specialCells":[{"rowIndex":0,"colIndex":1,"rawText":"~~High~~ -> Low | Absent","isBlank":false,"blankAnswers":null,"isError":true,"wrongText":"High","corrections":["Low","Absent"],"blankSlots":null}],"explanation":null,"placeholder":null,"distractors":null,"requireFix":true,"shuffleBank":true}"""
        )
        assertEquals("spot-wrong", diffSpotWrong.mode)
        assertTrue(diffSpotWrong.requireFix)
        assertEquals("High", diffSpotWrong.specialCells[0].wrongText)

        val diffRearrange = parser.parseDiff(
            """{"mode":"rearrange","title":"Match columns","bank":false,"fuzzy":true,"caseSensitive":false,"allowNoError":false,"headers":["Feature","Sympathetic","Parasympathetic"],"alignments":["left","left","left"],"rows":[["Pupil","Dilates","Constricts"]],"specialCells":[],"explanation":null,"placeholder":null,"distractors":null,"requireFix":false,"shuffleBank":true}"""
        )
        assertEquals("rearrange", diffRearrange.mode)

        // 5. FillBlank: raw Desktop {{answer | alias}} template + imagePath + placeholder
        val fill = parser.parseFillBlank(
            """{"text":"The {{heart | LV}} pumps blood.","blanks":[{"index":1,"answers":["heart","LV"]}],"fuzzy":true,"caseSensitive":false,"explanation":"Pump","placeholder":"Organ","imagePath":"assets/heart.png"}"""
        )
        assertEquals("The {{heart | LV}} pumps blood.", fill.text)
        assertEquals("assets/heart.png", fill.imagePath)
        assertEquals("Organ", fill.placeholder)
        assertEquals(listOf("heart", "LV"), fill.blanks[0].answers)

        // 6. Match: text & image pairs + string & object distractors
        val match = parser.parseMatch(
            """{"title":"Enzymes","pairs":[{"pairId":1,"left":"Hexokinase","right":"Glycolysis","leftImagePath":null,"rightImagePath":null},{"pairId":2,"left":null,"right":null,"leftImagePath":"assets/l2.png","rightImagePath":"assets/r2.png"}],"distractors":["Urea",{"text":"Ketogenesis","imagePath":"assets/ketone.png"},{"imagePath":"assets/dist_only.png"}],"explanation":null,"leftHeader":"Enzyme","rightHeader":"Pathway","shuffleBank":false}"""
        )
        assertEquals("Hexokinase", match.pairs[0].left)
        assertEquals("assets/r2.png", match.pairs[1].rightImagePath)
        assertEquals(3, match.distractors.size)
        assertEquals("Urea", match.distractors[0].text)
        assertNull(match.distractors[0].imagePath)
        assertEquals("assets/ketone.png", match.distractors[1].imagePath)
        assertEquals("assets/dist_only.png", match.distractors[2].imagePath)

        // 7. Mechanism: imagePath + showTargetCount + shuffleBank
        val mech = parser.parseMechanism(
            """{"title":"RAAS","steps":[{"stepId":1,"orderGroup":1,"text":"Renin release","isDistractor":false},{"stepId":2,"orderGroup":0,"text":"Insulin surge","isDistractor":true}],"explanation":null,"imagePath":"assets/raas.png","showTargetCount":true,"shuffleBank":false}"""
        )
        assertEquals("assets/raas.png", mech.imagePath)
        assertTrue(mech.showTargetCount)
        assertFalse(mech.shuffleBank)

        // 8. Numeric
        val numeric = parser.parseNumeric(
            """{"prompt":"Normal serum Na+?","answer":140.0,"tolerance":5.0,"toleranceMode":"absolute","unit":"mEq/L","placeholder":"140","imagePath":"assets/na.png","explanation":null,"unitAliases":["mmol/L"],"imagePosition":"below"}"""
        )
        assertEquals(140.0, numeric.answer, 0.001)
        assertEquals("below", numeric.imagePosition)
        assertEquals(listOf("mmol/L"), numeric.unitAliases)

        // 9. Relabel: canonical modes reveal/bank/recall + styles solid/blur/pixelate/whiteout + uniformMaskWidth + shuffleBank
        val relabel = parser.parseRelabel(
            """{"imagePath":"assets/brain.png","prompt":"Label lobes","mode":"recall","style":"whiteout","boxes":[{"index":1,"label":"Frontal","aliases":["Frontal lobe"],"rect":[0.2,0.1,0.3,0.2],"rects":null}],"distractors":["Pons"],"fuzzy":true,"caseSensitive":false,"explanation":null,"masksPath":null,"include":null,"avoidRects":null,"uniformMaskWidth":true,"shuffleBank":false}"""
        )
        assertEquals("recall", relabel.mode)
        assertEquals("whiteout", relabel.style)
        assertTrue(relabel.uniformMaskWidth)
        assertFalse(relabel.shuffleBank)

        // 10. Reveal
        val reveal = parser.parseReveal(
            """{"title":"Steps","showFirst":true,"steps":[{"index":0,"heading":"Step 1","body":"Body 1"}]}"""
        )
        assertTrue(reveal.showFirst)
        assertEquals("Step 1", reveal.steps[0].heading)

        // 11. SpotError: exact Desktop PayloadCodec.Serialize output has "spanIndex": null for plain-text segments
        val spot = parser.parseSpotError(
            """{"text":"Blood enters [LV] via [~~tricuspid~~ -> mitral] valve.","segments":[{"spanIndex":null,"text":"Blood enters ","isCandidate":false,"isError":false,"corrections":null},{"spanIndex":0,"text":"LV","isCandidate":true,"isError":false,"corrections":null},{"spanIndex":null,"text":" via ","isCandidate":false,"isError":false,"corrections":null},{"spanIndex":1,"text":"tricuspid","isCandidate":true,"isError":true,"corrections":["mitral"]},{"spanIndex":null,"text":" valve.","isCandidate":false,"isError":false,"corrections":null}],"requireFix":true,"allowNoError":true,"noError":false,"explanation":null,"imagePath":"assets/valves.png"}"""
        )
        assertEquals(5, spot.segments.size)
        assertNull(spot.segments[0].spanIndex)
        assertEquals(1, spot.segments[3].spanIndex)
        assertEquals(listOf("mitral"), spot.segments[3].corrections)
        assertEquals("assets/valves.png", spot.imagePath)

        // 12. Table
        val table = parser.parseTable(
            """{"title":"Electrolytes","caption":"Normal ranges","stickyFirstCol":true,"hideableCols":[2,3],"headers":["Ion","Range","Note"],"alignments":["left","right","left"],"rows":[["Na+","135-145","ECF"]],"footnote":"mEq/L"}"""
        )
        assertTrue(table.stickyFirstCol)
        assertEquals(listOf(2, 3), table.hideableCols)
    }

    @Test
    fun canonicalPayloadDefaults_matchDesktopSpec() {
        val arDefault = SpecPayloadParser.parseAssertionReason("{}")
        assertEquals("both-explain", arDefault.answer)
        assertEquals("4opt", arDefault.scheme)

        val diffDefault = SpecPayloadParser.parseDiff("{}")
        assertEquals("fill", diffDefault.mode)

        val relabelDefault = SpecPayloadParser.parseRelabel("{}")
        assertEquals("solid", relabelDefault.style)
    }

    @Test
    fun matchDistractorSerializer_roundTripsTextAndImagePath() {
        val textOnly = MatchDistractorPayload(text = "Urea", imagePath = null)
        val encodedText = SpecPayloadParser.json.encodeToString(textOnly)
        assertEquals("\"Urea\"", encodedText)
        assertEquals(textOnly, SpecPayloadParser.json.decodeFromString<MatchDistractorPayload>(encodedText))

        val withImage = MatchDistractorPayload(text = "Ketone", imagePath = "assets/ketone.png")
        val encodedObj = SpecPayloadParser.json.encodeToString(withImage)
        val decodedObj = SpecPayloadParser.json.decodeFromString<MatchDistractorPayload>(encodedObj)
        assertEquals("Ketone", decodedObj.text)
        assertEquals("assets/ketone.png", decodedObj.imagePath)

        val imageOnly = MatchDistractorPayload(text = null, imagePath = "assets/only.png")
        val encodedImgOnly = SpecPayloadParser.json.encodeToString(imageOnly)
        val decodedImgOnly = SpecPayloadParser.json.decodeFromString<MatchDistractorPayload>(encodedImgOnly)
        assertNull(decodedImgOnly.text)
        assertEquals("assets/only.png", decodedImgOnly.imagePath)
    }
}
