package com.meloberry.android.ui.specs.tier2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.RelabelBoxPayload
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.CalloutBadgeLayout
import com.meloberry.android.domain.logic.CalloutSlotInput
import com.meloberry.android.domain.logic.DiagramCoordinateMapper
import com.meloberry.android.domain.logic.ImageDisplayBounds
import com.meloberry.android.domain.logic.RelabelEvaluator
import com.meloberry.android.domain.logic.Tier2Evaluation
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.domain.model.SlideTelemetryRecord
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.specs.tier1.FeedbackAndExplanationCard
import com.meloberry.android.ui.specs.tier1.QuestionKindBadge
import com.meloberry.android.ui.specs.tier1.baseTelemetryRecord
import com.meloberry.android.ui.specs.tier1.lookupResolvedAssetFile
import com.meloberry.android.ui.theme.LocalMeloberryColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RelabelQuestionView(
    slide: PlayableSlide.QuestionSlide,
    question: QuestionPackageDto,
    resolvedAssetPaths: Map<String, String>,
    onRecordOutcome: (SlideTelemetryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(question.payloadJson) {
        question.payloadJson?.let { runCatching { SpecPayloadParser.parseRelabel(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Relabel image payload missing.", modifier = Modifier.padding(16.dp), color = tokens.muted)
            return@Card
        }

        val mode = payload.mode.trim().lowercase()
        val isRevealMode = mode == "reveal"
        val isRecallMode = mode == "recall"
        val maskStyle = payload.style.trim().lowercase()

        val file = remember(resolvedAssetPaths, payload.imagePath) {
            lookupResolvedAssetFile(resolvedAssetPaths, payload.imagePath)
        }
        val answers = remember(question.id) { mutableStateMapOf<Int, String>() }
        var revealedBoxes by remember(question.id) { mutableStateOf(setOf<Int>()) }
        var revealRating by remember(question.id) { mutableStateOf<String?>(null) }
        var activeBoxIndex by remember(question.id) { mutableStateOf(payload.boxes.firstOrNull()?.index) }
        var evaluation by remember(question.id) { mutableStateOf<Tier2Evaluation?>(null) }
        var checkAttempts by remember(question.id) { mutableIntStateOf(0) }
        var firstTryCorrect by remember(question.id) { mutableStateOf<Boolean?>(null) }
        var imgNaturalW by remember(question.id) { mutableFloatStateOf(1000f) }
        var imgNaturalH by remember(question.id) { mutableFloatStateOf(700f) }
        var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }

        val density = LocalDensity.current
        val gutterX = with(density) { 32.dp.toPx() }
        val gutterY = with(density) { 26.dp.toPx() }
        val badgeRadiusPx = with(density) { 12.dp.toPx() }
        val offsetPx = with(density) { 22.dp.toPx() }
        val minSpacingPx = with(density) { 28.dp.toPx() }
        val lineStrokePx = with(density) { 1.5.dp.toPx() }
        val anchorDotRadiusPx = with(density) { 2.5.dp.toPx() }
        val badgeTextPx = with(density) { 11.dp.toPx() }

        val effectiveRectsByBox = remember(payload.boxes, payload.uniformMaskWidth) {
            computeEffectiveMaskRects(payload.boxes, payload.uniformMaskWidth)
        }

        val bounds = remember(imgNaturalW, imgNaturalH, viewportSize, gutterX, gutterY) {
            val innerW = (viewportSize.width.toFloat() - gutterX * 2f).coerceAtLeast(1f)
            val innerH = (viewportSize.height.toFloat() - gutterY * 2f).coerceAtLeast(1f)
            val fit = DiagramCoordinateMapper.computeFitImageBounds(imgNaturalW, imgNaturalH, innerW, innerH)
            ImageDisplayBounds(fit.left + gutterX, fit.top + gutterY, fit.width, fit.height)
        }
        val hitHotspots = remember(payload.boxes, effectiveRectsByBox) {
            payload.boxes.map { box ->
                val rects = effectiveRectsByBox[box.index].orEmpty()
                DiagramHotspotPayload(
                    index = box.index,
                    label = box.label,
                    note = "",
                    rect = rects.firstOrNull().orEmpty(),
                    rects = rects.ifEmpty { null }
                )
            }
        }
        val badgePlacements = remember(payload.boxes, effectiveRectsByBox, payload.avoidRects, bounds, viewportSize, badgeRadiusPx, offsetPx, minSpacingPx) {
            CalloutBadgeLayout.computeLayout(
                slots = payload.boxes.map { CalloutSlotInput(it.index, effectiveRectsByBox[it.index].orEmpty()) },
                imageBounds = bounds,
                stageWidth = viewportSize.width.toFloat(),
                stageHeight = viewportSize.height.toFloat(),
                badgeRadiusPx = badgeRadiusPx,
                offsetPx = offsetPx,
                minSpacingPx = minSpacingPx,
                avoidNormalizedRects = payload.avoidRects.orEmpty()
            )
        }
        val labelBank = remember(question.id, payload.boxes, payload.distractors, payload.shuffleBank) {
            val combined = payload.boxes.map { it.label } + payload.distractors
            if (payload.shuffleBank) combined.shuffled() else combined
        }

        val handleBoxTap: (Int) -> Unit = { boxIdx ->
            if (isRevealMode) {
                revealedBoxes = if (boxIdx in revealedBoxes) revealedBoxes - boxIdx else revealedBoxes + boxIdx
            } else {
                activeBoxIndex = boxIdx
            }
        }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge(
                when {
                    isRevealMode -> "Image Relabel · Reveal"
                    isRecallMode -> "Image Relabel · Recall"
                    else -> "Image Relabel · Bank"
                }
            )
            if (!payload.prompt.isNullOrBlank()) {
                MeloberryMarkdownText(markdown = payload.prompt)
            }

            if (isRevealMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { revealedBoxes = payload.boxes.map { it.index }.toSet() }) {
                        Text("Reveal All")
                    }
                    OutlinedButton(onClick = { revealedBoxes = emptySet() }) {
                        Text("Hide All")
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(312.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.background)
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(bounds, hitHotspots, badgePlacements, isRevealMode) {
                        detectTapGestures { offset ->
                            val badgeHit = CalloutBadgeLayout.findTappedBadgeId(offset.x, offset.y, badgePlacements)
                            if (badgeHit != null) {
                                handleBoxTap(badgeHit)
                                return@detectTapGestures
                            }
                            val hit = DiagramCoordinateMapper.findTappedHotspot(offset.x, offset.y, bounds, hitHotspots)
                            if (hit != null) handleBoxTap(hit.index)
                        }
                    }
            ) {
                if (file != null) {
                    AsyncImage(
                        model = file,
                        contentDescription = payload.prompt ?: "Relabel image",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp, vertical = 26.dp),
                        contentScale = ContentScale.Fit,
                        onSuccess = { success ->
                            val sz = success.painter.intrinsicSize
                            if (sz.width > 0f && sz.height > 0f) {
                                imgNaturalW = sz.width
                                imgNaturalH = sz.height
                            }
                        }
                    )
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val placementById = badgePlacements.associateBy { it.id }
                    val labelPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = badgeTextPx
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                        isFakeBoldText = true
                    }

                    payload.boxes.forEach { box ->
                        val rects = effectiveRectsByBox[box.index].orEmpty()
                        if (rects.isEmpty()) return@forEach
                        val boxRes = evaluation?.subItemResults?.firstOrNull { it.subItemId == "box_${box.index}" }
                        val isActive = !isRevealMode && activeBoxIndex == box.index
                        val isRevealed = isRevealMode && box.index in revealedBoxes

                        val accentColor = when {
                            boxRes?.passed == true -> tokens.ok
                            boxRes?.passed == false -> tokens.bad
                            isRevealed -> tokens.ok
                            isActive -> tokens.select
                            else -> Color(0xFF18181B)
                        }

                        rects.forEach { r ->
                            val rx = bounds.left + r[0].toFloat() * bounds.width
                            val ry = bounds.top + r[1].toFloat() * bounds.height
                            val rw = r[2].toFloat() * bounds.width
                            val rh = r[3].toFloat() * bounds.height
                            drawRelabelMaskRect(
                                maskStyle = maskStyle,
                                isRevealed = isRevealed,
                                isActive = isActive,
                                gradedPass = boxRes?.passed,
                                okColor = tokens.ok,
                                badColor = tokens.bad,
                                selectColor = tokens.select,
                                left = rx,
                                top = ry,
                                width = rw,
                                height = rh
                            )
                        }

                        val placement = placementById[box.index] ?: return@forEach
                        placement.leaders.forEach { leader ->
                            val pts = leader.points
                            if (pts.size >= 2) {
                                val path = Path().apply {
                                    moveTo(pts[0].x, pts[0].y)
                                    for (i in 1 until pts.size) {
                                        lineTo(pts[i].x, pts[i].y)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = accentColor.copy(alpha = 0.82f),
                                    style = Stroke(
                                        width = if (isActive) lineStrokePx * 1.35f else lineStrokePx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                                drawCircle(
                                    color = accentColor,
                                    radius = anchorDotRadiusPx,
                                    center = Offset(leader.end.x, leader.end.y)
                                )
                            }
                        }

                        val center = Offset(placement.badgeX, placement.badgeY)
                        drawCircle(color = accentColor, radius = placement.badgeRadius, center = center)
                        drawCircle(
                            color = Color.White,
                            radius = placement.badgeRadius,
                            center = center,
                            style = Stroke(width = lineStrokePx)
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            box.index.toString(),
                            center.x,
                            center.y + badgeTextPx * 0.36f,
                            labelPaint
                        )
                    }
                }
            }

            if (isRevealMode) {
                Text(
                    "Tap any masked label or pin to toggle reveal, then rate your recall:",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.muted
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val ratings = listOf(
                        "again" to ("Again" to tokens.bad),
                        "hard" to ("Hard" to tokens.warn),
                        "good" to ("Good" to tokens.ok),
                        "easy" to ("Easy" to tokens.select)
                    )
                    ratings.forEach { (key, labelAndColor) ->
                        val (label, color) = labelAndColor
                        val selected = revealRating == key
                        val onRateClick = {
                            revealRating = key
                            val ok = RelabelEvaluator.evaluateReveal(key)
                            checkAttempts++
                            if (firstTryCorrect == null) firstTryCorrect = ok
                            onRecordOutcome(
                                baseTelemetryRecord(slide, question, "relabel").copy(
                                    checkAttempts = checkAttempts,
                                    firstTryCorrect = firstTryCorrect,
                                    isCorrect = ok,
                                    flashcardRating = key
                                )
                            )
                        }
                        if (selected) {
                            Button(
                                onClick = onRateClick,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onRateClick,
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
                            ) {
                                Text(label, color = color, maxLines = 1)
                            }
                        }
                    }
                }
                if (revealRating != null || revealedBoxes.size >= payload.boxes.size) {
                    val exp = payload.explanation ?: question.explanation
                    if (!exp.isNullOrBlank()) {
                        FeedbackAndExplanationCard(
                            isCorrect = revealRating?.let { RelabelEvaluator.evaluateReveal(it) } ?: true,
                            headline = revealRating?.let { "Self-rated: ${it.replaceFirstChar(Char::uppercase)}" } ?: "All labels revealed",
                            explanation = exp
                        )
                    }
                }
            } else {
                // Active box selector chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    payload.boxes.forEach { box ->
                        val assigned = answers[box.index]
                        FilterChip(
                            selected = activeBoxIndex == box.index,
                            onClick = { activeBoxIndex = box.index },
                            label = {
                                Text(if (assigned.isNullOrBlank()) "#${box.index}" else "#${box.index}: $assigned")
                            }
                        )
                    }
                }

                if (isRecallMode) {
                    payload.boxes.forEach { box ->
                        val boxRes = evaluation?.subItemResults?.firstOrNull { it.subItemId == "box_${box.index}" }
                        OutlinedTextField(
                            value = answers[box.index].orEmpty(),
                            onValueChange = {
                                answers[box.index] = it
                                evaluation = null
                            },
                            label = { Text("Label #${box.index}") },
                            singleLine = true,
                            isError = boxRes?.passed == false,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Text("Tap a box above, then pick a label:", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        labelBank.forEach { label ->
                            val isUsedHere = activeBoxIndex != null && answers[activeBoxIndex] == label
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isUsedHere) tokens.selectSoft else tokens.background,
                                border = BorderStroke(1.dp, if (isUsedHere) tokens.select else tokens.border),
                                onClick = {
                                    val target = activeBoxIndex ?: return@Surface
                                    answers[target] = label
                                    evaluation = null
                                    val nextEmpty = payload.boxes.firstOrNull { answers[it.index].isNullOrBlank() }?.index
                                    if (nextEmpty != null) activeBoxIndex = nextEmpty
                                }
                            ) {
                                Text(label, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = tokens.text)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val eval = RelabelEvaluator.evaluate(payload, answers.toMap())
                        checkAttempts++
                        if (firstTryCorrect == null) firstTryCorrect = eval.isCorrect
                        evaluation = eval
                        onRecordOutcome(
                            baseTelemetryRecord(slide, question, "relabel").copy(
                                checkAttempts = checkAttempts,
                                firstTryCorrect = firstTryCorrect,
                                isCorrect = eval.isCorrect,
                                subItemResults = eval.subItemResults,
                                selectedDistractors = eval.selectedDistractors.ifEmpty { null }
                            )
                        )
                    },
                    enabled = payload.boxes.isNotEmpty()
                ) {
                    Text(if (evaluation == null) "Check Answer" else "Check Again")
                }

                evaluation?.let { eval ->
                    FeedbackAndExplanationCard(
                        isCorrect = eval.isCorrect,
                        headline = if (eval.isCorrect) "All labels correct!" else "${eval.subItemResults.count { it.passed }}/${eval.subItemResults.size} labels matched.",
                        explanation = payload.explanation ?: question.explanation
                    )
                }
            }
        }
    }
}

private fun computeEffectiveMaskRects(
    boxes: List<RelabelBoxPayload>,
    uniformMaskWidth: Boolean
): Map<Int, List<List<Double>>> {
    val rawByBox = boxes.associate { it.index to it.effectiveRects() }
    if (!uniformMaskWidth) return rawByBox
    val maxBoxW = rawByBox.values.flatten().maxOfOrNull { it[2] } ?: 0.0
    if (maxBoxW <= 0.0) return rawByBox
    val targetW = minOf(1.0, maxBoxW)
    return rawByBox.mapValues { (_, rects) ->
        rects.map { r ->
            val cx = r[0] + r[2] * 0.5
            val newX = (cx - targetW * 0.5).coerceIn(0.0, 1.0 - targetW)
            listOf(newX, r[1], targetW, r[3])
        }
    }
}

private fun DrawScope.drawRelabelMaskRect(
    maskStyle: String,
    isRevealed: Boolean,
    isActive: Boolean,
    gradedPass: Boolean?,
    okColor: Color,
    badColor: Color,
    selectColor: Color,
    left: Float,
    top: Float,
    width: Float,
    height: Float
) {
    val topLeft = Offset(left, top)
    val sz = Size(width, height)
    if (isRevealed) {
        drawRect(color = okColor.copy(alpha = 0.12f), topLeft = topLeft, size = sz)
        drawRect(color = okColor, topLeft = topLeft, size = sz, style = Stroke(width = 2.5f))
        return
    }

    val gradedFill = when (gradedPass) {
        true -> okColor.copy(alpha = 0.80f)
        false -> badColor.copy(alpha = 0.80f)
        null -> null
    }
    if (gradedFill != null) {
        drawRect(color = gradedFill, topLeft = topLeft, size = sz)
        return
    }

    when (maskStyle) {
        "whiteout" -> {
            drawRect(color = Color.White.copy(alpha = 0.96f), topLeft = topLeft, size = sz)
            drawRect(
                color = if (isActive) selectColor else Color(0xFF94A3B8),
                topLeft = topLeft,
                size = sz,
                style = Stroke(width = if (isActive) 3f else 1.5f)
            )
        }
        "blur" -> {
            val base = if (isActive) selectColor else Color(0xFF334155)
            drawRect(color = base.copy(alpha = 0.62f), topLeft = topLeft, size = sz)
            drawRect(color = Color.White.copy(alpha = 0.24f), topLeft = topLeft, size = sz)
            drawRect(
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.55f),
                topLeft = topLeft,
                size = sz,
                style = Stroke(width = if (isActive) 3f else 1.5f)
            )
        }
        "pixelate" -> {
            val cols = (width / 10f).toInt().coerceIn(3, 14)
            val rows = (height / 10f).toInt().coerceIn(2, 8)
            val cellW = width / cols
            val cellH = height / rows
            val palette = if (isActive) {
                listOf(selectColor.copy(alpha = 0.92f), selectColor.copy(alpha = 0.72f), Color(0xFF1E293B).copy(alpha = 0.85f))
            } else {
                listOf(Color(0xFF1E293B), Color(0xFF334155), Color(0xFF475569))
            }
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val shade = palette[(r * 3 + c * 5) % palette.size]
                    drawRect(
                        color = shade,
                        topLeft = Offset(left + c * cellW, top + r * cellH),
                        size = Size(cellW + 0.5f, cellH + 0.5f)
                    )
                }
            }
            if (isActive) {
                drawRect(color = Color.White, topLeft = topLeft, size = sz, style = Stroke(width = 3f))
            }
        }
        else -> {
            val fill = if (isActive) selectColor.copy(alpha = 0.90f) else Color(0xFF18181B).copy(alpha = 0.92f)
            drawRect(color = fill, topLeft = topLeft, size = sz)
            if (isActive) {
                drawRect(color = Color.White, topLeft = topLeft, size = sz, style = Stroke(width = 3f))
            }
        }
    }
}
