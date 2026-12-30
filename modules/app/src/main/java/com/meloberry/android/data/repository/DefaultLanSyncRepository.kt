package com.meloberry.android.data.repository

import com.meloberry.android.data.source.local.LanSyncLocalDataSource
import com.meloberry.android.data.source.local.PendingTelemetryRecord
import com.meloberry.android.data.source.remote.DEVICE_REVOKED_MESSAGE
import com.meloberry.android.data.source.remote.LanSyncRemoteDataSource
import com.meloberry.android.data.source.remote.MdnsDesktopDiscovery
import com.meloberry.android.data.source.remote.RemoteCallResult
import com.meloberry.android.di.ApplicationScope
import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.logic.CatalogSyncDiffCalculator
import com.meloberry.android.domain.model.CachedAnalyticsSnapshot
import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.ExamMutationKind
import com.meloberry.android.domain.model.ExamMutationOutcome
import com.meloberry.android.domain.model.ExamMutationPushResult
import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.StudySession
import com.meloberry.android.domain.model.SyncOutcome
import com.meloberry.android.domain.repository.LanSyncRepository
import com.meloberry.android.domain.repository.PackageRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultLanSyncRepository @Inject constructor(
    private val localDataSource: LanSyncLocalDataSource,
    private val remoteDataSource: LanSyncRemoteDataSource,
    private val mdnsDiscovery: MdnsDesktopDiscovery,
    private val packageRepository: PackageRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val externalScope: CoroutineScope
) : LanSyncRepository {

    private val syncMutex = Mutex()

    private val _remoteCatalog = MutableStateFlow<List<RemoteCatalogSession>>(emptyList())
    override val remoteCatalog: StateFlow<List<RemoteCatalogSession>> = _remoteCatalog.asStateFlow()

    private val _isDeviceRevoked = MutableStateFlow(false)
    override val isDeviceRevoked: StateFlow<Boolean> = _isDeviceRevoked.asStateFlow()

    override val discoveredDesktops: StateFlow<List<DiscoveredDesktop>> = mdnsDiscovery.discovered

    override fun observePairedDesktop(): Flow<PairedDesktop?> = localDataSource.observePairedDesktop()
    override fun observeCachedDashboard(): Flow<CachedAnalyticsSnapshot?> = localDataSource.observeCachedDashboard()
    override fun observePendingTelemetryCount(): Flow<Int> = localDataSource.observePendingTelemetryCount()
    override fun observePendingExamMutations(): Flow<List<PendingExamMutation>> = localDataSource.observePendingExamMutations()

    override fun startMdnsDiscovery() {
        mdnsDiscovery.start { discovered ->
            externalScope.launch(ioDispatcher) {
                applyMdnsEndpointUpdateIfMatched(discovered)
            }
        }
    }

    override fun stopMdnsDiscovery() = mdnsDiscovery.stop()

    internal suspend fun applyMdnsEndpointUpdateIfMatched(discovered: DiscoveredDesktop) {
        val paired = localDataSource.getPairedDesktop() ?: return
        if (discovered.fingerprintPrefix.isNotBlank() &&
            paired.certFingerprintSha256.startsWith(discovered.fingerprintPrefix, ignoreCase = true) &&
            (paired.host != discovered.host || paired.port != discovered.port)
        ) {
            localDataSource.updatePairedDesktopEndpoint(discovered.host, discovered.port)
        }
    }

    override suspend fun pairWithDesktop(
        qrData: PairingQrData,
        deviceName: String?
    ): Result<PairedDesktop> = withContext(ioDispatcher) {
        val effectiveName = deviceName?.trim()?.takeIf { it.isNotEmpty() }
            ?: localDataSource.getDefaultDeviceName()

        remoteDataSource.pair(qrData, effectiveName).map { parsed ->
            val desktop = PairedDesktop(
                deviceId = parsed.deviceId,
                serverName = parsed.serverName.ifBlank { qrData.serverName },
                host = qrData.host,
                port = qrData.port,
                certFingerprintSha256 = parsed.certFingerprintSha256.lowercase(),
                lastSyncedAtUtc = System.currentTimeMillis()
            )
            localDataSource.savePairedDesktop(desktop, parsed.bearerToken)
            _isDeviceRevoked.value = false
            desktop
        }
    }

    override suspend fun unpairDesktop() {
        externalScope.async(ioDispatcher) {
            localDataSource.clearPairedDesktop()
            _remoteCatalog.value = emptyList()
            _isDeviceRevoked.value = false
        }.await()
    }

    override suspend fun syncIfPaired(): SyncOutcome {
        if (localDataSource.getPairedDesktop() == null) return SyncOutcome.NotPaired
        return syncNow()
    }

    override suspend fun syncNow(): SyncOutcome = externalScope.async(ioDispatcher) {
        syncMutex.withLock {
            val credsResult = localDataSource.getPairedDesktopCredentials()
            val creds = credsResult.getOrElse {
                return@withLock SyncOutcome.OfflineOrFailed("Could not decrypt device token.")
            } ?: return@withLock SyncOutcome.NotPaired

            // 1. Flush pending telemetry outbox (idempotent on Desktop).
            var telemetryUploaded = 0
            val pendingReports = localDataSource.getPendingTelemetry()
            if (pendingReports.isNotEmpty()) {
                val validReports = mutableListOf<Pair<PendingTelemetryRecord, JsonElement>>()
                for (record in pendingReports) {
                    val elem = runCatching { Json.parseToJsonElement(record.reportJson) }.getOrNull()
                    if (elem != null) {
                        validReports.add(record to elem)
                    } else {
                        localDataSource.markTelemetryFailed(record.reportId, "Malformed local telemetry JSON.")
                    }
                }

                if (validReports.isNotEmpty()) {
                    when (val uploadRes = remoteDataSource.uploadTelemetryBatch(creds, validReports.map { it.second })) {
                        is RemoteCallResult.Unauthorized -> {
                            _isDeviceRevoked.value = true
                            return@withLock SyncOutcome.Revoked(uploadRes.message)
                        }
                        is RemoteCallResult.Failure -> {
                            validReports.forEach { (rec, _) ->
                                localDataSource.markTelemetryFailed(rec.reportId, uploadRes.message)
                            }
                            return@withLock SyncOutcome.OfflineOrFailed("Desktop unreachable: ${uploadRes.message}")
                        }
                        is RemoteCallResult.Success -> {
                            validReports.forEachIndexed { idx, (rec, _) ->
                                val item = uploadRes.value.results.getOrNull(idx)
                                if (item?.error.isNullOrBlank()) {
                                    localDataSource.markTelemetryUploaded(rec.reportId, rec.workspaceId)
                                    telemetryUploaded++
                                } else {
                                    localDataSource.markTelemetryFailed(rec.reportId, item?.error)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Flush queued offline exam target mutations.
            var examsSynced = 0
            var examsRejected = 0
            val rejectedMessages = mutableListOf<String>()
            val pendingExams = localDataSource.getPendingExamMutations()
            for (mutation in pendingExams) {
                when (val pushRes = remoteDataSource.pushExamMutation(creds, mutation)) {
                    is ExamMutationPushResult.Accepted -> {
                        localDataSource.deletePendingExamMutation(mutation.workspaceId)
                        examsSynced++
                    }
                    is ExamMutationPushResult.Revoked -> {
                        _isDeviceRevoked.value = true
                        return@withLock SyncOutcome.Revoked(pushRes.message)
                    }
                    is ExamMutationPushResult.Rejected -> {
                        localDataSource.deletePendingExamMutation(mutation.workspaceId)
                        examsRejected++
                        rejectedMessages.add(pushRes.message)
                    }
                    is ExamMutationPushResult.TransientFailure -> {
                        // Keep queued for next retry.
                    }
                }
            }

            // 3. Refresh cached analytics dashboard.
            var dashboardError: String? = null
            when (val dashRes = remoteDataSource.fetchDashboardRawJson(creds)) {
                is RemoteCallResult.Unauthorized -> {
                    _isDeviceRevoked.value = true
                    return@withLock SyncOutcome.Revoked(dashRes.message)
                }
                is RemoteCallResult.Failure -> {
                    dashboardError = dashRes.message
                }
                is RemoteCallResult.Success -> {
                    if (dashRes.value.isNotBlank()) {
                        localDataSource.saveCachedDashboard(dashRes.value, System.currentTimeMillis())
                    }
                }
            }

            // 4. Refresh catalog & auto-update changed pinned sessions (preserving StudyProgressEntity).
            var refreshedPinned = 0
            val catalogSessions = when (val catRes = remoteDataSource.fetchCatalog(creds)) {
                is RemoteCallResult.Unauthorized -> {
                    _isDeviceRevoked.value = true
                    return@withLock SyncOutcome.Revoked(catRes.message)
                }
                is RemoteCallResult.Failure -> {
                    return@withLock SyncOutcome.OfflineOrFailed("Sync partial failure: ${catRes.message}")
                }
                is RemoteCallResult.Success -> {
                    _remoteCatalog.value = catRes.value
                    catRes.value
                }
            }

            val localHashes = localDataSource.getPinnedPackageHashes()
            val toRefresh = CatalogSyncDiffCalculator.computeSessionsToRefresh(catalogSessions, localHashes)
            for (session in toRefresh) {
                when (val dl = remoteDataSource.downloadSessionPackage(creds, session.sessionId)) {
                    is RemoteCallResult.Unauthorized -> {
                        _isDeviceRevoked.value = true
                        return@withLock SyncOutcome.Revoked(dl.message)
                    }
                    is RemoteCallResult.Failure -> Unit
                    is RemoteCallResult.Success -> {
                        try {
                            val imported = packageRepository.importFromFilePath(
                                filePath = dl.value,
                                origin = PackageOrigin.LAN_PINNED,
                                desktopContentHash = session.contentHashSha256
                            )
                            if (imported.isSuccess) refreshedPinned++
                        } finally {
                            remoteDataSource.deleteTempFile(dl.value)
                        }
                    }
                }
            }

            _isDeviceRevoked.value = false
            localDataSource.updatePairedDesktopLastSynced(System.currentTimeMillis())

            if (dashboardError != null) {
                return@withLock SyncOutcome.OfflineOrFailed(
                    "Partial sync · Analytics refresh failed ($dashboardError)."
                )
            }

            if (examsRejected > 0) {
                return@withLock SyncOutcome.OfflineOrFailed(
                    "Synced, but $examsRejected exam target change(s) were rejected: ${rejectedMessages.first()}"
                )
            }

            SyncOutcome.Success(
                telemetryUploaded = telemetryUploaded,
                examsSynced = examsSynced,
                examsRejected = examsRejected,
                refreshedPinnedSessions = refreshedPinned,
                catalogCount = catalogSessions.size
            )
        }
    }.await()

    override suspend fun refreshRemoteCatalog(): Result<List<RemoteCatalogSession>> =
        withContext(ioDispatcher) {
            val creds = localDataSource.getPairedDesktopCredentials().getOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Pair with Desktop first."))
            when (val res = remoteDataSource.fetchCatalog(creds)) {
                is RemoteCallResult.Unauthorized -> {
                    _isDeviceRevoked.value = true
                    Result.failure(IllegalStateException(res.message))
                }
                is RemoteCallResult.Failure -> Result.failure(IllegalStateException(res.message))
                is RemoteCallResult.Success -> {
                    _remoteCatalog.value = res.value
                    Result.success(res.value)
                }
            }
        }

    override suspend fun pinSession(session: RemoteCatalogSession): Result<PackageImportResult> =
        withContext(ioDispatcher) {
            val creds = localDataSource.getPairedDesktopCredentials().getOrElse {
                return@withContext Result.failure(it)
            } ?: return@withContext Result.failure(IllegalStateException("Pair with Desktop first."))

            when (val dl = remoteDataSource.downloadSessionPackage(creds, session.sessionId)) {
                is RemoteCallResult.Unauthorized -> {
                    _isDeviceRevoked.value = true
                    Result.failure(IllegalStateException(dl.message))
                }
                is RemoteCallResult.Failure -> Result.failure(IllegalStateException(dl.message))
                is RemoteCallResult.Success -> {
                    try {
                        packageRepository.importFromFilePath(
                            filePath = dl.value,
                            origin = PackageOrigin.LAN_PINNED,
                            desktopContentHash = session.contentHashSha256
                        )
                    } finally {
                        remoteDataSource.deleteTempFile(dl.value)
                    }
                }
            }
        }

    override suspend fun unpinSession(sessionId: String) {
        packageRepository.deletePackage(sessionId)
    }

    override suspend fun pullReviewDeck(
        mode: String,
        limit: Int,
        workspaceId: String?,
        leechesOnly: Boolean
    ): Result<StudySession> = withContext(ioDispatcher) {
        val creds = localDataSource.getPairedDesktopCredentials().getOrElse {
            return@withContext Result.failure(it)
        } ?: return@withContext Result.failure(
            IllegalStateException("Pair with Desktop to pull live review decks.")
        )

        when (val dl = remoteDataSource.downloadReviewDeckPackage(creds, mode, limit, workspaceId, leechesOnly)) {
            is RemoteCallResult.Unauthorized -> {
                _isDeviceRevoked.value = true
                Result.failure(IllegalStateException(dl.message))
            }
            is RemoteCallResult.Failure -> Result.failure(IllegalStateException(dl.message))
            is RemoteCallResult.Success -> {
                try {
                    val origin = if (mode.equals("cram", ignoreCase = true)) {
                        PackageOrigin.CRAM_DECK
                    } else {
                        PackageOrigin.REVIEW_DECK
                    }
                    packageRepository.importFromFilePath(dl.value, origin = origin).mapCatching { imported ->
                        imported.sessions.firstOrNull()
                            ?: error("Imported deck contained no playable sessions.")
                    }
                } finally {
                    remoteDataSource.deleteTempFile(dl.value)
                }
            }
        }
    }

    override suspend fun upsertExamTarget(
        workspaceId: String,
        examName: String,
        targetDateUtc: String,
        dailyCap: Int
    ): ExamMutationOutcome = executeExamMutation(
        PendingExamMutation(
            workspaceId = workspaceId.trim(),
            kind = ExamMutationKind.UPSERT,
            examName = examName.trim(),
            targetDateUtc = targetDateUtc.trim(),
            dailyCap = dailyCap.coerceIn(1, 500),
            queuedAtUtc = System.currentTimeMillis()
        )
    )

    override suspend fun deleteExamTarget(workspaceId: String): ExamMutationOutcome =
        executeExamMutation(
            PendingExamMutation(
                workspaceId = workspaceId.trim(),
                kind = ExamMutationKind.DELETE,
                queuedAtUtc = System.currentTimeMillis()
            )
        )

    private suspend fun executeExamMutation(mutation: PendingExamMutation): ExamMutationOutcome =
        externalScope.async(ioDispatcher) {
            localDataSource.upsertPendingExamMutation(mutation)
            val creds = localDataSource.getPairedDesktopCredentials().getOrNull()
                ?: return@async ExamMutationOutcome.QueuedOffline("Desktop not paired; saved locally.")

            when (val pushRes = remoteDataSource.pushExamMutation(creds, mutation)) {
                is ExamMutationPushResult.Accepted -> {
                    localDataSource.deletePendingExamMutation(mutation.workspaceId)
                    syncNow()
                    ExamMutationOutcome.Synced
                }
                is ExamMutationPushResult.Revoked -> {
                    _isDeviceRevoked.value = true
                    ExamMutationOutcome.Revoked(DEVICE_REVOKED_MESSAGE)
                }
                is ExamMutationPushResult.Rejected -> {
                    localDataSource.deletePendingExamMutation(mutation.workspaceId)
                    ExamMutationOutcome.Rejected(pushRes.message)
                }
                is ExamMutationPushResult.TransientFailure -> {
                    ExamMutationOutcome.QueuedOffline(pushRes.message)
                }
            }
        }.await()
}
