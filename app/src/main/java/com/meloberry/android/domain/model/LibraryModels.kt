package com.meloberry.android.domain.model

enum class PackageOrigin(val wireValue: String) {
    LOCAL_IMPORT("LOCAL_IMPORT"),
    LAN_PINNED("LAN_PINNED"),
    REVIEW_DECK("REVIEW_DECK"),
    CRAM_DECK("CRAM_DECK");

    companion object {
        fun fromWireValue(raw: String): PackageOrigin =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: LOCAL_IMPORT
    }
}

data class StudyPackage(
    val packageId: String,
    val kind: String,
    val title: String,
    val description: String,
    val origin: PackageOrigin,
    val desktopContentHash: String? = null,
    val extractedDirPath: String,
    val coverImagePath: String? = null,
    val verifiedCoverImagePath: String? = null,
    val sessionCount: Int,
    val articleCount: Int,
    val questionCount: Int,
    val isCompletedPendingSync: Boolean = false,
    val importedAtUtc: Long
)

data class StudySession(
    val sessionKey: String,
    val packageId: String,
    val sessionId: String,
    val title: String,
    val description: String,
    val subject: String,
    val topic: String,
    val articleCount: Int,
    val questionCount: Int,
    val workspaceJsonPath: String,
    val assetsRootPath: String,
    val coverImagePath: String? = null
)

data class StudyProgress(
    val sessionKey: String,
    val lastSlideIndex: Int = 0,
    val revealedStageIndex: Int = 0,
    val totalSlides: Int = 0,
    val updatedAtUtc: Long = 0L
)

enum class LibraryFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    LOCAL("Imported"),
    DECKS("Review Decks")
}

data class LibraryPackageCard(
    val pkg: StudyPackage,
    val sessions: List<StudySession>,
    val progressFraction: Float
)

data class PackageImportResult(
    val pkg: StudyPackage,
    val sessions: List<StudySession>
)

sealed class PackageImportError(override val message: String) : Exception(message) {
    class UnsupportedVersion(version: String) :
        PackageImportError("Unsupported .mbypkg version '$version'. Expected '0.0'.")

    class UnsupportedPlatform(platform: String) :
        PackageImportError("Unsupported targetPlatform '$platform'.")

    class ZipTraversal(entry: String) :
        PackageImportError("Blocked unsafe ZIP entry path: $entry")

    class SizeLimitExceeded(reason: String) :
        PackageImportError("Package exceeds security limits: $reason")

    class MissingManifest :
        PackageImportError("Archive is missing manifest.json.")

    class MissingEntry(entry: String) :
        PackageImportError("Archive is missing referenced file: $entry")

    class IntegrityMismatch(entry: String, expected: String, actual: String) :
        PackageImportError("SHA-256 mismatch for '$entry' (expected ${expected.take(12)}..., got ${actual.take(12)}...).")

    class CorruptedArchive(detail: String) :
        PackageImportError("Corrupted or invalid .mbypkg archive: $detail")
}
