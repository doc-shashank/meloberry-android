package com.meloberry.android.data.sync

import android.content.Context
import com.meloberry.android.data.db.CachedDashboardEntity
import com.meloberry.android.data.db.ExamMutationAction
import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.PairedDesktopEntity
import com.meloberry.android.data.db.PendingExamMutationEntity
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.db.SyncDao
import com.meloberry.android.data.db.TelemetryDao
import com.meloberry.android.data.db.TelemetryStatus
import com.meloberry.android.data.pkg.MbypkgImportResult
import com.meloberry.android.data.pkg.PackageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class SyncOutcome(
    val ok: Boolean,
    val message: String,
    val telemetryUploaded: Int = 0,
    val sessionsRefreshed: Int = 0,
    val examMutationsFlushed: Int = 0
)

@Singleton
class LanSyncRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val syncDao: SyncDao,
    private val telemetryDao: TelemetryDao,
    private val libraryDao: LibraryDao,
    private val packageRepository: PackageRepository,
    private val tokenCipher: TokenCipher,
    private val mdnsDiscovery: MdnsDesktopDiscovery
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val syncMutex = Mutex()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _remoteCatalog = MutableStateFlow<List<LanCatalogSessionDto>>(emptyList())
    val remoteCatalog: StateFlow<List<LanCatalogSessionDto>> = _remoteCatalog.asStateFlow()

    val discoveredDesktops: StateFlow<List<DiscoveredDesktop>> = mdnsDiscovery.discovered

    fun observePairedDesktop(): Flow<PairedDesktopEntity?> = syncDao.observePairedDesktop()
    fun observeCachedDashboard(): Flow<CachedDashboardEntity?> = syncDao.observeCachedDashboard()
    fun observePendingTelemetryCount(): Flow<Int> = telemetryDao.observePendingCount()
    fun observePendingExamMutations(): Flow<List<PendingExamMutationEntity>> = syncDao.observePendingExamMutations()

    fun startMdnsDiscovery() {
        mdnsDiscovery.start { discovered ->
            repoScope.launch {
                applyMdnsEndpointUpdateIfMatched(discovered)
            }
        }
    }

    fun stopMdnsDiscovery() = mdnsDiscovery.stop()

    suspend fun applyMdnsEndpointUpdateIfMatched(discovered: DiscoveredDesktop) {
        val paired = syncDao.getPairedDesktop() ?: return
        if (discovered.fingerprintPrefix.isNotBlank() &&
            paired.certFingerprintSha256.startsWith(discovered.fingerprintPrefix, ignoreCase = true) &&
            (paired.host != discovered.host || paired.port != discovered.port)
        ) {
            syncDao.upsertPairedDesktop(paired.copy(host = discovered.host, port = discovered.port))
        }
    }

    suspend fun pairWithDesktop(qrData: PairingQrData, deviceName: String): Result<PairedDesktopEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val client = PinnedTlsOkHttpFactory.createPinnedClient(qrData.certFingerprintSha256)
                val body = LanSyncJson.encodePairRequest(
                    LanPairRequestDto(
                        pin = qrData.pin,
                        deviceName = deviceName.ifBlank { android.os.Build.MODEL ?: "Meloberry Android" },
                        platform = "android"
                    )
                ).toRequestBody(jsonMediaType)

                val req = Request.Builder()
                    .url("https://${qrData.host}:${qrData.port}/api/lan/pair")
                    .post(body)
                    .build()

                client.newCall(req).execute().use { resp ->
                    val respBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Pairing failed (HTTP ${resp.code}): $respBody")
                    }
                    val parsed = LanSyncJson.decodePairResponse(respBody)
                    val entity = PairedDesktopEntity(
                        deviceId = parsed.deviceId,
                        serverName = parsed.serverName.ifBlank { qrData.serverName },
                        host = qrData.host,
                        port = qrData.port,
                        certFingerprintSha256 = parsed.certFingerprintSha256.lowercase(),
                        bearerTokenCiphertext = tokenCipher.encrypt(parsed.bearerToken),
                        lastSyncedAtUtc = System.currentTimeMillis()
                    )
                    syncDao.upsertPairedDesktop(entity)
                    entity
                }
            }
        }

    suspend fun unpairDesktop() {
        syncDao.clearPairedDesktop()
        _remoteCatalog.value = emptyList()
    }

    suspend fun syncIfPaired(): SyncOutcome? {
        if (syncDao.getPairedDesktop() == null) return null
        return syncNow()
    }

    suspend fun syncNow(): SyncOutcome = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val paired = syncDao.getPairedDesktop()
                ?: return@withContext SyncOutcome(ok = false, message = "No Desktop paired yet.")

            val token = runCatching { tokenCipher.decrypt(paired.bearerTokenCiphertext) }
                .getOrElse { return@withContext SyncOutcome(ok = false, message = "Could not decrypt device token.") }
            val client = PinnedTlsOkHttpFactory.createPinnedClient(paired.certFingerprintSha256, token)
            val baseUrl = "https://${paired.host}:${paired.port}"

            // 1. Flush pending telemetry outbox (idempotent on Desktop).
            var telemetryUploaded = 0
            val pendingReports = telemetryDao.getPending()
            if (pendingReports.isNotEmpty()) {
                val reportsArrayJson = pendingReports.joinToString(",") { it.reportJson }
                val batchBody = """{"reports":[$reportsArrayJson]}""".toRequestBody(jsonMediaType)
                val req = Request.Builder().url("$baseUrl/api/lan/telemetry").post(batchBody).build()
                runCatching {
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val decoded = LanSyncJson.decodeTelemetryBatch(resp.body?.string().orEmpty())
                        pendingReports.forEachIndexed { idx, entity ->
                            val item = decoded.results.getOrNull(idx)
                            if (item?.error.isNullOrBlank()) {
                                telemetryDao.updateStatus(entity.reportId, TelemetryStatus.UPLOADED, null)
                                libraryDao.setPackagePendingSync(entity.workspaceId, pending = false)
                                telemetryUploaded++
                            } else {
                                telemetryDao.updateStatus(entity.reportId, TelemetryStatus.PENDING, item?.error)
                            }
                        }
                    }
                }.onFailure { err ->
                    pendingReports.forEach { entity ->
                        telemetryDao.updateStatus(entity.reportId, TelemetryStatus.PENDING, err.message)
                    }
                    return@withContext SyncOutcome(ok = false, message = "Desktop unreachable: ${err.message}")
                }
            }

            // 2. Flush queued offline exam target mutations.
            var examMutationsFlushed = 0
            val pendingExams = syncDao.getPendingExamMutations()
            for (mutation in pendingExams) {
                val ok = pushExamMutation(client, baseUrl, mutation)
                if (ok) {
                    syncDao.deleteExamMutation(mutation.workspaceId)
                    examMutationsFlushed++
                }
            }

            // 3. Refresh cached analytics dashboard.
            runCatching {
                val dashReq = Request.Builder().url("$baseUrl/api/lan/review/dashboard").get().build()
                client.newCall(dashReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val raw = resp.body?.string().orEmpty()
                        if (raw.isNotBlank()) {
                            syncDao.upsertCachedDashboard(
                                CachedDashboardEntity(id = 1, jsonPayload = raw, syncedAtUtc = System.currentTimeMillis())
                            )
                        }
                    }
                }
            }

            // 4. Refresh catalog & auto-update changed pinned sessions (preserving StudyProgressEntity).
            var sessionsRefreshed = 0
            runCatching {
                val catReq = Request.Builder().url("$baseUrl/api/lan/catalog").get().build()
                client.newCall(catReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("Catalog HTTP ${resp.code}")
                    val catalog = LanSyncJson.decodeCatalog(resp.body?.string().orEmpty())
                    _remoteCatalog.value = catalog.sessions

                    val pinnedPackages = libraryDao.getPackagesBySource(PackageSource.LAN_PINNED)
                    val localHashes = pinnedPackages.mapNotNull { pkg ->
                        pkg.desktopContentHash?.let { pkg.packageId to it }
                    }.toMap()
                    val toRefresh = CatalogSyncDiffCalculator.computeSessionsToRefresh(catalog.sessions, localHashes)
                    for (session in toRefresh) {
                        val refreshed = downloadAndImportSession(client, baseUrl, session.sessionId, session.contentHashSha256)
                        if (refreshed != null) sessionsRefreshed++
                    }
                }
            }.onFailure { err ->
                return@withContext SyncOutcome(
                    ok = false,
                    message = "Sync partial failure: ${err.message}",
                    telemetryUploaded = telemetryUploaded,
                    examMutationsFlushed = examMutationsFlushed
                )
            }

            syncDao.upsertPairedDesktop(paired.copy(lastSyncedAtUtc = System.currentTimeMillis()))
            SyncOutcome(
                ok = true,
                message = "Synced · $telemetryUploaded report(s), $sessionsRefreshed updated, $examMutationsFlushed exam change(s).",
                telemetryUploaded = telemetryUploaded,
                sessionsRefreshed = sessionsRefreshed,
                examMutationsFlushed = examMutationsFlushed
            )
        }
    }

    suspend fun pinSession(session: LanCatalogSessionDto): Result<SessionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val paired = syncDao.getPairedDesktop() ?: error("Pair with Desktop first.")
            val token = tokenCipher.decrypt(paired.bearerTokenCiphertext)
            val client = PinnedTlsOkHttpFactory.createPinnedClient(paired.certFingerprintSha256, token)
            downloadAndImportSession(client, "https://${paired.host}:${paired.port}", session.sessionId, session.contentHashSha256)
                ?: error("Failed to download or verify session package.")
        }
    }

    suspend fun unpinSession(sessionId: String) {
        packageRepository.deletePackage(sessionId)
    }

    suspend fun pullReviewDeck(
        mode: String,
        limit: Int,
        workspaceId: String? = null,
        leechesOnly: Boolean = false
    ): Result<SessionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val paired = syncDao.getPairedDesktop() ?: error("Pair with Desktop to pull live review decks.")
            val token = tokenCipher.decrypt(paired.bearerTokenCiphertext)
            val client = PinnedTlsOkHttpFactory.createPinnedClient(paired.certFingerprintSha256, token)
            val body = LanSyncJson.encodeDeckRequest(
                LanDeckRequestDto(mode = mode, limit = limit, workspaceId = workspaceId, leechesOnly = leechesOnly)
            ).toRequestBody(jsonMediaType)

            val req = Request.Builder()
                .url("https://${paired.host}:${paired.port}/api/lan/review/deck")
                .post(body)
                .build()

            val tempFile = File(context.cacheDir, "deck_${UUID.randomUUID()}.mbypkg")
            try {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("Deck request failed (HTTP ${resp.code}): ${resp.body?.string().orEmpty()}")
                    }
                    val stream = resp.body?.byteStream() ?: error("Empty deck stream.")
                    tempFile.outputStream().use { out -> stream.copyTo(out) }
                }

                val source = if (mode.equals("cram", ignoreCase = true)) PackageSource.CRAM_DECK else PackageSource.REVIEW_DECK
                when (val imported = packageRepository.importFromFile(tempFile, source = source)) {
                    is MbypkgImportResult.Success -> {
                        val pkgId = imported.data.manifest.id
                        libraryDao.getSessionsForPackage(pkgId).firstOrNull()
                            ?: error("Imported deck contained no playable sessions.")
                    }
                    is MbypkgImportResult.Failure -> error(imported.error.message)
                }
            } finally {
                if (tempFile.exists()) tempFile.delete()
            }
        }
    }

    suspend fun upsertExamTarget(
        workspaceId: String,
        examName: String,
        targetDateUtc: String,
        dailyCap: Int
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val mutation = PendingExamMutationEntity(
            workspaceId = workspaceId.trim(),
            action = ExamMutationAction.UPSERT,
            examName = examName.trim(),
            targetDateUtc = targetDateUtc.trim(),
            dailyCap = dailyCap.coerceIn(1, 500),
            queuedAtUtc = System.currentTimeMillis()
        )
        syncDao.upsertExamMutation(mutation)

        val paired = syncDao.getPairedDesktop() ?: return@withContext Result.success(false)
        val pushed = runCatching {
            val token = tokenCipher.decrypt(paired.bearerTokenCiphertext)
            val client = PinnedTlsOkHttpFactory.createPinnedClient(paired.certFingerprintSha256, token)
            pushExamMutation(client, "https://${paired.host}:${paired.port}", mutation)
        }.getOrDefault(false)

        if (pushed) {
            syncDao.deleteExamMutation(mutation.workspaceId)
            syncNow()
        }
        Result.success(pushed)
    }

    suspend fun deleteExamTarget(workspaceId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val mutation = PendingExamMutationEntity(
            workspaceId = workspaceId.trim(),
            action = ExamMutationAction.DELETE,
            queuedAtUtc = System.currentTimeMillis()
        )
        syncDao.upsertExamMutation(mutation)

        val paired = syncDao.getPairedDesktop() ?: return@withContext Result.success(false)
        val pushed = runCatching {
            val token = tokenCipher.decrypt(paired.bearerTokenCiphertext)
            val client = PinnedTlsOkHttpFactory.createPinnedClient(paired.certFingerprintSha256, token)
            pushExamMutation(client, "https://${paired.host}:${paired.port}", mutation)
        }.getOrDefault(false)

        if (pushed) {
            syncDao.deleteExamMutation(mutation.workspaceId)
            syncNow()
        }
        Result.success(pushed)
    }

    private fun pushExamMutation(client: okhttp3.OkHttpClient, baseUrl: String, mutation: PendingExamMutationEntity): Boolean {
        val encodedWs = URLEncoder.encode(mutation.workspaceId, Charsets.UTF_8.name()).replace("+", "%20")
        val url = "$baseUrl/api/lan/review/exams/$encodedWs"
        val req = when (mutation.action.uppercase()) {
            ExamMutationAction.DELETE -> Request.Builder().url(url).delete().build()
            ExamMutationAction.UPSERT -> {
                val payload = LanSyncJson.encodeExamTargetRequest(
                    ExamTargetRequestDto(
                        examName = mutation.examName.orEmpty(),
                        targetDateUtc = mutation.targetDateUtc.orEmpty(),
                        dailyCap = (mutation.dailyCap ?: 40).coerceIn(1, 500)
                    )
                ).toRequestBody(jsonMediaType)
                Request.Builder().url(url).put(payload).build()
            }
            else -> return false
        }
        return runCatching {
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private suspend fun downloadAndImportSession(
        client: okhttp3.OkHttpClient,
        baseUrl: String,
        sessionId: String,
        contentHash: String
    ): SessionEntity? {
        val encodedId = URLEncoder.encode(sessionId, Charsets.UTF_8.name()).replace("+", "%20")
        val req = Request.Builder().url("$baseUrl/api/lan/sessions/$encodedId/package").get().build()
        val tempFile = File(context.cacheDir, "pin_${UUID.randomUUID()}.mbypkg")
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bodyStream = resp.body?.byteStream() ?: return null
                tempFile.outputStream().use { out -> bodyStream.copyTo(out) }
            }
            when (val res = packageRepository.importFromFile(tempFile, source = PackageSource.LAN_PINNED, desktopContentHash = contentHash)) {
                is MbypkgImportResult.Success -> libraryDao.getSessionsForPackage(res.data.manifest.id).firstOrNull()
                is MbypkgImportResult.Failure -> null
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }
}
