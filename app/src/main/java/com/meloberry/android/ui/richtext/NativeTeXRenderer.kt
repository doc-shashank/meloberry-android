package com.meloberry.android.ui.richtext

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.ceil
import kotlin.math.max

data class RenderedTeX(
    val imageBitmap: ImageBitmap,
    val widthPx: Int,
    val heightPx: Int,
    val baselinePx: Float
)

/**
 * Pure native Android Canvas TeX-to-ImageBitmap renderer with zero WebView dependencies.
 * Caches measured & rasterized bitmaps in an in-memory LruCache for 60-120 fps scrolling.
 */
object NativeTeXRenderer {

    private data class CacheKey(
        val tex: String,
        val textSizePx: Int,
        val colorArgb: Int,
        val isDisplay: Boolean
    )

    private data class BoxMetrics(
        val width: Float,
        val ascent: Float,
        val descent: Float
    ) {
        val height: Float get() = ascent + descent
    }

    private val cache = LruCache<CacheKey, RenderedTeX>(128)

    fun render(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        isDisplay: Boolean
    ): RenderedTeX {
        val quantizedSize = textSizePx.toInt().coerceIn(12, 160)
        val key = CacheKey(tex, quantizedSize, colorArgb, isDisplay)
        cache.get(key)?.let { return it }

        val node = NativeTeXParser.parse(tex)
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = quantizedSize.toFloat()
            typeface = Typeface.SERIF
            isSubpixelText = true
        }

        val metrics = measure(node, basePaint, isDisplay, scale = 1f)
        val padH = if (isDisplay) quantizedSize * 0.25f else quantizedSize * 0.08f
        val padV = if (isDisplay) quantizedSize * 0.2f else quantizedSize * 0.08f
        val widthPx = max(2, ceil(metrics.width + padH * 2f).toInt())
        val heightPx = max(2, ceil(metrics.height + padV * 2f).toInt())

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        draw(node, canvas, padH, padV + metrics.ascent, basePaint, isDisplay, scale = 1f)

