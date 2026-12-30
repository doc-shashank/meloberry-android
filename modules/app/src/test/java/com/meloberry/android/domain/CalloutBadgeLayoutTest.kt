package com.meloberry.android.domain

import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.CalloutBadgeLayout
import com.meloberry.android.domain.logic.CalloutSlotInput
import com.meloberry.android.domain.logic.DiagramCoordinateMapper
import com.meloberry.android.domain.logic.ImageDisplayBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class CalloutBadgeLayoutTest {

    @Test
    fun specPayloadParser_parsesMultiRectRelabelAndDiagramExplore() {
        val relabelJson = """
            {
              "imagePath": "assets/fig.png",
              "mode": "bank",
              "style": "solid",
              "boxes": [
                {
                  "index": 1,
                  "label": "Stasis",
                  "rect": [0.1, 0.2, 0.2, 0.08],
                  "rects": [[0.1, 0.2, 0.2, 0.08], [0.1, 0.3, 0.3, 0.08]]
                },
                {
                  "index": 2,
                  "label": "Thrombosis",
                  "rect": [0.5, 0.5, 0.2, 0.1]
                }
              ]
            }
        """.trimIndent()

        val rel = SpecPayloadParser.parseRelabel(relabelJson)
        assertEquals(2, rel.boxes.size)
        assertEquals(2, rel.boxes[0].effectiveRects().size)
        assertEquals(1, rel.boxes[1].effectiveRects().size)

        val diagJson = """
            {
              "imagePath": "assets/fig.png",
              "hotspots": [
                {
                  "index": 0,
                  "label": "Stasis",
                  "note": "Venous pooling.",
                  "rect": [0.1, 0.2, 0.2, 0.08],
                  "rects": [[0.1, 0.2, 0.2, 0.08], [0.1, 0.3, 0.3, 0.08]]
                }
              ]
            }
        """.trimIndent()

        val diag = SpecPayloadParser.parseDiagramExplore(diagJson)
        assertEquals(1, diag.hotspots.size)
        assertEquals(2, diag.hotspots[0].effectiveRects().size)
    }

    @Test
    fun findTappedHotspot_hitsSecondaryLinkedRect() {
        val bounds = ImageDisplayBounds(left = 20f, top = 20f, width = 400f, height = 200f)
        val hotspot = DiagramHotspotPayload(
            index = 1,
            label = "Stasis",
            note = "Note",
            rect = listOf(0.1, 0.1, 0.2, 0.1),
            rects = listOf(
                listOf(0.1, 0.1, 0.2, 0.1),
                listOf(0.6, 0.7, 0.2, 0.15)
            )
        )

        val hit = DiagramCoordinateMapper.findTappedHotspot(
            tapX = 20f + 0.7f * 400f,
            tapY = 20f + 0.75f * 200f,
            bounds = bounds,
            hotspots = listOf(hotspot)
        )
        assertNotNull(hit)
        assertEquals(1, hit?.index)
    }

    @Test
    fun computeLayout_separatesNeighboringBadgesAndDrawsBranchingLeaders() {
        val imageBounds = ImageDisplayBounds(left = 30f, top = 30f, width = 500f, height = 300f)
        val slots = listOf(
            CalloutSlotInput(
                id = 1,
                normalizedRects = listOf(
                    listOf(0.05, 0.10, 0.18, 0.08),
                    listOf(0.05, 0.22, 0.24, 0.08)
                )
            ),
            CalloutSlotInput(
                id = 2,
                normalizedRects = listOf(
                    listOf(0.28, 0.10, 0.18, 0.08)
                )
            )
        )

        val placements = CalloutBadgeLayout.computeLayout(
            slots = slots,
            imageBounds = imageBounds,
            stageWidth = 560f,
            stageHeight = 360f,
            badgeRadiusPx = 12f,
            offsetPx = 20f,
            minSpacingPx = 28f
        )

        assertEquals(2, placements.size)
        val p1 = placements[0]
        val p2 = placements[1]

        // Slot 1 has 2 linked rects -> 2 leader lines
        assertEquals(2, p1.leaders.size)
        assertEquals(1, p2.leaders.size)

        // Badges remain inside stage bounds and separated
        for (p in placements) {
            assertTrue(p.badgeX >= p.badgeRadius && p.badgeX <= 560f - p.badgeRadius)
            assertTrue(p.badgeY >= p.badgeRadius && p.badgeY <= 360f - p.badgeRadius)
        }
        val dist = hypot(p1.badgeX - p2.badgeX, p1.badgeY - p2.badgeY)
        assertTrue("Expected badges to stay separated, got dist=$dist", dist >= 24f)

        // Tapping directly on badge 1 returns id 1
        assertEquals(1, CalloutBadgeLayout.findTappedBadgeId(p1.badgeX, p1.badgeY, placements))
    }

    @Test
    fun computeLayout_avoidsUnmaskedTextAboveBoxAndUsesOuterWhitespace() {
        val imageBounds = ImageDisplayBounds(left = 36f, top = 28f, width = 500f, height = 400f)
        // Mirrors Virchow triad top box with unmasked text ("Inflammation") right above it
        val topBox = listOf(0.32, 0.16, 0.36, 0.08)
        val unmaskedTextAbove = listOf(0.38, 0.07, 0.24, 0.08)

        val placements = CalloutBadgeLayout.computeLayout(
            slots = listOf(CalloutSlotInput(id = 1, normalizedRects = listOf(topBox))),
            imageBounds = imageBounds,
            stageWidth = 572f,
            stageHeight = 456f,
            badgeRadiusPx = 12f,
            offsetPx = 22f,
            minSpacingPx = 28f,
            avoidNormalizedRects = listOf(unmaskedTextAbove)
        )

        assertEquals(1, placements.size)
        val p = placements.first()
        val textLeft = imageBounds.left + unmaskedTextAbove[0].toFloat() * imageBounds.width
        val textTop = imageBounds.top + unmaskedTextAbove[1].toFloat() * imageBounds.height
        val textRight = textLeft + unmaskedTextAbove[2].toFloat() * imageBounds.width
        val textBottom = textTop + unmaskedTextAbove[3].toFloat() * imageBounds.height

        val overlapsText = p.badgeX + p.badgeRadius > textLeft &&
            p.badgeX - p.badgeRadius < textRight &&
            p.badgeY + p.badgeRadius > textTop &&
            p.badgeY - p.badgeRadius < textBottom
        assertTrue("Badge should not overlap unmasked text above box", !overlapsText)
        assertEquals(1, p.leaders.size)
    }
}
