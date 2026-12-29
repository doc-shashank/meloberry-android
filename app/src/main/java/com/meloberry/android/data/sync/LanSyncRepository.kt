package com.meloberry.android.data.sync

import android.content.Context
import com.meloberry.android.data.db.CachedDashboardEntity
import com.meloberry.android.data.db.ExamMutationAction
import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.PairedDesktopEntity
import com.meloberry.android.data.db.PendingExamMutationEntity
import com.meloberry.android.data.db.PendingTelemetryEntity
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
    val examMutationsFlushed: Int = 0,
    val isUnauthorized: Boolean = false,
    val droppedInvalidMutations: Int = 0
)

data class ExamMutationOutcome(
    val pushed: Boolean,
    val rejectedMessage: String? = null,
    val isUnauthorized: Boolean = false
)

sealed class ExamMutationPushResult {
    data object Success : ExamMutationPushResult()
    data object Unauthorized401 : ExamMutationPushResult()
    data class RejectedClientError(val code: Int, val message: String) : ExamMutationPushResult()
    data class TransientFailure(val message: String) : ExamMutationPushResult()
}

internal fun extractServerErrorMessage(rawBody: String): String {
    val trimmed = rawBody.trim()
    if (trimmed.isEmpty()) return ""
    val parsed = runCatching { Json.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject
    if (parsed != null) {
        val errField = parsed["error"]
        when (errField) {
            is JsonPrimitive -> errField.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
            is JsonObject -> errField["message"]?.let { msg ->
                (msg as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
            }
            else -> Unit
        }
        (parsed["message"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return trimmed.take(200)
}

fun classifyExamMutationHttpResponse(code: Int, body: String): ExamMutationPushResult = when {
    code in 200..299 -> ExamMutationPushResult.Success
    code == 401 -> ExamMutationPushResult.Unauthorized401
    code == 429 || code >= 500 -> {
        val detail = extractServerErrorMessage(body)
        ExamMutationPushResult.TransientFailure(if (detail.isNotBlank()) "HTTP $code: $detail" else "HTTP $code")
    }
    code in 400..499 -> {
        val detail = extractServerErrorMessage(body)
        ExamMutationPushResult.RejectedClientError(
            code = code,
            message = detail.ifBlank { "Exam target rejected by Desktop (HTTP $code)." }
        )
    }
    else -> ExamMutationPushResult.TransientFailure("HTTP $code")
}

private class LanUnauthorizedException(message: String) : IllegalStateException(message)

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
    companion object {
        const val DEVICE_REVOKED_MESSAGE =
            "This device was revoked in Meloberry Studio. Tap Re-pair to reconnect."
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val syncMutex = Mutex()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _remoteCatalog = MutableStateFlow<List<LanCatalogSessionDto>>(emptyList())
    val remoteCatalog: StateFlow<List<LanCatalogSessionDto>> = _remoteCatalog.asStateFlow()

    private val _isDeviceRevoked = MutableStateFlow(false)
    val isDeviceRevoked: StateFlow<Boolean> = _isDeviceRevoked.asStateFlow()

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
                        val detail = extractServerErrorMessage(respBody).ifBlank { respBody }
                        error("Pairing failed (HTTP ${resp.code}): $detail")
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
                    _isDeviceRevoked.value = false
                    entity
                }
            }
        }

    suspend fun unpairDesktop() {
        syncDao.clearPairedDesktop()
        _remoteCatalog.value = emptyList()
        _isDeviceRevoked.value = false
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
                val validReports = mutableListOf<Pair<PendingTelemetryEntity, JsonElement>>()
                for (entity in pendingReports) {
                    val elem = runCatching { Json.parseToJsonElement(entity.reportJson) }.getOrNull()
                    if (elem != null) {
                        validReports.add(entity to elem)
                    } else {
                        telemetryDao.updateStatus(entity.reportId, TelemetryStatus.PENDING, "Malformed local telemetry JSON.")
                    }
                }

                if (validReports.isNotEmpty()) {
                    val batchPayload = JsonObject(mapOf("reports" to JsonArray(validReports.map { it.second }))).toString()
                    val batchBody = batchPayload.toRequestBody(jsonMediaType)
                    val req = Request.Builder().url("$baseUrl/api/lan/telemetry").post(batchBody).build()
                    val telemetryResult = runCatching {
                        client.newCall(req).execute().use { resp ->
                            if (resp.code == 401) throw LanUnauthorizedException(DEVICE_REVOKED_MESSAGE)
                            val rawBody = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) {
                                val detail = extractServerErrorMessage(rawBody)
                                error(if (detail.isNotBlank()) "HTTP ${resp.code}: $detail" else "HTTP ${resp.code}")
                            }
                            val decoded = LanSyncJson.decodeTelemetryBatch(rawBody)
                            validReports.forEachIndexed { idx, (entity, _) ->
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
                    }
                    telemetryResult.onFailure { err ->
                        if (err is LanUnauthorizedException) {
                            return@withContext markRevokedOutcome()
                        }
                        validReports.forEach { (entity, _) ->
                            telemetryDao.updateStatus(entity.reportId, TelemetryStatus.PENDING, err.message)
                        }
                        return@withContext SyncOutcome(ok = false, message = "Desktop unreachable: ${err.message}")
                    }
                }
            }

            // 2. Flush queued offline exam target mutations.
            var examMutationsFlushed = 0
            var droppedInvalidMutations = 0
            val rejectedMutationMessages = mutableListOf<String>()
            val pendingExams = syncDao.getPendingExamMutations()
            for (mutation in pendingExams) {
                when (val pushRes = pushExamMutation(client, baseUrl, mutation)) {
                    is ExamMutationPushResult.Success -> {
                        syncDao.deleteExamMutation(mutation.workspaceId)
                        examMutationsFlushed++
                    }
                    is ExamMutationPushResult.Unauthorized401 -> {
                        return@withContext markRevokedOutcome(
                            telemetryUploaded = telemetryUploaded,
                            examMutationsFlushed = examMutationsFlushed,
                            droppedInvalidMutations = droppedInvalidMutations
                        )
                    }
                    is ExamMutationPushResult.RejectedClientError -> {
                        syncDao.deleteExamMutation(mutation.workspaceId)
                        droppedInvalidMutations++
                        rejectedMutationMessages.add(pushRes.message)
                    }
                    is ExamMutationPushResult.TransientFailure -> {
                        // Keep queued for next sync retry.
                    }
                }
            }

            // 3. Refresh cached analytics dashboard.
            var dashboardError: String? = null
            val dashRes = runCatching {
                val dashReq = Request.Builder().url("$baseUrl/api/lan/review/dashboard").get().build()
                client.newCall(dashReq).execute().use { resp ->
                    if (resp.code == 401) throw LanUnauthorizedException(DEVICE_REVOKED_MESSAGE)
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val detail = extractServerErrorMessage(raw)
                        error(if (detail.isNotBlank()) "Dashboard HTTP ${resp.code}: $detail" else "Dashboard HTTP ${resp.code}")
                    }
                    if (raw.isNotBlank()) {
                        syncDao.upsertCachedDashboard(
                            CachedDashboardEntity(id = 1, jsonPayload = raw, syncedAtUtc = System.currentTimeMillis())
                        )
                    }
                }
            }
            dashRes.onFailure { err ->
                if (err is LanUnauthorizedException) {
                    return@withContext markRevokedOutcome(
                        telemetryUploaded = telemetryUploaded,
                        examMutationsFlushed = examMutationsFlushed,
                        droppedInvalidMutations = droppedInvalidMutations
                    )
                }
                dashboardError = err.message ?: "Analytics dashboard sync failed."
            }

            // 4. Refresh catalog & auto-update changed pinned sessions (preserving StudyProgressEntity).
            var sessionsRefreshed = 0
            val catRes = runCatching {
                val catReq = Request.Builder().url("$baseUrl/api/lan/catalog").get().build()
                client.newCall(catReq).execute().use { resp ->
                    if (resp.code == 401) throw LanUnauthorizedException(DEVICE_REVOKED_MESSAGE)
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val detail = extractServerErrorMessage(raw)
                        error(if (detail.isNotBlank()) "Catalog HTTP ${resp.code}: $detail" else "Catalog HTTP ${resp.code}")
                    }
                    val catalog = LanSyncJson.decodeCatalog(raw)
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
            }
            catRes.onFailure { err ->
                if (err is LanUnauthorizedException) {
                    return@withContext markRevokedOutcome(
                        telemetryUploaded = telemetryUploaded,
                        sessionsRefreshed = sessionsRefreshed,
                        examMutationsFlushed = examMutationsFlushed,
                        droppedInvalidMutations = droppedInvalidMutations
                    )
                }
                return@withContext SyncOutcome(
                    ok = false,
                    message = "Sync partial failure: ${err.message}",
                    telemetryUploaded = telemetryUploaded,
                    sessionsRefreshed = sessionsRefreshed,
                    examMutationsFlushed = examMutationsFlushed,
                    droppedInvalidMutations = droppedInvalidMutations
                )
            }

            _isDeviceRevoked.value = false
            syncDao.upsertPairedDesktop(paired.copy(lastSyncedAtUtc = System.currentTimeMillis()))

            if (dashboardError != null) {
                return@withContext SyncOutcome(
                    ok = false,
                    message = "Partial sync · Analytics refresh failed ($dashboardError).",
                    telemetryUploaded = telemetryUploaded,
                    sessionsRefreshed = sessionsRefreshed,
                    examMutationsFlushed = examMutationsFlushed,
                    droppedInvalidMutations = droppedInvalidMutations
                )
            }

            if (droppedInvalidMutations > 0) {
                return@withContext SyncOutcome(
                    ok = false,
                    message = "Synced, but $droppedInvalidMutations exam target change(s) were rejected: ${rejectedMutationMessages.first()}",
                    telemetryUploaded = telemetryUploaded,
                    sessionsRefreshed = sessionsRefreshed,
                    examMutationsFlushed = examMutationsFlushed,
                    droppedInvalidMutations = droppedInvalidMutations
                )
            }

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
        }.onFailure { err ->
            if (err is LanUnauthorizedException) {
                _isDeviceRevoked.value = true
            }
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
                    if (resp.code == 401) {
                        _isDeviceRevoked.value = true
                        throw LanUnauthorizedException(DEVICE_REVOKED_MESSAGE)
                    }
                    if (!resp.isSuccessful) {
                        val detail = extractServerErrorMessage(resp.body?.string().orEmpty())
                        error("Deck request failed (HTTP ${resp.code}): $detail")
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
    ): Result<ExamMutationOutcome> = withContext(Dispatchers.IO) {
        val mutation = PendingExamMutationEntity(
            workspaceId = workspaceId.trim(),
            action = ExamMutationAction.UPSERT,
            examName = examName.trim(),
            targetDateUtc = targetDateUtc.trim(),
            dailyCap = dailyCap.coerceIn(1, 500),
            queuedAtUtc = System.currentTimeMillis()
        )
        syncDao.upsertExamMutation(mutation)

        val paired = syncDao.getPairedDesktop() ?: return@withContext Result.success(ExamMutationOutcome(pushed = false))
        val pushRes = runCatching {
            val token = tokenCipher.decrypt(paired.bearerTokenCiphertext)
            val client = PinnedTlsOkHttpFactory.createPinnedClient(paired.certFingerprintSha256, token)
            pushExamMutation(client, "https://${paired.host}:${paired.port}", mutation)
        }.getOrElse { err ->
            ExamMutationPushResult.TransientFailure(err.message ?: "Network error")
        }

        when (pushRes) {
            is ExamMutationPushResult.Success -> {
                syncDao.deleteExamMutation(mutation.workspaceId)
                syncNow()
                Result.success(ExamMutationOutcome(pushed = true))
            }
            is ExamMutationPushResult.Unauthorized401 -> {
                _isDeviceRevoked.value = true
                Result.success(ExamMutationOutcome(pushed = false, rejectedMessage = DEVICE_REVOKED_MESSAGE, isUnauthorized = true))
            }
            is ExamMutationPushResult.RejectedClientError -> {
                syncDao.deleteExamMutation(mutation.workspaceId)
                Result.success(ExamMutationOutcome(pushed = false, rejectedMessage = pushRes.message))
            }
            is ExamMutationPushResult.TransientFailure -> {
                Result.success(ExamMutationOutcome(pushed = false))
            }
        }
    }

    suspend fun deleteExamTarget(workspaceId: String): Result<ExamMutationOutcome> = withContext(Dispatchers.IO) {
        val mutation = PendingExamMutationEntity(
            workspaceId = workspaceId.trim(),
            action = ExamMutationAction.DELETE,
            queuedAtUtc = System.currentTimeMillis()
        )
        syncDao.upsertExamMutation(mutation)

        val paired = syncDao.getPairedDesktop() ?: return@withContext Result.success(ExamMutationOutcome(pushed = false))
        val pushRes = runCatching {
            val token = tokenCipher.decrypt(paired.bearerTokenCiphertext)
            val client = PinnedTlsOkHttpFactory.createPinnedClient(paired.certFingerprintSha256, token)
            pushExamMutation(client, "https://${paired.host}:${paired.port}", mutation)
        }.getOrElse { err ->
            ExamMutationPushResult.TransientFailure(err.message ?: "Network error")
        }

        when (pushRes) {
            is ExamMutationPushResult.Success -> {
                syncDao.deleteExamMutation(mutation.workspaceId)
                syncNow()
                Result.success(ExamMutationOutcome(pushed = true))
            }
            is ExamMutationPushResult.Unauthorized401 -> {
                _isDeviceRevoked.value = true
                Result.success(ExamMutationOutcome(pushed = false, rejectedMessage = DEVICE_REVOKED_MESSAGE, isUnauthorized = true))
            }
            is ExamMutationPushResult.RejectedClientError -> {
                syncDao.deleteExamMutation(mutation.workspaceId)
                Result.success(ExamMutationOutcome(pushed = false, rejectedMessage = pushRes.message))
            }
            is ExamMutationPushResult.TransientFailure -> {
                Result.success(ExamMutationOutcome(pushed = false))
            }
        }
    }

    private fun markRevokedOutcome(
        telemetryUploaded: Int = 0,
        sessionsRefreshed: Int = 0,
        examMutationsFlushed: Int = 0,
        droppedInvalidMutations: Int = 0
    ): SyncOutcome {
        _isDeviceRevoked.value = true
        return SyncOutcome(
            ok = false,
            message = DEVICE_REVOKED_MESSAGE,
            telemetryUploaded = telemetryUploaded,
            sessionsRefreshed = sessionsRefreshed,
            examMutationsFlushed = examMutationsFlushed,
            isUnauthorized = true,
            droppedInvalidMutations = droppedInvalidMutations
        )
    }

    private fun pushExamMutation(
        client: okhttp3.OkHttpClient,
        baseUrl: String,
        mutation: PendingExamMutationEntity
    ): ExamMutationPushResult {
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
            else -> return ExamMutationPushResult.RejectedClientError(400, "Unsupported exam target mutation '${mutation.action}'.")
        }
        return runCatching {
            client.newCall(req).execute().use { resp ->
                classifyExamMutationHttpResponse(resp.code, resp.body?.string().orEmpty())
            }
        }.getOrElse { err ->
            ExamMutationPushResult.TransientFailure(err.message ?: "Network error")
        }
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
                if (resp.code == 401) throw LanUnauthorizedException(DEVICE_REVOKED_MESSAGE)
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