        val rendered = RenderedTeX(
            imageBitmap = bitmap.asImageBitmap(),
            widthPx = widthPx,
            heightPx = heightPx,
            baselinePx = padV + metrics.ascent
        )
        cache.put(key, rendered)
        return rendered
    }

    private fun makePaint(base: Paint, scale: Float, italic: Boolean = false, bold: Boolean = false, upright: Boolean = false): Paint =
        Paint(base).apply {
            textSize = max(8f, base.textSize * scale)
            typeface = when {
                bold && italic -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                bold -> Typeface.create(if (upright) Typeface.SANS_SERIF else Typeface.SERIF, Typeface.BOLD)
                italic -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                upright -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                else -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            }
        }

    private fun measure(node: TeXNode, base: Paint, isDisplay: Boolean, scale: Float): BoxMetrics {
        val sz = base.textSize * scale
        return when (node) {
            is TeXNode.Row -> {
                var w = 0f
                var asc = sz * 0.65f
                var desc = sz * 0.2f
                for (child in node.children) {
                    val m = measure(child, base, isDisplay, scale)
                    w += m.width
                    asc = max(asc, m.ascent)
                    desc = max(desc, m.descent)
                }
                BoxMetrics(w, asc, desc)
            }
            is TeXNode.Symbol -> {
                val p = makePaint(base, scale, italic = node.isItalic)
                val fm = p.fontMetrics
                BoxMetrics(p.measureText(node.glyph), -fm.ascent, fm.descent)
            }
            is TeXNode.TextRun -> {
                val p = makePaint(base, scale, italic = !node.upright, bold = node.bold, upright = node.upright)
                val fm = p.fontMetrics
                BoxMetrics(p.measureText(node.text), -fm.ascent, fm.descent)
            }
            is TeXNode.Operator -> {
                val opScale = if (isDisplay && node.symbol.length == 1) scale * 1.45f else scale * 1.15f
                val p = makePaint(base, opScale, upright = node.symbol.length > 1)
                val fm = p.fontMetrics
                BoxMetrics(p.measureText(node.symbol) + sz * 0.12f, -fm.ascent, fm.descent)
            }
            is TeXNode.Fraction -> {
                val childScale = scale * if (isDisplay) 0.88f else 0.72f
                val num = measure(node.numerator, base, isDisplay = false, scale = childScale)
                val den = measure(node.denominator, base, isDisplay = false, scale = childScale)
                val width = max(num.width, den.width) + sz * 0.36f
                val axisShift = sz * 0.26f
                val gap = sz * 0.14f
                val asc = axisShift + gap + num.height
                val desc = max(sz * 0.22f, gap + den.height - axisShift)
                BoxMetrics(width, asc, desc)
            }
            is TeXNode.Sqrt -> {
                val inner = measure(node.radicand, base, isDisplay, scale)
                val idxW = node.index?.let { measure(it, base, false, scale * 0.55f).width } ?: 0f
                val hookW = sz * 0.48f
                val topPad = sz * 0.18f
                BoxMetrics(idxW + hookW + inner.width + sz * 0.12f, inner.ascent + topPad, inner.descent + sz * 0.04f)
            }
            is TeXNode.Scripted -> {
                val subScale = scale * 0.68f
                val supScale = scale * 0.68f
                val baseM = measure(node.base, base, isDisplay, scale)
                val subM = node.subscript?.let { measure(it, base, false, subScale) }
                val supM = node.superscript?.let { measure(it, base, false, supScale) }

                if (isDisplay && node.base is TeXNode.Operator) {
                    val w = maxOf(baseM.width, subM?.width ?: 0f, supM?.width ?: 0f) + sz * 0.1f
                    val asc = baseM.ascent + (supM?.height?.plus(sz * 0.08f) ?: 0f)
                    val desc = baseM.descent + (subM?.height?.plus(sz * 0.08f) ?: 0f)
                    BoxMetrics(w, asc, desc)
                } else {
                    val scriptW = max(subM?.width ?: 0f, supM?.width ?: 0f)
                    val asc = max(baseM.ascent, (supM?.height ?: 0f) + baseM.ascent * 0.45f)
                    val desc = max(baseM.descent, (subM?.height ?: 0f) * 0.58f + baseM.descent * 0.4f)
                    BoxMetrics(baseM.width + scriptW + sz * 0.04f, asc, desc)
                }
            }
            is TeXNode.Matrix -> {
                val cellScale = scale * 0.85f
                val colCount = node.rows.maxOfOrNull { it.size } ?: 0
                val colWidths = FloatArray(colCount)
                var totalH = 0f
                val colGap = sz * 0.55f
                val rowGap = sz * 0.2f

                node.rows.forEachIndexed { rIdx, row ->
                    var rAsc = sz * 0.6f
                    var rDesc = sz * 0.2f
                    row.forEachIndexed { cIdx, cell ->
                        val cm = measure(cell, base, false, cellScale)
                        colWidths[cIdx] = max(colWidths[cIdx], cm.width)
                        rAsc = max(rAsc, cm.ascent)
                        rDesc = max(rDesc, cm.descent)
                    }
                    totalH += rAsc + rDesc + if (rIdx > 0) rowGap else 0f
                }

                val bodyW = colWidths.sum() + max(0, colCount - 1) * colGap
                val delimW = sz * 0.35f
                val half = totalH / 2f
                val axis = sz * 0.26f
                BoxMetrics(bodyW + delimW * 2f + sz * 0.16f, half + axis, max(sz * 0.2f, half - axis))
            }
        }
    }

    private fun draw(
        node: TeXNode,
        canvas: Canvas,
        x: Float,
        baselineY: Float,
        base: Paint,
        isDisplay: Boolean,
        scale: Float
    ) {
        val sz = base.textSize * scale
        when (node) {
            is TeXNode.Row -> {
                var cx = x
                for (child in node.children) {
                    val m = measure(child, base, isDisplay, scale)
                    draw(child, canvas, cx, baselineY, base, isDisplay, scale)
                    cx += m.width
                }
            }
            is TeXNode.Symbol -> {
                val p = makePaint(base, scale, italic = node.isItalic)
                canvas.drawText(node.glyph, x, baselineY, p)
            }
            is TeXNode.TextRun -> {
                val p = makePaint(base, scale, italic = !node.upright, bold = node.bold, upright = node.upright)
                canvas.drawText(node.text, x, baselineY, p)
            }
            is TeXNode.Operator -> {
                val opScale = if (isDisplay && node.symbol.length == 1) scale * 1.45f else scale * 1.15f
                val p = makePaint(base, opScale, upright = node.symbol.length > 1)
                canvas.drawText(node.symbol, x + sz * 0.06f, baselineY, p)
            }
            is TeXNode.Fraction -> {
                val childScale = scale * if (isDisplay) 0.88f else 0.72f
                val num = measure(node.numerator, base, false, childScale)
                val den = measure(node.denominator, base, false, childScale)
                val width = max(num.width, den.width) + sz * 0.36f
                val lineY = baselineY - sz * 0.26f
                val gap = sz * 0.14f

                val numX = x + (width - num.width) / 2f
                val numBaseline = lineY - gap - num.descent
                draw(node.numerator, canvas, numX, numBaseline, base, false, childScale)

                val linePaint = Paint(base).apply {
                    strokeWidth = max(1.5f, sz * 0.06f)
                    style = Paint.Style.STROKE
                }
                canvas.drawLine(x + sz * 0.08f, lineY, x + width - sz * 0.08f, lineY, linePaint)

                val denX = x + (width - den.width) / 2f
                val denBaseline = lineY + gap + den.ascent
                draw(node.denominator, canvas, denX, denBaseline, base, false, childScale)
            }
            is TeXNode.Sqrt -> {
                val inner = measure(node.radicand, base, isDisplay, scale)
                val idxScale = scale * 0.55f
                val idxM = node.index?.let { measure(it, base, false, idxScale) }
                val idxW = idxM?.width ?: 0f
                val hookW = sz * 0.48f
                val topY = baselineY - inner.ascent - sz * 0.1f
                val bottomY = baselineY + inner.descent

                node.index?.let {
                    draw(it, canvas, x, topY + (idxM?.ascent ?: sz * 0.3f), base, false, idxScale)
                }

                val stroke = Paint(base).apply {
                    strokeWidth = max(1.5f, sz * 0.055f)
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                }
                val startX = x + idxW + sz * 0.04f
                val midY = baselineY - inner.ascent * 0.22f
                canvas.drawLine(startX, midY, startX + hookW * 0.35f, bottomY, stroke)
                canvas.drawLine(startX + hookW * 0.35f, bottomY, startX + hookW * 0.88f, topY, stroke)
                canvas.drawLine(startX + hookW * 0.88f, topY, startX + hookW + inner.width + sz * 0.06f, topY, stroke)

                draw(node.radicand, canvas, x + idxW + hookW, baselineY, base, isDisplay, scale)
            }
            is TeXNode.Scripted -> {
                val subScale = scale * 0.68f
                val supScale = scale * 0.68f
                val baseM = measure(node.base, base, isDisplay, scale)
                val subM = node.subscript?.let { measure(it, base, false, subScale) }
                val supM = node.superscript?.let { measure(it, base, false, supScale) }

                if (isDisplay && node.base is TeXNode.Operator) {
                    val totalW = maxOf(baseM.width, subM?.width ?: 0f, supM?.width ?: 0f) + sz * 0.1f
                    draw(node.base, canvas, x + (totalW - baseM.width) / 2f, baselineY, base, isDisplay, scale)
                    node.superscript?.let {
                        val sm = supM!!
                        draw(it, canvas, x + (totalW - sm.width) / 2f, baselineY - baseM.ascent - sz * 0.06f - sm.descent, base, false, supScale)
                    }
                    node.subscript?.let {
                        val sm = subM!!
                        draw(it, canvas, x + (totalW - sm.width) / 2f, baselineY + baseM.descent + sz * 0.06f + sm.ascent, base, false, subScale)
                    }
                } else {
                    draw(node.base, canvas, x, baselineY, base, isDisplay, scale)
                    val sx = x + baseM.width + sz * 0.02f
                    node.superscript?.let {
                        draw(it, canvas, sx, baselineY - baseM.ascent * 0.45f, base, false, supScale)
                    }
                    node.subscript?.let {
                        draw(it, canvas, sx, baselineY + (subM?.ascent ?: 0f) * 0.42f, base, false, subScale)
                    }
                }
            }
            is TeXNode.Matrix -> {
                val cellScale = scale * 0.85f
                val colCount = node.rows.maxOfOrNull { it.size } ?: 0
                val colWidths = FloatArray(colCount)
                val rowAscents = FloatArray(node.rows.size)
                val rowDescents = FloatArray(node.rows.size)
                val colGap = sz * 0.55f
                val rowGap = sz * 0.2f

                node.rows.forEachIndexed { rIdx, row ->
                    var rAsc = sz * 0.6f
                    var rDesc = sz * 0.2f
                    row.forEachIndexed { cIdx, cell ->
                        val cm = measure(cell, base, false, cellScale)
                        colWidths[cIdx] = max(colWidths[cIdx], cm.width)
                        rAsc = max(rAsc, cm.ascent)
                        rDesc = max(rDesc, cm.descent)
                    }
                    rowAscents[rIdx] = rAsc
                    rowDescents[rIdx] = rDesc
                }

                val totalH = rowAscents.sum() + rowDescents.sum() + max(0, node.rows.size - 1) * rowGap
                val bodyW = colWidths.sum() + max(0, colCount - 1) * colGap
                val delimW = sz * 0.35f
                val topY = baselineY - sz * 0.26f - totalH / 2f
                val botY = topY + totalH

                val stroke = Paint(base).apply {
                    strokeWidth = max(1.5f, sz * 0.06f)
                    style = Paint.Style.STROKE
                }
                val leftX = x + delimW * 0.5f
                val rightX = x + delimW + bodyW + sz * 0.16f + delimW * 0.5f
                canvas.drawLine(leftX, topY, leftX, botY, stroke)
                canvas.drawLine(leftX, topY, leftX + sz * 0.18f, topY, stroke)
                canvas.drawLine(leftX, botY, leftX + sz * 0.18f, botY, stroke)
                if (node.delimiter != "{") {
                    canvas.drawLine(rightX, topY, rightX, botY, stroke)
                    canvas.drawLine(rightX - sz * 0.18f, topY, rightX, topY, stroke)
                    canvas.drawLine(rightX - sz * 0.18f, botY, rightX, botY, stroke)
                }

                var ry = topY
                node.rows.forEachIndexed { rIdx, row ->
                    val rowBaseline = ry + rowAscents[rIdx]
                    var cx = x + delimW + sz * 0.08f
                    row.forEachIndexed { cIdx, cell ->
                        val cm = measure(cell, base, false, cellScale)
                        draw(cell, canvas, cx + (colWidths[cIdx] - cm.width) / 2f, rowBaseline, base, false, cellScale)
                        cx += colWidths[cIdx] + colGap
                    }
                    ry += rowAscents[rIdx] + rowDescents[rIdx] + rowGap
                }
            }
        }
    }
}
