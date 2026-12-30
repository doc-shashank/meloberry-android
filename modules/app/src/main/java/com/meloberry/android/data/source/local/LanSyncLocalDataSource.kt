package com.meloberry.android.data.source.local

import android.os.Build
import com.meloberry.android.data.db.CachedDashboardEntity
import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.PairedDesktopEntity
import com.meloberry.android.data.db.SyncDao
import com.meloberry.android.data.db.TelemetryDao
import com.meloberry.android.data.db.TelemetryStatus
import com.meloberry.android.data.mapper.toDomain
import com.meloberry.android.data.mapper.toDomainOrNull
import com.meloberry.android.data.mapper.toEntity
import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.model.CachedAnalyticsSnapshot
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PendingExamMutation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class PairedDesktopCredentials(
    val desktop: PairedDesktop,
    val bearerToken: String
)

data class PendingTelemetryRecord(
    val reportId: String,
    val workspaceId: String,
    val reportJson: String
)

interface LanSyncLocalDataSource {
    fun observePairedDesktop(): Flow<PairedDesktop?>
    fun observeCachedDashboard(): Flow<CachedAnalyticsSnapshot?>
    fun observePendingTelemetryCount(): Flow<Int>
    fun observePendingExamMutations(): Flow<List<PendingExamMutation>>

    suspend fun getPairedDesktop(): PairedDesktop?
    suspend fun getPairedDesktopCredentials(): Result<PairedDesktopCredentials?>
    suspend fun savePairedDesktop(desktop: PairedDesktop, plainBearerToken: String)
    suspend fun updatePairedDesktopEndpoint(host: String, port: Int)
    suspend fun updatePairedDesktopLastSynced(syncedAtUtc: Long)
    suspend fun clearPairedDesktop()

    suspend fun saveCachedDashboard(rawJson: String, syncedAtUtc: Long)

    suspend fun getPendingTelemetry(): List<PendingTelemetryRecord>
    suspend fun markTelemetryUploaded(reportId: String, workspaceId: String)
    suspend fun markTelemetryFailed(reportId: String, error: String?)

    suspend fun getPendingExamMutations(): List<PendingExamMutation>
    suspend fun upsertPendingExamMutation(mutation: PendingExamMutation)
    suspend fun deletePendingExamMutation(workspaceId: String)

    suspend fun getPinnedPackageHashes(): Map<String, String>
    fun getDefaultDeviceName(): String
}

@Singleton
class RoomLanSyncLocalDataSource @Inject constructor(
    private val syncDao: SyncDao,
    private val telemetryDao: TelemetryDao,
    private val libraryDao: LibraryDao,
    private val tokenCipher: TokenCipher,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : LanSyncLocalDataSource {

    override fun observePairedDesktop(): Flow<PairedDesktop?> =
        syncDao.observePairedDesktop()
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override fun observeCachedDashboard(): Flow<CachedAnalyticsSnapshot?> =
        syncDao.observeCachedDashboard()
            .map { it?.toDomainOrNull() }
            .flowOn(ioDispatcher)

    override fun observePendingTelemetryCount(): Flow<Int> =
        telemetryDao.observePendingCount()
            .flowOn(ioDispatcher)

    override fun observePendingExamMutations(): Flow<List<PendingExamMutation>> =
        syncDao.observePendingExamMutations()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getPairedDesktop(): PairedDesktop? = withContext(ioDispatcher) {
        syncDao.getPairedDesktop()?.toDomain()
    }

    override suspend fun getPairedDesktopCredentials(): Result<PairedDesktopCredentials?> =
        withContext(ioDispatcher) {
            val entity = syncDao.getPairedDesktop() ?: return@withContext Result.success(null)
            runCatching {
                val token = tokenCipher.decrypt(entity.bearerTokenCiphertext)
                PairedDesktopCredentials(desktop = entity.toDomain(), bearerToken = token)
            }
        }

    override suspend fun savePairedDesktop(desktop: PairedDesktop, plainBearerToken: String) {
        withContext(ioDispatcher) {
            val ciphertext = tokenCipher.encrypt(plainBearerToken)
            syncDao.upsertPairedDesktop(
                PairedDesktopEntity(
                    deviceId = desktop.deviceId,
                    serverName = desktop.serverName,
                    host = desktop.host,
                    port = desktop.port,
                    certFingerprintSha256 = desktop.certFingerprintSha256.lowercase(),
                    bearerTokenCiphertext = ciphertext,
                    lastSyncedAtUtc = desktop.lastSyncedAtUtc
                )
            )
        }
    }

    override suspend fun updatePairedDesktopEndpoint(host: String, port: Int) {
        withContext(ioDispatcher) {
            val existing = syncDao.getPairedDesktop() ?: return@withContext
            if (existing.host != host || existing.port != port) {
                syncDao.upsertPairedDesktop(existing.copy(host = host, port = port))
            }
        }
    }

    override suspend fun updatePairedDesktopLastSynced(syncedAtUtc: Long) {
        withContext(ioDispatcher) {
            val existing = syncDao.getPairedDesktop() ?: return@withContext
            syncDao.upsertPairedDesktop(existing.copy(lastSyncedAtUtc = syncedAtUtc))
        }
    }

    override suspend fun clearPairedDesktop() {
        withContext(ioDispatcher) {
            syncDao.clearPairedDesktop()
        }
    }

    override suspend fun saveCachedDashboard(rawJson: String, syncedAtUtc: Long) {
        withContext(ioDispatcher) {
            syncDao.upsertCachedDashboard(
                CachedDashboardEntity(id = 1, jsonPayload = rawJson, syncedAtUtc = syncedAtUtc)
            )
        }
    }

    override suspend fun getPendingTelemetry(): List<PendingTelemetryRecord> =
        withContext(ioDispatcher) {
            telemetryDao.getPending().map {
                PendingTelemetryRecord(
                    reportId = it.reportId,
                    workspaceId = it.workspaceId,
                    reportJson = it.reportJson
                )
            }
        }

    override suspend fun markTelemetryUploaded(reportId: String, workspaceId: String) {
        withContext(ioDispatcher) {
            telemetryDao.updateStatus(reportId, TelemetryStatus.UPLOADED, null)
            libraryDao.setPackagePendingSync(workspaceId, pending = false)
        }
    }

    override suspend fun markTelemetryFailed(reportId: String, error: String?) {
        withContext(ioDispatcher) {
            telemetryDao.updateStatus(reportId, TelemetryStatus.PENDING, error)
        }
    }

    override suspend fun getPendingExamMutations(): List<PendingExamMutation> =
        withContext(ioDispatcher) {
            syncDao.getPendingExamMutations().map { it.toDomain() }
        }

    override suspend fun upsertPendingExamMutation(mutation: PendingExamMutation) {
        withContext(ioDispatcher) {
            syncDao.upsertExamMutation(mutation.toEntity())
        }
    }

    override suspend fun deletePendingExamMutation(workspaceId: String) {
        withContext(ioDispatcher) {
            syncDao.deleteExamMutation(workspaceId)
        }
    }

    override suspend fun getPinnedPackageHashes(): Map<String, String> =
        withContext(ioDispatcher) {
            libraryDao.getPackagesBySource(PackageSource.LAN_PINNED)
                .mapNotNull { pkg -> pkg.desktopContentHash?.let { pkg.packageId to it } }
                .toMap()
        }

    override fun getDefaultDeviceName(): String =
        Build.MODEL?.takeIf { it.isNotBlank() } ?: "Meloberry Android"
}
