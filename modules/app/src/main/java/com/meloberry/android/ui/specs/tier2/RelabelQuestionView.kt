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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meloberry.android.data.model.DiagramHotspotPayload
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.domain.logic.DiagramCoordinateMapper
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

        val bounds = remember(imgNaturalW, imgNaturalH, viewportSize) {
            DiagramCoordinateMapper.computeFitImageBounds(
                imgNaturalW,
                imgNaturalH,
                viewportSize.width.toFloat(),
                viewportSize.height.toFloat()
            )
        }
        val hitHotspots = remember(payload.boxes) {
            payload.boxes.map { DiagramHotspotPayload(it.index, it.label, "", it.rect) }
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
                    .height(280.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.background)
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(bounds, hitHotspots) {
                        detectTapGestures { offset ->
                            val hit = DiagramCoordinateMapper.findTappedHotspot(offset.x, offset.y, bounds, hitHotspots)
                            if (hit != null) activeBoxIndex = hit.index
                        }
                    }
            ) {
                if (file != null) {
                    AsyncImage(
                        model = file,
                        contentDescription = payload.prompt ?: "Relabel image",
                        modifier = Modifier.fillMaxSize(),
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
                    payload.boxes.forEach { box ->
                        if (box.rect.size < 4) return@forEach
                        val rx = bounds.left + box.rect[0].toFloat() * bounds.width
                        val ry = bounds.top + box.rect[1].toFloat() * bounds.height
                        val rw = box.rect[2].toFloat() * bounds.width
                        val rh = box.rect[3].toFloat() * bounds.height
                        val boxRes = evaluation?.subItemResults?.firstOrNull { it.subItemId == "box_${box.index}" }
                        val isActive = activeBoxIndex == box.index
                        val fill = when {
                            boxRes?.passed == true -> tokens.ok.copy(alpha = 0.8f)
                            boxRes?.passed == false -> tokens.bad.copy(alpha = 0.8f)
                            isActive -> tokens.select.copy(alpha = 0.9f)
                            else -> Color(0xFF18181B).copy(alpha = 0.88f)
                        }
                        drawRect(color = fill, topLeft = Offset(rx, ry), size = Size(rw, rh))
                        if (isActive) {
                            drawRect(color = Color.White, topLeft = Offset(rx, ry), size = Size(rw, rh), style = Stroke(width = 4f))
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            "#${box.index}",
                            rx + rw / 2f,
                            ry + rh / 2f + 7f,
                            android.graphics.Paint().apply {
                                color = android.graphics.Color.WHITE
                                textSize = 20f
                                textAlign = android.graphics.Paint.Align.CENTER
                                isAntiAlias = true
                                isFakeBoldText = true
                            }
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
