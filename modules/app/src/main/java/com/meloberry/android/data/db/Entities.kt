package com.meloberry.android.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object PackageSource {
    const val LOCAL_IMPORT = "LOCAL_IMPORT"
    const val LAN_PINNED = "LAN_PINNED"
    const val REVIEW_DECK = "REVIEW_DECK"
    const val CRAM_DECK = "CRAM_DECK"
}

object TelemetryStatus {
    const val PENDING = "PENDING"
    const val UPLOADED = "UPLOADED"
}

object ExamMutationAction {
    const val UPSERT = "UPSERT"
    const val DELETE = "DELETE"
}

@Entity(tableName = "packages")
data class PackageEntity(
    @PrimaryKey val packageId: String,
    val kind: String,
    val title: String,
    val description: String,
    val source: String,
    val desktopContentHash: String? = null,
    val extractedDirPath: String,
    val coverImagePath: String? = null,
    val sessionCount: Int,
    val articleCount: Int,
    val questionCount: Int,
    val isCompletedPendingSync: Boolean = false,
    val importedAtUtc: Long
)

@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = PackageEntity::class,
            parentColumns = ["packageId"],
            childColumns = ["packageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("packageId")]
)
data class SessionEntity(
    @PrimaryKey val sessionKey: String,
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

@Entity(tableName = "study_progress")
data class StudyProgressEntity(
    @PrimaryKey val sessionKey: String,
    val lastSlideIndex: Int = 0,
    val revealedStageIndex: Int = 0,
    val totalSlides: Int = 0,
    val updatedAtUtc: Long = 0L,
    val freeRecallDraftsJson: String? = null
)

@Entity(
    tableName = "pending_telemetry",
    indices = [Index("status"), Index(value = ["workspaceId", "completedAtUtc"], unique = true)]
)
data class PendingTelemetryEntity(
    @PrimaryKey val reportId: String,
    val workspaceId: String,
    val completedAtUtc: String,
    val sessionMode: String,
    val reportJson: String,
    val status: String = TelemetryStatus.PENDING,
    val attemptCount: Int = 0,
    val lastError: String? = null,
    val createdAtUtc: Long
)

@Entity(tableName = "paired_desktop")
data class PairedDesktopEntity(
    @PrimaryKey val deviceId: String,
    val serverName: String,
    val host: String,
    val port: Int,
    val certFingerprintSha256: String,
    val bearerTokenCiphertext: String,
    val lastSyncedAtUtc: Long? = null
)

@Entity(tableName = "cached_dashboard")
data class CachedDashboardEntity(
    @PrimaryKey val id: Int = 1,
    val jsonPayload: String,
    val syncedAtUtc: Long
)

@Entity(tableName = "pending_exam_mutations")
data class PendingExamMutationEntity(
    @PrimaryKey val workspaceId: String,
    val action: String,
    val examName: String? = null,
    val targetDateUtc: String? = null,
    val dailyCap: Int? = null,
    val queuedAtUtc: Long
)
