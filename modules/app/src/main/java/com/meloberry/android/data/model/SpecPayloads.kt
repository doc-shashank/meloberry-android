package com.meloberry.android.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AssertionReasonPayload(
    val assertion: String = "",
    val reason: String = "",
    val answer: String = "a",
    val scheme: String = "classic5",
    val explanation: String? = null
)

@Serializable
data class ClassifyBucketPayload(
    val bucketId: Int,
    val name: String = ""
)

@Serializable
data class ClassifyItemPayload(
    val itemId: Int,
    val bucketId: Int,
    val text: String = ""
)

@Serializable
data class ClassifyPayload(
    val title: String? = null,
    val buckets: List<ClassifyBucketPayload> = emptyList(),
    val items: List<ClassifyItemPayload> = emptyList(),
    val explanation: String? = null
)

@Serializable
data class DiagramHotspotPayload(
    val index: Int,
    val label: String = "",
    val note: String = "",
    val rect: List<Double> = emptyList(),
    val rects: List<List<Double>>? = null
) {
    fun effectiveRects(): List<List<Double>> =
        rects?.filter { it.size == 4 }?.takeIf { it.isNotEmpty() }
            ?: if (rect.size == 4) listOf(rect) else emptyList()
}

@Serializable
data class DiagramExplorePayload(
    val imagePath: String = "",
    val title: String? = null,
    val caption: String? = null,
    val hotspots: List<DiagramHotspotPayload> = emptyList(),
    val avoidRects: List<List<Double>>? = null
)

@Serializable
data class DiffSpecialCellPayload(
    val rowIndex: Int,
    val colIndex: Int,
    val rawText: String = "",
    val isBlank: Boolean = false,
    val blankAnswers: List<String>? = null,
    val isError: Boolean = false,
    val wrongText: String? = null,
    val corrections: List<String>? = null
)

@Serializable
data class DiffPayload(
    val mode: String = "read",
    val title: String? = null,
    val bank: Boolean = false,
    val fuzzy: Boolean = true,
    val caseSensitive: Boolean = false,
    val allowNoError: Boolean = false,
    val headers: List<String> = emptyList(),
    val alignments: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val specialCells: List<DiffSpecialCellPayload> = emptyList(),
    val explanation: String? = null
)

@Serializable
data class FillBlankSlotPayload(
    val index: Int,
    val answers: List<String> = emptyList()
)

@Serializable
data class FillBlankPayload(
    val text: String = "",
    val blanks: List<FillBlankSlotPayload> = emptyList(),
    val fuzzy: Boolean = true,
    val caseSensitive: Boolean = false,
    val explanation: String? = null
)

@Serializable
data class MatchPairPayload(
    val pairId: Int,
    val left: String = "",
    val right: String = ""
)

@Serializable
data class MatchPayload(
    val title: String? = null,
    val pairs: List<MatchPairPayload> = emptyList(),
    val distractors: List<String> = emptyList(),
    val explanation: String? = null
)

@Serializable
data class MechanismStepPayload(
    val stepId: Int,
    val orderGroup: Int = 0,
    val text: String = "",
    val isDistractor: Boolean = false
)

@Serializable
data class MechanismPayload(
    val title: String? = null,
    val steps: List<MechanismStepPayload> = emptyList(),
    val explanation: String? = null
)

@Serializable
data class NumericPayload(
    val prompt: String = "",
    val answer: Double = 0.0,
    val tolerance: Double = 0.0,
    val toleranceMode: String = "absolute",
    val unit: String? = null,
    val placeholder: String? = null,
    val imagePath: String? = null,
    val explanation: String? = null
)

@Serializable
data class RelabelBoxPayload(
    val index: Int,
    val label: String = "",
    val aliases: List<String> = emptyList(),
    val rect: List<Double> = emptyList(),
    val rects: List<List<Double>>? = null
) {
    fun effectiveRects(): List<List<Double>> =
        rects?.filter { it.size == 4 }?.takeIf { it.isNotEmpty() }
            ?: if (rect.size == 4) listOf(rect) else emptyList()
}

@Serializable
data class RelabelPayload(
    val imagePath: String = "",
    val prompt: String? = null,
    val mode: String = "bank",
    val style: String = "mask",
    val boxes: List<RelabelBoxPayload> = emptyList(),
    val distractors: List<String> = emptyList(),
    val fuzzy: Boolean = true,
    val caseSensitive: Boolean = false,
    val explanation: String? = null,
    val avoidRects: List<List<Double>>? = null
)

@Serializable
data class RevealStepPayload(
    val index: Int,
    val heading: String = "",
    val body: String = ""
)

@Serializable
data class RevealPayload(
    val title: String? = null,
    val showFirst: Boolean = true,
    val steps: List<RevealStepPayload> = emptyList()
)

@Serializable
data class SpotErrorSegmentPayload(
    val spanIndex: Int,
    val text: String = "",
    val isCandidate: Boolean = false,
    val isError: Boolean = false,
    val corrections: List<String>? = null
)

@Serializable
data class SpotErrorPayload(
    val text: String = "",
    val segments: List<SpotErrorSegmentPayload> = emptyList(),
    val requireFix: Boolean = false,
    val allowNoError: Boolean = false,
    val noError: Boolean = false,
    val imagePath: String? = null,
    val explanation: String? = null
)

@Serializable
data class TablePayload(
    val title: String? = null,
    val caption: String? = null,
    val stickyFirstCol: Boolean = false,
    val hideableCols: List<Int> = emptyList(),
    val headers: List<String> = emptyList(),
    val alignments: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val footnote: String? = null
)

object SpecPayloadParser {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseAssertionReason(raw: String): AssertionReasonPayload = json.decodeFromString(raw)
    fun parseClassify(raw: String): ClassifyPayload = json.decodeFromString(raw)
    fun parseDiagramExplore(raw: String): DiagramExplorePayload = json.decodeFromString(raw)
    fun parseDiff(raw: String): DiffPayload = json.decodeFromString(raw)
    fun parseFillBlank(raw: String): FillBlankPayload = json.decodeFromString(raw)
    fun parseMatch(raw: String): MatchPayload = json.decodeFromString(raw)
    fun parseMechanism(raw: String): MechanismPayload = json.decodeFromString(raw)
    fun parseNumeric(raw: String): NumericPayload = json.decodeFromString(raw)
    fun parseRelabel(raw: String): RelabelPayload = json.decodeFromString(raw)
    fun parseReveal(raw: String): RevealPayload = json.decodeFromString(raw)
    fun parseSpotError(raw: String): SpotErrorPayload = json.decodeFromString(raw)
    fun parseTable(raw: String): TablePayload = json.decodeFromString(raw)
}
