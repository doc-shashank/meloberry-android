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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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

        val file = remember(resolvedAssetPaths, payload.imagePath) {
            lookupResolvedAssetFile(resolvedAssetPaths, payload.imagePath)
        }
        val answers = remember(question.id) { mutableStateMapOf<Int, String>() }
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

        val bounds = remember(imgNaturalW, imgNaturalH, viewportSize, gutterX, gutterY) {
            val innerW = (viewportSize.width.toFloat() - gutterX * 2f).coerceAtLeast(1f)
            val innerH = (viewportSize.height.toFloat() - gutterY * 2f).coerceAtLeast(1f)
            val fit = DiagramCoordinateMapper.computeFitImageBounds(imgNaturalW, imgNaturalH, innerW, innerH)
            ImageDisplayBounds(fit.left + gutterX, fit.top + gutterY, fit.width, fit.height)
        }
        val hitHotspots = remember(payload.boxes) {
            payload.boxes.map { DiagramHotspotPayload(it.index, it.label, "", it.rect, it.rects) }
        }
        val badgePlacements = remember(payload.boxes, payload.avoidRects, bounds, viewportSize, badgeRadiusPx, offsetPx, minSpacingPx) {
            CalloutBadgeLayout.computeLayout(
                slots = payload.boxes.map { CalloutSlotInput(it.index, it.effectiveRects()) },
                imageBounds = bounds,
                stageWidth = viewportSize.width.toFloat(),
                stageHeight = viewportSize.height.toFloat(),
                badgeRadiusPx = badgeRadiusPx,
                offsetPx = offsetPx,
                minSpacingPx = minSpacingPx,
                avoidNormalizedRects = payload.avoidRects.orEmpty()
            )
        }
        val labelBank = remember(question.id, payload.boxes, payload.distractors) {
            (payload.boxes.map { it.label } + payload.distractors).distinct().sorted()
        }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestionKindBadge("Image Relabel")
            if (!payload.prompt.isNullOrBlank()) {
                MeloberryMarkdownText(markdown = payload.prompt)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(312.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.background)
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(bounds, hitHotspots, badgePlacements) {
                        detectTapGestures { offset ->
                            val badgeHit = CalloutBadgeLayout.findTappedBadgeId(offset.x, offset.y, badgePlacements)
                            if (badgeHit != null) {
                                activeBoxIndex = badgeHit
                                return@detectTapGestures
                            }
                            val hit = DiagramCoordinateMapper.findTappedHotspot(offset.x, offset.y, bounds, hitHotspots)
                            if (hit != null) activeBoxIndex = hit.index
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
                        val rects = box.effectiveRects()
                        if (rects.isEmpty()) return@forEach
                        val boxRes = evaluation?.subItemResults?.firstOrNull { it.subItemId == "box_${box.index}" }
                        val isActive = activeBoxIndex == box.index
                        val fill = when {
                            boxRes?.passed == true -> tokens.ok.copy(alpha = 0.78f)
                            boxRes?.passed == false -> tokens.bad.copy(alpha = 0.78f)
                            isActive -> tokens.select.copy(alpha = 0.88f)
                            else -> Color(0xFF18181B).copy(alpha = 0.88f)
                        }
                        val accentColor = when {
                            boxRes?.passed == true -> tokens.ok
                            boxRes?.passed == false -> tokens.bad
                            isActive -> tokens.select
                            else -> Color(0xFF18181B)
                        }

                        rects.forEach { r ->
                            val rx = bounds.left + r[0].toFloat() * bounds.width
                            val ry = bounds.top + r[1].toFloat() * bounds.height
                            val rw = r[2].toFloat() * bounds.width
                            val rh = r[3].toFloat() * bounds.height
                            drawRect(color = fill, topLeft = Offset(rx, ry), size = Size(rw, rh))
                            if (isActive) {
                                drawRect(color = Color.White, topLeft = Offset(rx, ry), size = Size(rw, rh), style = Stroke(width = 3f))
                            }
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

            // Active box selector chips
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

            if (payload.mode.equals("type", ignoreCase = true)) {
                payload.boxes.forEach { box ->
                    OutlinedTextField(
                        value = answers[box.index].orEmpty(),
                        onValueChange = { answers[box.index] = it },
                        label = { Text("Label #${box.index}") },
                        singleLine = true,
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
