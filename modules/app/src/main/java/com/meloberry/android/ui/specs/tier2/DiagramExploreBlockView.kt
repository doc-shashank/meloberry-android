package com.meloberry.android.ui.specs.tier2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.CalloutBadgeLayout
import com.meloberry.android.domain.logic.CalloutSlotInput
import com.meloberry.android.domain.logic.DiagramCoordinateMapper
import com.meloberry.android.domain.logic.ImageDisplayBounds
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.specs.tier1.lookupResolvedAssetFile
import com.meloberry.android.ui.theme.LocalMeloberryColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagramExploreBlockView(
    block: ArticleBlockPackageDto,
    resolvedAssetPaths: Map<String, String>,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val payload = remember(block.payloadJson) {
        block.payloadJson?.let { runCatching { SpecPayloadParser.parseDiagramExplore(it) }.getOrNull() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        if (payload == null) {
            Text("Diagram explorer payload missing.", modifier = Modifier.padding(14.dp), color = tokens.muted)
            return@Card
        }

        val file = remember(resolvedAssetPaths, payload.imagePath) {
            lookupResolvedAssetFile(resolvedAssetPaths, payload.imagePath)
        }
        var imgNaturalW by remember(block.id) { mutableFloatStateOf(1000f) }
        var imgNaturalH by remember(block.id) { mutableFloatStateOf(700f) }
        var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
        var selectedHotspot by remember(block.id) { mutableStateOf<DiagramHotspotPayload?>(null) }
        var scale by remember(block.id) { mutableFloatStateOf(1f) }
        var panX by remember(block.id) { mutableFloatStateOf(0f) }
        var panY by remember(block.id) { mutableFloatStateOf(0f) }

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
        val badgePlacements = remember(payload.hotspots, payload.avoidRects, bounds, viewportSize, badgeRadiusPx, offsetPx, minSpacingPx) {
            CalloutBadgeLayout.computeLayout(
                slots = payload.hotspots.map { CalloutSlotInput(it.index, it.effectiveRects()) },
                imageBounds = bounds,
                stageWidth = viewportSize.width.toFloat(),
                stageHeight = viewportSize.height.toFloat(),
                badgeRadiusPx = badgeRadiusPx,
                offsetPx = offsetPx,
                minSpacingPx = minSpacingPx,
                avoidNormalizedRects = payload.avoidRects.orEmpty()
            )
        }

        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = payload.title?.takeIf { it.isNotBlank() } ?: block.title
            if (!title.isNullOrBlank()) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = tokens.text)
            }
            Text(
                "Tap numbered pins to inspect annotations (pinch to zoom).",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 680.dp
                val canvasBlock: @Composable (Modifier) -> Unit = { m ->
                    Box(
                        modifier = m
                            .height(332.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.background)
                            .onSizeChanged { viewportSize = it }
                            .pointerInput(scale) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val next = (scale * zoom).coerceIn(1f, 4f)
                                    scale = next
                                    if (next > 1f) {
                                        panX += pan.x
                                        panY += pan.y
                                    } else {
                                        panX = 0f
                                        panY = 0f
                                    }
                                }
                            }
                            .pointerInput(bounds, payload.hotspots, badgePlacements, scale, panX, panY) {
                                detectTapGestures { offset ->
                                    val cx = viewportSize.width / 2f
                                    val cy = viewportSize.height / 2f
                                    val localX = (offset.x - panX - cx) / scale + cx
                                    val localY = (offset.y - panY - cy) / scale + cy
                                    val badgeHitId = CalloutBadgeLayout.findTappedBadgeId(localX, localY, badgePlacements)
                                    if (badgeHitId != null) {
                                        selectedHotspot = payload.hotspots.firstOrNull { it.index == badgeHitId }
                                        return@detectTapGestures
                                    }
                                    val hit = DiagramCoordinateMapper.findTappedHotspot(localX, localY, bounds, payload.hotspots)
                                    if (hit != null) selectedHotspot = hit
                                }
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = panX
                                translationY = panY
                            }
                    ) {
                        if (file != null) {
                            AsyncImage(
                                model = file,
                                contentDescription = title ?: "Interactive diagram",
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
                                this.color = android.graphics.Color.WHITE
                                textSize = badgeTextPx
                                textAlign = android.graphics.Paint.Align.CENTER
                                isAntiAlias = true
                                isFakeBoldText = true
                            }

                            payload.hotspots.forEach { hs ->
                                val rects = hs.effectiveRects()
                                if (rects.isEmpty()) return@forEach
                                val isSel = selectedHotspot?.index == hs.index
                                val color = if (isSel) tokens.select else tokens.accent
                                val displayNum = DiagramCoordinateMapper.displayPinNumber(payload.hotspots, hs)

                                rects.forEach { r ->
                                    val rx = bounds.left + r[0].toFloat() * bounds.width
                                    val ry = bounds.top + r[1].toFloat() * bounds.height
                                    val rw = r[2].toFloat() * bounds.width
                                    val rh = r[3].toFloat() * bounds.height

                                    drawRect(
                                        color = color.copy(alpha = if (isSel) 0.25f else 0.14f),
                                        topLeft = Offset(rx, ry),
                                        size = Size(rw, rh)
                                    )
                                    drawRect(
                                        color = color,
                                        topLeft = Offset(rx, ry),
                                        size = Size(rw, rh),
                                        style = Stroke(width = if (isSel) 4f else 2.5f)
                                    )
                                }

                                val placement = placementById[hs.index] ?: return@forEach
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
                                            color = color.copy(alpha = 0.85f),
                                            style = Stroke(
                                                width = if (isSel) lineStrokePx * 1.35f else lineStrokePx,
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                        drawCircle(
                                            color = color,
                                            radius = anchorDotRadiusPx,
                                            center = Offset(leader.end.x, leader.end.y)
                                        )
                                    }
                                }

                                val pinCenter = Offset(placement.badgeX, placement.badgeY)
                                drawCircle(color = color, radius = placement.badgeRadius, center = pinCenter)
                                drawCircle(
                                    color = Color.White,
                                    radius = placement.badgeRadius,
                                    center = pinCenter,
                                    style = Stroke(width = lineStrokePx)
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    displayNum.toString(),
                                    pinCenter.x,
                                    pinCenter.y + badgeTextPx * 0.36f,
                                    labelPaint
                                )
                            }
                        }
                    }
                }

                val selectedPinNum = selectedHotspot?.let { DiagramCoordinateMapper.displayPinNumber(payload.hotspots, it) }

                if (isWide) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        canvasBlock(Modifier.weight(1.4f))
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(300.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.background,
                            border = BorderStroke(1.dp, tokens.border)
                        ) {
                            HotspotInspectorContent(selectedHotspot, selectedPinNum)
                        }
                    }
                } else {
                    canvasBlock(Modifier.fillMaxWidth())
                    if (selectedHotspot != null) {
                        ModalBottomSheet(
                            onDismissRequest = { selectedHotspot = null },
                            containerColor = tokens.surface
                        ) {
                            HotspotInspectorContent(
                                hotspot = selectedHotspot,
                                pinNumber = selectedPinNum,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }
                }
            }

            if (!payload.caption.isNullOrBlank()) {
                MeloberryMarkdownText(
                    markdown = payload.caption,
                    textColor = tokens.muted,
                    baseStyle = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun HotspotInspectorContent(
    hotspot: DiagramHotspotPayload?,
    pinNumber: Int?,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (hotspot == null) {
            Text("Annotation Inspector", style = MaterialTheme.typography.titleMedium, color = tokens.text)
            Text("Tap any numbered pin on the diagram to view its note.", style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = tokens.accent, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        "${pinNumber ?: (hotspot.index + 1)}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(hotspot.label, style = MaterialTheme.typography.titleMedium, color = tokens.text)
            }
            if (hotspot.note.isNotBlank()) {
                MeloberryMarkdownText(markdown = hotspot.note)
            }
        }
    }
}
