package com.meloberry.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM packages ORDER BY importedAtUtc DESC")
    fun observePackages(): Flow<List<PackageEntity>>

    @Query("SELECT * FROM packages WHERE packageId = :packageId LIMIT 1")
    suspend fun getPackageById(packageId: String): PackageEntity?

    @Query("SELECT * FROM packages WHERE source = :source")
    suspend fun getPackagesBySource(source: String): List<PackageEntity>

    @Query("SELECT * FROM sessions ORDER BY title ASC")
    fun observeAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE packageId = :packageId ORDER BY title ASC")
    suspend fun getSessionsForPackage(packageId: String): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE sessionKey = :sessionKey LIMIT 1")
    suspend fun getSessionByKey(sessionKey: String): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPackage(pkg: PackageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessions(sessions: List<SessionEntity>)

    @Query("DELETE FROM sessions WHERE packageId = :packageId")
    suspend fun deleteSessionsForPackage(packageId: String)

    @Query("DELETE FROM packages WHERE packageId = :packageId")
    suspend fun deletePackageById(packageId: String)

    @Query("UPDATE packages SET isCompletedPendingSync = :pending WHERE packageId = :packageId")
    suspend fun setPackagePendingSync(packageId: String, pending: Boolean)

    @Transaction
    suspend fun replacePackageWithSessions(pkg: PackageEntity, sessions: List<SessionEntity>) {
        upsertPackage(pkg)
        deleteSessionsForPackage(pkg.packageId)
        upsertSessions(sessions)
    }
}

@Dao
interface StudyProgressDao {
    @Query("SELECT * FROM study_progress")
    fun observeAllProgress(): Flow<List<StudyProgressEntity>>

    @Query("SELECT * FROM study_progress WHERE sessionKey = :sessionKey LIMIT 1")
    suspend fun getProgress(sessionKey: String): StudyProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: StudyProgressEntity)

    @Query("DELETE FROM study_progress WHERE sessionKey = :sessionKey")
    suspend fun deleteProgress(sessionKey: String)
}

@Dao
interface TelemetryDao {
    @Query("SELECT * FROM pending_telemetry WHERE status = 'PENDING' ORDER BY createdAtUtc ASC")
    suspend fun getPending(): List<PendingTelemetryEntity>

    @Query("SELECT COUNT(*) FROM pending_telemetry WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReport(entity: PendingTelemetryEntity): Long

    @Query("UPDATE pending_telemetry SET status = :status, attemptCount = attemptCount + 1, lastError = :lastError WHERE reportId = :reportId")
    suspend fun updateStatus(reportId: String, status: String, lastError: String?)
}

@Dao
interface SyncDao {
    @Query("SELECT * FROM paired_desktop LIMIT 1")
    fun observePairedDesktop(): Flow<PairedDesktopEntity?>

    @Query("SELECT * FROM paired_desktop LIMIT 1")
    suspend fun getPairedDesktop(): PairedDesktopEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPairedDesktop(entity: PairedDesktopEntity)

    @Query("DELETE FROM paired_desktop")
    suspend fun clearPairedDesktop()

    @Query("SELECT * FROM cached_dashboard WHERE id = 1 LIMIT 1")
    fun observeCachedDashboard(): Flow<CachedDashboardEntity?>

    @Query("SELECT * FROM cached_dashboard WHERE id = 1 LIMIT 1")
    suspend fun getCachedDashboard(): CachedDashboardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedDashboard(entity: CachedDashboardEntity)

    @Query("SELECT * FROM pending_exam_mutations ORDER BY queuedAtUtc ASC")
    suspend fun getPendingExamMutations(): List<PendingExamMutationEntity>

    @Query("SELECT * FROM pending_exam_mutations ORDER BY queuedAtUtc ASC")
    fun observePendingExamMutations(): Flow<List<PendingExamMutationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExamMutation(mutation: PendingExamMutationEntity)

    @Query("DELETE FROM pending_exam_mutations WHERE workspaceId = :workspaceId")
    suspend fun deleteExamMutation(workspaceId: String)
}
