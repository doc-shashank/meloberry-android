package com.meloberry.android.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class AssertionReasonCustomOptionPayload(
    val code: String = "",
    val label: String = ""
)

@Serializable
data class AssertionReasonPayload(
    val assertion: String = "",
    val reason: String = "",
    val answer: String = "both-explain",
    val scheme: String = "4opt",
    val explanation: String? = null,
    val imagePath: String? = null,
    val customOptions: List<AssertionReasonCustomOptionPayload>? = null
)

@Serializable
data class ClassifyBucketPayload(
    val bucketId: Int,
    val name: String = ""
)

@Serializable
data class ClassifyItemPayload(
    val itemId: Int,
    val bucketId: Int? = null,
    val text: String? = null,
    val imagePath: String? = null,
    val isDistractor: Boolean = false
)

@Serializable
data class ClassifyPayload(
    val title: String? = null,
    val buckets: List<ClassifyBucketPayload> = emptyList(),
    val items: List<ClassifyItemPayload> = emptyList(),
    val explanation: String? = null,
    val shuffleBank: Boolean = true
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
    val corrections: List<String>? = null,
    val blankSlots: List<FillBlankSlotPayload>? = null
)

@Serializable
data class DiffPayload(
    val mode: String = "fill",
    val title: String? = null,
    val bank: Boolean = false,
    val fuzzy: Boolean = true,
    val caseSensitive: Boolean = false,
    val allowNoError: Boolean = false,
    val headers: List<String> = emptyList(),
    val alignments: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val specialCells: List<DiffSpecialCellPayload> = emptyList(),
    val explanation: String? = null,
    val placeholder: String? = null,
    val distractors: List<String>? = null,
    val requireFix: Boolean = false,
    val shuffleBank: Boolean = true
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
    val explanation: String? = null,
    val placeholder: String? = null,
    val imagePath: String? = null
)

@Serializable
data class MatchPairPayload(
    val pairId: Int,
    val left: String? = null,
    val right: String? = null,
    val leftImagePath: String? = null,
    val rightImagePath: String? = null
)

@Serializable(with = MatchDistractorSerializer::class)
data class MatchDistractorPayload(
    val text: String? = null,
    val imagePath: String? = null
)

object MatchDistractorSerializer : KSerializer<MatchDistractorPayload> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("MatchDistractorPayload")
    override fun deserialize(decoder: Decoder): MatchDistractorPayload {
        val jsonDecoder = decoder as? JsonDecoder
            ?: return MatchDistractorPayload(text = decoder.decodeString())
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> MatchDistractorPayload(text = element.contentOrNull)
            is JsonObject -> MatchDistractorPayload(
                text = element["text"]?.jsonPrimitive?.contentOrNull,
                imagePath = element["imagePath"]?.jsonPrimitive?.contentOrNull
            )
            else -> MatchDistractorPayload()
        }
    }
    override fun serialize(encoder: Encoder, value: MatchDistractorPayload) {
        val img = value.imagePath?.trim()
        if (img.isNullOrEmpty()) {
            encoder.encodeString(value.text.orEmpty())
            return
        }
        val jsonEncoder = encoder as? JsonEncoder
        if (jsonEncoder != null) {
            val obj = buildJsonObject {
                value.text?.takeIf { it.isNotBlank() }?.let { put("text", it) }
                put("imagePath", img)
            }
            jsonEncoder.encodeJsonElement(obj)
        } else {
            encoder.encodeString(value.text.orEmpty())
        }
    }
}

@Serializable
data class MatchPayload(
    val title: String? = null,
    val pairs: List<MatchPairPayload> = emptyList(),
    val distractors: List<MatchDistractorPayload> = emptyList(),
    val explanation: String? = null,
    val leftHeader: String? = null,
    val rightHeader: String? = null,
    val shuffleBank: Boolean = true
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
    val explanation: String? = null,
    val imagePath: String? = null,
    val showTargetCount: Boolean = false,
    val shuffleBank: Boolean = true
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
    val explanation: String? = null,
    val unitAliases: List<String>? = null,
    val imagePosition: String = "above"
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
    val style: String = "solid",
    val boxes: List<RelabelBoxPayload> = emptyList(),
    val distractors: List<String> = emptyList(),
    val fuzzy: Boolean = true,
    val caseSensitive: Boolean = false,
    val explanation: String? = null,
    val avoidRects: List<List<Double>>? = null,
    val uniformMaskWidth: Boolean = false,
    val shuffleBank: Boolean = true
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
    val spanIndex: Int? = null,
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

@Serializable
data class FreeRecallPayload(
    val prompt: String = "",
    val modelAnswer: String = "",
    val keyPoints: List<String>? = null,
    val placeholder: String? = null,
    val explanation: String? = null,
    val imagePath: String? = null,
    val imagePosition: String = "above"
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
    fun parseFreeRecall(raw: String): FreeRecallPayload = json.decodeFromString(raw)
    fun parseMatch(raw: String): MatchPayload = json.decodeFromString(raw)
    fun parseMechanism(raw: String): MechanismPayload = json.decodeFromString(raw)
    fun parseNumeric(raw: String): NumericPayload = json.decodeFromString(raw)
    fun parseRelabel(raw: String): RelabelPayload = json.decodeFromString(raw)
    fun parseReveal(raw: String): RevealPayload = json.decodeFromString(raw)
    fun parseSpotError(raw: String): SpotErrorPayload = json.decodeFromString(raw)
    fun parseTable(raw: String): TablePayload = json.decodeFromString(raw)
}
