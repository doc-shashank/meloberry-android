package com.meloberry.android.domain.logic

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class CalloutSlotInput(
    val id: Int,
    val normalizedRects: List<List<Double>>
)

data class CalloutPoint(
    val x: Float,
    val y: Float
)

data class CalloutLeaderPath(
    val points: List<CalloutPoint>
) {
    val start: CalloutPoint get() = points.first()
    val end: CalloutPoint get() = points.last()
}

data class CalloutBadgePlacement(
    val id: Int,
    val badgeX: Float,
    val badgeY: Float,
    val badgeRadius: Float,
    val leaders: List<CalloutLeaderPath>
)

/**
 * Pure-Kotlin external callout badge + bent/elbowed leader-line layout engine.
 * Strongly prefers outer article/margin whitespace, avoids unmasked text boxes
 * (avoidNormalizedRects) and other mask boxes, and routes bent/angled leader paths
 * around text obstacles.
 */
object CalloutBadgeLayout {

    private data class PxRect(val x: Float, val y: Float, val w: Float, val h: Float)

    private data class SlotRectEntry(val id: Int, val rc: PxRect)

    private data class RoutedLeader(val points: List<CalloutPoint>, val cost: Float)

    private class MutablePlacement(
        val id: Int,
        val pxRects: List<PxRect>,
        val foreignRects: List<PxRect>,
        var cx: Float,
        var cy: Float
    )

