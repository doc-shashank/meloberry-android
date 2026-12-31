package com.meloberry.android.data.model

import kotlinx.serialization.Serializable

/**
 * Exact Kotlin mirrors of Desktop's Meloberry.Infrastructure.Packaging.MbypkgDtos.cs.
 * Property declaration order is intentionally preserved for canonical manifest.json SHA-256 hashing.
 */
@Serializable
data class PackagePreviewDto(
    val title: String,
    val description: String,
    val sessionCount: Int,
    val articleCount: Int,
    val questionCount: Int,
    val assetCount: Int,
    val totalContentBytes: Long,
    val coverImagePath: String? = null
)

@Serializable
data class PackageSessionEntryDto(
    val id: String,
    val title: String,
    val description: String,
    val entryPath: String,
    val assetPrefix: String,
    val articleCount: Int = 0,
    val questionCount: Int = 0
)

@Serializable
data class PackageManifest(
    val packageVersion: String,
    val kind: String,
    val id: String,
    val exportedAtUtc: String,
    val assets: List<String> = emptyList(),
    val targetPlatform: String,
    val preview: PackagePreviewDto? = null,
    val sessions: List<PackageSessionEntryDto>? = null,
    val integrity: Map<String, String>? = null
)

@Serializable
data class SessionPackageDto(
    val id: String,
    val activeComponentId: String? = null,
    val components: List<ComponentPackageDto> = emptyList(),
    val name: String? = null,
    val description: String? = null,
    val subject: String? = null,
    val topic: String? = null
)

@Serializable
data class ArticleLinkCardDto(
    val id: String,
    val title: String = "",
    val text: String = "",
    val imagePath: String? = null
)

@Serializable
data class ComponentPackageDto(
    val id: String,
    val index: Int = 0,
    val kind: String,
    val quiz: QuizPackageDto? = null,
    val articleBlocks: List<ArticleBlockPackageDto> = emptyList(),
    val layoutOverrides: Map<String, String>? = null,
    val title: String? = null,
    val refKey: String? = null,
    val links: List<ArticleLinkCardDto>? = null
)

@Serializable
data class ArticleBlockPackageDto(
    val id: String,
    val index: Int = 0,
    val kind: String,
    val textContent: String? = null,
    val imagePath: String? = null,
    val caption: String? = null,
    val alt: String? = null,
    val calloutTone: String? = null,
    val title: String? = null,
    val refKey: String? = null,
    val payloadJson: String? = null,
    val stageIndex: Int = 0
)

@Serializable
data class QuizPackageDto(
    val id: String,
    val quizType: String = "Mixed",
    val questions: List<QuestionPackageDto> = emptyList(),
    val name: String? = null,
    val description: String? = null
)

@Serializable
data class QuestionPackageDto(
    val id: String,
    val index: Int = 0,
    val questionType: String,
    val promptText: String? = null,
    val maxOptions: Int = 0,
    val isMultiCorrect: Boolean = false,
    val options: List<OptionPackageDto> = emptyList(),
    val front: SidePackageDto? = null,
    val back: SidePackageDto? = null,
    val layoutOverrides: Map<String, String>? = null,
    val promptImagePath: String? = null,
    val explanation: String? = null,
    val refKey: String? = null,
    val payloadJson: String? = null,
    val sourceWorkspaceId: String? = null,
    val sourceQuestionId: String? = null,
    val sourceRefKey: String? = null,
    val stageIndex: Int = 0,
    val shuffleOptions: Boolean = false
)

@Serializable
data class OptionPackageDto(
    val index: Int,
    val text: String? = null,
    val imagePath: String? = null,
    val isCorrect: Boolean = false,
    val explanation: String? = null
)

@Serializable
data class SidePackageDto(
    val text: String? = null,
    val imagePath: String? = null,
    val position: String = "top",
    val isPositionExplicit: Boolean = false
)
