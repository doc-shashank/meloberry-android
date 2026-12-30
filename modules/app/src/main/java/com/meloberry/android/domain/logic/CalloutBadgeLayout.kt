package com.meloberry.android.domain.logic

import kotlin.math.hypot

data class CalloutSlotInput(
    val id: Int,
    val normalizedRects: List<List<Double>>
)

data class CalloutLeaderSegment(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float
)

data class CalloutBadgePlacement(
    val id: Int,
    val badgeX: Float,
    val badgeY: Float,
    val badgeRadius: Float,
    val leaders: List<CalloutLeaderSegment>
)

/**
 * Pure-Kotlin external callout badge + leader-line layout engine.
 * Places numbered badges just outside their target rect(s) inside an outer gutter
 * with mask-avoidance scoring and pairwise badge repulsion.
 */
object CalloutBadgeLayout {

    private data class PxRect(val x: Float, val y: Float, val w: Float, val h: Float)

    private class MutablePlacement(
        val id: Int,
        val pxRects: List<PxRect>,
        var cx: Float,
        var cy: Float
    )

    fun computeLayout(
        slots: List<CalloutSlotInput>,
        imageBounds: ImageDisplayBounds,
        stageWidth: Float,
        stageHeight: Float,
        badgeRadiusPx: Float = 16f,
        offsetPx: Float = 26f,
        minSpacingPx: Float = 38f
    ): List<CalloutBadgePlacement> {
        if (slots.isEmpty() || imageBounds.width <= 4f || imageBounds.height <= 4f) {
            return emptyList()
        }

        val allPxRects = mutableListOf<PxRect>()
        val slotPx = slots.map { slot ->
            val rects = slot.normalizedRects
                .filter { it.size == 4 }
                .map { r ->
                    PxRect(
                        x = imageBounds.left + r[0].toFloat() * imageBounds.width,
                        y = imageBounds.top + r[1].toFloat() * imageBounds.height,
                        w = r[2].toFloat() * imageBounds.width,
                        h = r[3].toFloat() * imageBounds.height
                    ).also { allPxRects.add(it) }
                }
            slot.id to rects
        }

        val minX = badgeRadiusPx + 2f
        val maxX = (stageWidth - badgeRadiusPx - 2f).coerceAtLeast(minX)
        val minY = badgeRadiusPx + 2f
        val maxY = (stageHeight - badgeRadiusPx - 2f).coerceAtLeast(minY)

        val placed = slotPx.map { (id, pxRects) ->
            if (pxRects.isEmpty()) {
                MutablePlacement(id, pxRects, minX, minY)
            } else {
                val primary = pxRects.minBy { it.y }
                val gx = pxRects.map { it.x + it.w * 0.5f }.average().toFloat()
                val gy = pxRects.map { it.y + it.h * 0.5f }.average().toFloat()
                val mx = primary.x + primary.w * 0.5f
                val my = primary.y + primary.h * 0.5f
                val diag = offsetPx * 0.85f

                val candidates = buildList {
                    add(mx to (primary.y - offsetPx))
                    add((primary.x - offsetPx) to my)
                    add((primary.x + primary.w + offsetPx) to my)
                    add(mx to (primary.y + primary.h + offsetPx))
                    add((primary.x - diag) to (primary.y - diag))
                    add((primary.x + primary.w + diag) to (primary.y - diag))
                    add((primary.x - diag) to (primary.y + primary.h + diag))
                    add((primary.x + primary.w + diag) to (primary.y + primary.h + diag))
                    if (pxRects.size > 1) {
                        add(gx to (primary.y - offsetPx))
                    }
                }

                var best = candidates.first()
                var bestScore = Float.POSITIVE_INFINITY
                for ((cx, cy) in candidates) {
                    var score = hypot(cx - gx, cy - gy) * 0.25f
                    if (cx < minX || cx > maxX || cy < minY || cy > maxY) {
                        score += 200f
                    }
                    for (rc in allPxRects) {
                        if (circleIntersectsRect(cx, cy, badgeRadiusPx + 2f, rc)) {
                            score += 1000f
                        }
                    }
                    val inGutter = cx < imageBounds.left ||
                        cx > imageBounds.left + imageBounds.width ||
                        cy < imageBounds.top ||
                        cy > imageBounds.top + imageBounds.height
                    if (inGutter) {
                        score -= 12f
                    }
                    if (score < bestScore) {
                        bestScore = score
                        best = cx to cy
                    }
                }

                MutablePlacement(
                    id = id,
                    pxRects = pxRects,
                    cx = best.first.coerceIn(minX, maxX),
                    cy = best.second.coerceIn(minY, maxY)
                )
            }
        }

        repeat(8) {
            for (i in placed.indices) {
                for (j in i + 1 until placed.size) {
                    val a = placed[i]
                    val b = placed[j]
                    val dx = b.cx - a.cx
                    val dy = b.cy - a.cy
                    val dist = hypot(dx, dy)
                    if (dist < minSpacingPx) {
                        val push = (minSpacingPx - dist) * 0.52f
                        val ux = if (dist > 0.001f) dx / dist else 1f
                        val uy = if (dist > 0.001f) dy / dist else 0f
                        a.cx = (a.cx - ux * push).coerceIn(minX, maxX)
                        a.cy = (a.cy - uy * push).coerceIn(minY, maxY)
                        b.cx = (b.cx + ux * push).coerceIn(minX, maxX)
                        b.cy = (b.cy + uy * push).coerceIn(minY, maxY)
                    }
                }
            }
        }

        return placed.map { p ->
            val leaders = p.pxRects.mapNotNull { rc ->
                val (ax, ay) = closestRectAnchor(p.cx, p.cy, rc)
                val dx = ax - p.cx
                val dy = ay - p.cy
                val dist = hypot(dx, dy)
                if (dist > badgeRadiusPx + 1f) {
                    val sx = p.cx + (dx / dist) * badgeRadiusPx
                    val sy = p.cy + (dy / dist) * badgeRadiusPx
                    CalloutLeaderSegment(sx, sy, ax, ay)
                } else {
                    null
                }
            }
            CalloutBadgePlacement(
                id = p.id,
                badgeX = p.cx,
                badgeY = p.cy,
                badgeRadius = badgeRadiusPx,
                leaders = leaders
            )
        }
    }