    fun computeLayout(
        slots: List<CalloutSlotInput>,
        imageBounds: ImageDisplayBounds,
        stageWidth: Float,
        stageHeight: Float,
        badgeRadiusPx: Float = 16f,
        offsetPx: Float = 24f,
        minSpacingPx: Float = 38f,
        avoidNormalizedRects: List<List<Double>> = emptyList()
    ): List<CalloutBadgePlacement> {
        if (slots.isEmpty() || imageBounds.width <= 4f || imageBounds.height <= 4f) {
            return emptyList()
        }

        val allSlotRects = mutableListOf<SlotRectEntry>()
        val slotPx = slots.map { slot ->
            val rects = slot.normalizedRects
                .filter { it.size == 4 }
                .map { r ->
                    PxRect(
                        x = imageBounds.left + r[0].toFloat() * imageBounds.width,
                        y = imageBounds.top + r[1].toFloat() * imageBounds.height,
                        w = r[2].toFloat() * imageBounds.width,
                        h = r[3].toFloat() * imageBounds.height
                    ).also { allSlotRects.add(SlotRectEntry(slot.id, it)) }
                }
            slot.id to rects
        }

        val avoidPxRects = avoidNormalizedRects
            .filter { it.size == 4 }
            .map { r ->
                PxRect(
                    x = imageBounds.left + r[0].toFloat() * imageBounds.width - 3f,
                    y = imageBounds.top + r[1].toFloat() * imageBounds.height - 3f,
                    w = r[2].toFloat() * imageBounds.width + 6f,
                    h = r[3].toFloat() * imageBounds.height + 6f
                )
            }

        val minX = badgeRadiusPx + 2f
        val maxX = (stageWidth - badgeRadiusPx - 2f).coerceAtLeast(minX)
        val minY = badgeRadiusPx + 2f
        val maxY = (stageHeight - badgeRadiusPx - 2f).coerceAtLeast(minY)

        val imgRight = imageBounds.left + imageBounds.width
        val imgBottom = imageBounds.top + imageBounds.height
        val leftGutterX = (imageBounds.left * 0.5f).coerceIn(minX, maxX)
        val rightGutterX = (imgRight + (stageWidth - imgRight) * 0.5f).coerceIn(minX, maxX)
        val topGutterY = (imageBounds.top * 0.5f).coerceIn(minY, maxY)
        val botGutterY = (imgBottom + (stageHeight - imgBottom) * 0.5f).coerceIn(minY, maxY)

        val placed = slotPx.map { (id, pxRects) ->
            val foreignRects = allSlotRects.filter { it.id != id }.map { it.rc }
            if (pxRects.isEmpty()) {
                MutablePlacement(id, pxRects, foreignRects, minX, minY)
            } else {
                val primary = pxRects.minBy { it.y }
                val bx1 = pxRects.minOf { it.x }
                val by1 = pxRects.minOf { it.y }
                val bx2 = pxRects.maxOf { it.x + it.w }
                val gx = pxRects.map { it.x + it.w * 0.5f }.average().toFloat()
                val gy = pxRects.map { it.y + it.h * 0.5f }.average().toFloat()
                val pmx = primary.x + primary.w * 0.5f
                val pmy = primary.y + primary.h * 0.5f
                val diag = offsetPx * 0.85f

                val candidates = listOf(
                    // Outer article/margin whitespace candidates (preferred)
                    CalloutPoint(leftGutterX, gy.coerceIn(imageBounds.top + 6f, (imgBottom - 6f).coerceAtLeast(imageBounds.top + 6f))),
                    CalloutPoint(leftGutterX, (by1 + 10f).coerceIn(imageBounds.top + 6f, (imgBottom - 6f).coerceAtLeast(imageBounds.top + 6f))),
                    CalloutPoint(rightGutterX, gy.coerceIn(imageBounds.top + 6f, (imgBottom - 6f).coerceAtLeast(imageBounds.top + 6f))),
                    CalloutPoint(rightGutterX, (by1 + 10f).coerceIn(imageBounds.top + 6f, (imgBottom - 6f).coerceAtLeast(imageBounds.top + 6f))),
                    CalloutPoint(gx.coerceIn(imageBounds.left + 8f, (imgRight - 8f).coerceAtLeast(imageBounds.left + 8f)), topGutterY),
                    CalloutPoint((bx1 - 16f).coerceIn(minX, maxX), topGutterY),
                    CalloutPoint((bx2 + 16f).coerceIn(minX, maxX), topGutterY),
                    CalloutPoint(gx.coerceIn(imageBounds.left + 8f, (imgRight - 8f).coerceAtLeast(imageBounds.left + 8f)), botGutterY),
                    CalloutPoint((bx1 - 16f).coerceIn(minX, maxX), botGutterY),
                    CalloutPoint((bx2 + 16f).coerceIn(minX, maxX), botGutterY),
                    // Clean near-box interior whitespace candidates
                    CalloutPoint(pmx, primary.y - offsetPx),
                    CalloutPoint(pmx, primary.y + primary.h + offsetPx),
                    CalloutPoint(primary.x - offsetPx, pmy),
                    CalloutPoint(primary.x + primary.w + offsetPx, pmy),
                    CalloutPoint(primary.x - diag, primary.y - diag),
                    CalloutPoint(primary.x + primary.w + diag, primary.y - diag),
                    CalloutPoint(primary.x - diag, primary.y + primary.h + diag),
                    CalloutPoint(primary.x + primary.w + diag, primary.y + primary.h + diag)
                )

                var best = candidates.first()
                var bestScore = Float.POSITIVE_INFINITY
                for (rawC in candidates) {
                    val cx = rawC.x.coerceIn(minX, maxX)
                    val cy = rawC.y.coerceIn(minY, maxY)
                    var score = 0f

                    for (rc in avoidPxRects) {
                        if (circleIntersectsRect(cx, cy, badgeRadiusPx + 3f, rc)) score += 15000f
                    }
                    for (entry in allSlotRects) {
                        if (circleIntersectsRect(cx, cy, badgeRadiusPx + 3f, entry.rc)) score += 12000f
                    }

                    val inOuterGutter = cx <= imageBounds.left - 2f ||
                        cx >= imgRight + 2f ||
                        cy <= imageBounds.top - 2f ||
                        cy >= imgBottom + 2f
                    if (inOuterGutter) score -= 140f

                    for (rc in pxRects) {
                        score += routeLeaderToRect(cx, cy, rc, avoidPxRects, foreignRects, imageBounds).cost
                    }

                    if (score < bestScore) {
                        bestScore = score
                        best = CalloutPoint(cx, cy)
                    }
                }

                MutablePlacement(id, pxRects, foreignRects, best.x, best.y)
            }
        }

        // Pairwise repulsion keeping gutter badges neatly aligned in their margin lane
        repeat(10) {
            for (i in placed.indices) {
                for (j in i + 1 until placed.size) {
                    val a = placed[i]
                    val b = placed[j]
                    val dx = b.cx - a.cx
                    val dy = b.cy - a.cy
                    val dist = hypot(dx, dy)
                    if (dist < minSpacingPx) {
                        val push = (minSpacingPx - dist) * 0.54f
                        val bothVertGutter =
                            (a.cx <= imageBounds.left && b.cx <= imageBounds.left) ||
                                (a.cx >= imgRight && b.cx >= imgRight)
                        val bothHorizGutter =
                            (a.cy <= imageBounds.top && b.cy <= imageBounds.top) ||
                                (a.cy >= imgBottom && b.cy >= imgBottom)
                        val ux: Float
                        val uy: Float
                        when {
                            bothVertGutter -> {
                                ux = 0f
                                uy = if (dy >= 0f) 1f else -1f
                            }
                            bothHorizGutter -> {
                                ux = if (dx >= 0f) 1f else -1f
                                uy = 0f
                            }
                            else -> {
                                ux = if (dist > 0.001f) dx / dist else 1f
                                uy = if (dist > 0.001f) dy / dist else 0f
                            }
                        }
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
                val routed = routeLeaderToRect(p.cx, p.cy, rc, avoidPxRects, p.foreignRects, imageBounds)
                clipPathStartAtRadius(routed.points, badgeRadiusPx)?.let { CalloutLeaderPath(it) }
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

    private fun routeLeaderToRect(
        cx: Float,
        cy: Float,
        rc: PxRect,
        avoidPxRects: List<PxRect>,
        foreignSlotRects: List<PxRect>,
        imageBounds: ImageDisplayBounds
    ): RoutedLeader {
        val (ax, ay) = closestRectAnchor(cx, cy, rc)
        val imgRight = imageBounds.left + imageBounds.width
        val imgBottom = imageBounds.top + imageBounds.height
        val leftCh = max(4f, imageBounds.left - 10f)
        val rightCh = imgRight + 10f
        val topCh = max(4f, imageBounds.top - 10f)
        val botCh = imgBottom + 10f
        val midY = rc.y + rc.h * 0.5f
        val midX = rc.x + rc.w * 0.5f

        val candidates = buildList {
            add(listOf(CalloutPoint(cx, cy), CalloutPoint(ax, ay)))
            add(listOf(CalloutPoint(cx, cy), CalloutPoint(ax, cy), CalloutPoint(ax, ay)))
            add(listOf(CalloutPoint(cx, cy), CalloutPoint(cx, ay), CalloutPoint(ax, ay)))
            if (cx <= imageBounds.left) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(leftCh, cy), CalloutPoint(leftCh, ay), CalloutPoint(ax, ay)))
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(cx, midY), CalloutPoint(rc.x, midY)))
            } else if (cx >= imgRight) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(rightCh, cy), CalloutPoint(rightCh, ay), CalloutPoint(ax, ay)))
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(cx, midY), CalloutPoint(rc.x + rc.w, midY)))
            } else if (cy <= imageBounds.top) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(cx, topCh), CalloutPoint(ax, topCh), CalloutPoint(ax, ay)))
            } else if (cy >= imgBottom) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(cx, botCh), CalloutPoint(ax, botCh), CalloutPoint(ax, ay)))
            }
            if (cx < rc.x) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(min(cx + 14f, rc.x - 6f), midY), CalloutPoint(rc.x, midY)))
            } else if (cx > rc.x + rc.w) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(max(cx - 14f, rc.x + rc.w + 6f), midY), CalloutPoint(rc.x + rc.w, midY)))
            }
            if (cy < rc.y) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(midX, min(cy + 14f, rc.y - 6f)), CalloutPoint(midX, rc.y)))
            } else if (cy > rc.y + rc.h) {
                add(listOf(CalloutPoint(cx, cy), CalloutPoint(midX, max(cy - 14f, rc.y + rc.h + 6f)), CalloutPoint(midX, rc.y + rc.h)))
            }
        }

        var bestPts = candidates.first()
        var bestCost = Float.POSITIVE_INFINITY
        for (pts in candidates) {
            val c = scorePolyline(pts, avoidPxRects, foreignSlotRects)
            if (c < bestCost) {
                bestCost = c
                bestPts = pts
            }
        }
        return RoutedLeader(bestPts, bestCost)
    }

    private fun scorePolyline(
        pts: List<CalloutPoint>,
        avoidPxRects: List<PxRect>,
        foreignSlotRects: List<PxRect>
    ): Float {
        var cost = 0f
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val segLen = hypot(b.x - a.x, b.y - a.y)
            if (segLen < 1f) continue
            val trimEnd = if (i == pts.size - 2 && segLen > 5f) (segLen - 3f) / segLen else 1f
            val ex = a.x + (b.x - a.x) * trimEnd
            val ey = a.y + (b.y - a.y) * trimEnd

            cost += segLen * 0.35f
            for (rc in avoidPxRects) {
                if (segmentIntersectsRect(a.x, a.y, ex, ey, rc)) cost += 4200f
            }
            for (rc in foreignSlotRects) {
                if (segmentIntersectsRect(a.x, a.y, ex, ey, rc)) cost += 1800f
            }
        }
        if (pts.size > 2) cost += 6f
        return cost
    }

    private fun clipPathStartAtRadius(rawPts: List<CalloutPoint>, radius: Float): List<CalloutPoint>? {
        if (rawPts.size < 2) return null
        val dedup = mutableListOf(rawPts.first())
        for (i in 1 until rawPts.size) {
            val prev = dedup.last()
            if (hypot(rawPts[i].x - prev.x, rawPts[i].y - prev.y) > 1.5f) {
                dedup.add(rawPts[i])
            }
        }
        if (dedup.size < 2) return null
        val d0x = dedup[1].x - dedup[0].x
        val d0y = dedup[1].y - dedup[0].y
        val d0 = hypot(d0x, d0y)
        if (d0 <= radius + 1f) return null
        val start = CalloutPoint(
            dedup[0].x + (d0x / d0) * radius,
            dedup[0].y + (d0y / d0) * radius
        )
        return buildList {
            add(start)
            for (i in 1 until dedup.size) add(dedup[i])
        }
    }

    private fun circleIntersectsRect(cx: Float, cy: Float, r: Float, rc: PxRect): Boolean {
        val qx = cx.coerceIn(rc.x, rc.x + rc.w)
        val qy = cy.coerceIn(rc.y, rc.y + rc.h)
        val dx = cx - qx
        val dy = cy - qy
        return (dx * dx + dy * dy) < (r * r)
    }

    private fun segmentIntersectsRect(x1: Float, y1: Float, x2: Float, y2: Float, rc: PxRect): Boolean {
        val minX = rc.x
        val maxX = rc.x + rc.w
        val minY = rc.y
        val maxY = rc.y + rc.h
        if (max(x1, x2) < minX || min(x1, x2) > maxX || max(y1, y2) < minY || min(y1, y2) > maxY) {
            return false
        }
        val dx = x2 - x1
        val dy = y2 - y1
        var t0 = 0f
        var t1 = 1f
        val p = floatArrayOf(-dx, dx, -dy, dy)
        val q = floatArrayOf(x1 - minX, maxX - x1, y1 - minY, maxY - y1)
        for (i in 0 until 4) {
            if (abs(p[i]) < 1e-6f) {
                if (q[i] < 0f) return false
            } else {
                val t = q[i] / p[i]
                if (p[i] < 0f) {
                    if (t > t1) return false
                    if (t > t0) t0 = t
                } else {
                    if (t < t0) return false
                    if (t < t1) t1 = t
                }
            }
        }
        return t0 <= t1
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
