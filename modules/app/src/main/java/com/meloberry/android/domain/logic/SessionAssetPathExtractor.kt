package com.meloberry.android.domain.logic

import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser

/**
 * Pure-Kotlin extractor collecting all referenced relative image asset paths across all 18 specs
 * inside a packaged study session.
 */
object SessionAssetPathExtractor {

    fun extractPaths(session: SessionPackageDto): Set<String> {
        val rawPaths = linkedSetOf<String>()

        fun addIfPresent(p: String?) {
            val trimmed = p?.trim()
            if (!trimmed.isNullOrEmpty()) {
                rawPaths.add(p)
                rawPaths.add(trimmed)
            }
        }

        for (comp in session.components) {
            comp.links?.forEach { addIfPresent(it.imagePath) }
            for (block in comp.articleBlocks) {
                addIfPresent(block.imagePath)
                if (!block.payloadJson.isNullOrBlank()) {
                    when (normalizeKind(block.kind)) {
                        "diagramexplore", "diagram" -> {
                            runCatching { SpecPayloadParser.parseDiagramExplore(block.payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                    }
                }
            }
            comp.quiz?.questions?.forEach { q ->
                addIfPresent(q.promptImagePath)
                addIfPresent(q.front?.imagePath)
                addIfPresent(q.back?.imagePath)
                q.options.forEach { addIfPresent(it.imagePath) }
                val payloadJson = q.payloadJson
                if (!payloadJson.isNullOrBlank()) {
                    when (normalizeKind(q.questionType)) {
                        "fillblank", "fillintheblank" -> {
                            runCatching { SpecPayloadParser.parseFillBlank(payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                        "assertionreason" -> {
                            runCatching { SpecPayloadParser.parseAssertionReason(payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                        "numeric" -> {
                            runCatching { SpecPayloadParser.parseNumeric(payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                        "relabel", "relabelimage" -> {
                            runCatching { SpecPayloadParser.parseRelabel(payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                        "spoterror", "spottheerror" -> {
                            runCatching { SpecPayloadParser.parseSpotError(payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                        "classify" -> {
                            runCatching { SpecPayloadParser.parseClassify(payloadJson) }
                                .getOrNull()?.items?.forEach { addIfPresent(it.imagePath) }
                        }
                        "match" -> {
                            runCatching { SpecPayloadParser.parseMatch(payloadJson) }
                                .getOrNull()?.let { match ->
                                    match.pairs.forEach { pair ->
                                        addIfPresent(pair.leftImagePath)
                                        addIfPresent(pair.rightImagePath)
                                    }
                                    match.distractors.forEach { d -> addIfPresent(d.imagePath) }
                                }
                        }
                        "mechanism" -> {
                            runCatching { SpecPayloadParser.parseMechanism(payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                        "freerecall" -> {
                            runCatching { SpecPayloadParser.parseFreeRecall(payloadJson) }
                                .getOrNull()?.let { addIfPresent(it.imagePath) }
                        }
                    }
                }
            }
        }
        return rawPaths
    }

    private fun normalizeKind(raw: String): String =
        raw.trim().replace("-", "").replace("_", "").lowercase()
}