    fun findTappedBadgeId(
        tapX: Float,
        tapY: Float,
        placements: List<CalloutBadgePlacement>,
        extraTouchPx: Float = 10f
    ): Int? {
        return placements.firstOrNull { p ->
            val hitR = p.badgeRadius + extraTouchPx
            hypot(tapX - p.badgeX, tapY - p.badgeY) <= hitR
        }?.id
    }

    private fun circleIntersectsRect(cx: Float, cy: Float, r: Float, rc: PxRect): Boolean {
        val qx = cx.coerceIn(rc.x, rc.x + rc.w)
        val qy = cy.coerceIn(rc.y, rc.y + rc.h)
        val dx = cx - qx
        val dy = cy - qy
        return (dx * dx + dy * dy) < (r * r)
    }

    private fun closestRectAnchor(cx: Float, cy: Float, rc: PxRect): Pair<Float, Float> {
        val x1 = rc.x
        val y1 = rc.y
        val x2 = rc.x + rc.w
        val y2 = rc.y + rc.h
        if (cx in x1..x2 && cy in y1..y2) {
            val dL = cx - x1
            val dR = x2 - cx
            val dT = cy - y1
            val dB = y2 - cy
            return when (minOf(dL, dR, dT, dB)) {
                dL -> x1 to cy
                dR -> x2 to cy
                dT -> cx to y1
                else -> cx to y2
            }
        }
        return cx.coerceIn(x1, x2) to cy.coerceIn(y1, y2)
    }
}
