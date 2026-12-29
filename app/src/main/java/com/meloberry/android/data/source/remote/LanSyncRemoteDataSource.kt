package com.meloberry.android.data.source.remote

import android.content.Context
import com.meloberry.android.data.mapper.toDomain
import com.meloberry.android.data.source.local.PairedDesktopCredentials
import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.model.ExamMutationKind
import com.meloberry.android.domain.model.ExamMutationPushResult
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.RemoteCatalogSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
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

const val DEVICE_REVOKED_MESSAGE =
    "This device was revoked in Meloberry Studio. Tap Re-pair to reconnect."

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
    code in 200..299 -> ExamMutationPushResult.Accepted
    code == 401 -> ExamMutationPushResult.Revoked(DEVICE_REVOKED_MESSAGE)
    code == 429 || code >= 500 -> {
        val detail = extractServerErrorMessage(body)
        ExamMutationPushResult.TransientFailure(if (detail.isNotBlank()) "HTTP $code: $detail" else "HTTP $code")
    }
    code in 400..499 -> {
        val detail = extractServerErrorMessage(body)
        ExamMutationPushResult.Rejected(
            statusCode = code,
            message = detail.ifBlank { "Exam target rejected by Desktop (HTTP $code)." }
        )
    }
    else -> ExamMutationPushResult.TransientFailure("HTTP $code")
}

sealed class RemoteCallResult<out T> {
    data class Success<T>(val value: T) : RemoteCallResult<T>()
    data class Unauthorized(val message: String = DEVICE_REVOKED_MESSAGE) : RemoteCallResult<Nothing>()
    data class Failure(val message: String) : RemoteCallResult<Nothing>()
}

interface LanSyncRemoteDataSource {
    suspend fun pair(qrData: PairingQrData, deviceName: String): Result<LanPairResponseDto>

    suspend fun uploadTelemetryBatch(
        creds: PairedDesktopCredentials,
        reportElements: List<JsonElement>
    ): RemoteCallResult<LanTelemetryBatchResponseDto>

    suspend fun pushExamMutation(
        creds: PairedDesktopCredentials,
        mutation: PendingExamMutation
    ): ExamMutationPushResult

    suspend fun fetchDashboardRawJson(creds: PairedDesktopCredentials): RemoteCallResult<String>

    suspend fun fetchCatalog(creds: PairedDesktopCredentials): RemoteCallResult<List<RemoteCatalogSession>>

    suspend fun downloadSessionPackage(
        creds: PairedDesktopCredentials,
        sessionId: String
    ): RemoteCallResult<String>

    suspend fun downloadReviewDeckPackage(
        creds: PairedDesktopCredentials,
        mode: String,
        limit: Int,
        workspaceId: String?,
        leechesOnly: Boolean
    ): RemoteCallResult<String>

    suspend fun deleteTempFile(filePath: String)
}

@Singleton
class OkHttpLanSyncRemoteDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : LanSyncRemoteDataSource {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(creds: PairedDesktopCredentials): String =
        "https://${creds.desktop.host}:${creds.desktop.port}"

    private fun pinnedClient(creds: PairedDesktopCredentials) =
        PinnedTlsOkHttpFactory.createPinnedClient(
            expectedFingerprintSha256 = creds.desktop.certFingerprintSha256,
            bearerToken = creds.bearerToken
        )

    override suspend fun pair(qrData: PairingQrData, deviceName: String): Result<LanPairResponseDto> =
        withContext(ioDispatcher) {
            runCatching {
                val client = PinnedTlsOkHttpFactory.createPinnedClient(qrData.certFingerprintSha256)
                val body = LanSyncJson.encodePairRequest(
                    LanPairRequestDto(
                        pin = qrData.pin,
                        deviceName = deviceName,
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
                    LanSyncJson.decodePairResponse(respBody)
                }
            }
        }

    override suspend fun uploadTelemetryBatch(
        creds: PairedDesktopCredentials,
        reportElements: List<JsonElement>
    ): RemoteCallResult<LanTelemetryBatchResponseDto> = withContext(ioDispatcher) {
        val batchPayload = JsonObject(mapOf("reports" to JsonArray(reportElements))).toString()
        val batchBody = batchPayload.toRequestBody(jsonMediaType)
        val req = Request.Builder()
            .url("${baseUrl(creds)}/api/lan/telemetry")
            .post(batchBody)
            .build()

        runCatching {
            pinnedClient(creds).newCall(req).execute().use { resp ->
                if (resp.code == 401) return@withContext RemoteCallResult.Unauthorized()
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = extractServerErrorMessage(rawBody)
                    val msg = if (detail.isNotBlank()) "HTTP ${resp.code}: $detail" else "HTTP ${resp.code}"
                    return@withContext RemoteCallResult.Failure(msg)
                }
                RemoteCallResult.Success(LanSyncJson.decodeTelemetryBatch(rawBody))
            }
        }.getOrElse { err ->
            RemoteCallResult.Failure(err.message ?: "Network error")
        }
    }

    override suspend fun pushExamMutation(
        creds: PairedDesktopCredentials,
        mutation: PendingExamMutation
    ): ExamMutationPushResult = withContext(ioDispatcher) {
        val encodedWs = URLEncoder.encode(mutation.workspaceId, Charsets.UTF_8.name()).replace("+", "%20")
        val url = "${baseUrl(creds)}/api/lan/review/exams/$encodedWs"
        val req = when (mutation.kind) {
            ExamMutationKind.DELETE -> Request.Builder().url(url).delete().build()
            ExamMutationKind.UPSERT -> {
                val payload = LanSyncJson.encodeExamTargetRequest(
                    ExamTargetRequestDto(
                        examName = mutation.examName.orEmpty(),
                        targetDateUtc = mutation.targetDateUtc.orEmpty(),
                        dailyCap = (mutation.dailyCap ?: 40).coerceIn(1, 500)
                    )
                ).toRequestBody(jsonMediaType)
                Request.Builder().url(url).put(payload).build()
            }
        }
        runCatching {
            pinnedClient(creds).newCall(req).execute().use { resp ->
                classifyExamMutationHttpResponse(resp.code, resp.body?.string().orEmpty())
            }
        }.getOrElse { err ->
            ExamMutationPushResult.TransientFailure(err.message ?: "Network error")
        }
    }

    override suspend fun fetchDashboardRawJson(
        creds: PairedDesktopCredentials
    ): RemoteCallResult<String> = withContext(ioDispatcher) {
        val req = Request.Builder()
            .url("${baseUrl(creds)}/api/lan/review/dashboard")
            .get()
            .build()
        runCatching {
            pinnedClient(creds).newCall(req).execute().use { resp ->
                if (resp.code == 401) return@withContext RemoteCallResult.Unauthorized()
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = extractServerErrorMessage(raw)
                    val msg = if (detail.isNotBlank()) "Dashboard HTTP ${resp.code}: $detail" else "Dashboard HTTP ${resp.code}"
                    return@withContext RemoteCallResult.Failure(msg)
                }
                RemoteCallResult.Success(raw)
            }
        }.getOrElse { err ->
            RemoteCallResult.Failure(err.message ?: "Analytics dashboard sync failed.")
        }
    }

    override suspend fun fetchCatalog(
        creds: PairedDesktopCredentials
    ): RemoteCallResult<List<RemoteCatalogSession>> = withContext(ioDispatcher) {
        val req = Request.Builder()
            .url("${baseUrl(creds)}/api/lan/catalog")
            .get()
            .build()
        runCatching {
            pinnedClient(creds).newCall(req).execute().use { resp ->
                if (resp.code == 401) return@withContext RemoteCallResult.Unauthorized()
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = extractServerErrorMessage(raw)
                    val msg = if (detail.isNotBlank()) "Catalog HTTP ${resp.code}: $detail" else "Catalog HTTP ${resp.code}"
                    return@withContext RemoteCallResult.Failure(msg)
                }
                val catalog = LanSyncJson.decodeCatalog(raw)
                RemoteCallResult.Success(catalog.sessions.map { it.toDomain() })
            }
        }.getOrElse { err ->
            RemoteCallResult.Failure(err.message ?: "Catalog sync failed.")
        }
    }

    override suspend fun downloadSessionPackage(
        creds: PairedDesktopCredentials,
        sessionId: String
    ): RemoteCallResult<String> = withContext(ioDispatcher) {
        val encodedId = URLEncoder.encode(sessionId, Charsets.UTF_8.name()).replace("+", "%20")
        val req = Request.Builder()
            .url("${baseUrl(creds)}/api/lan/sessions/$encodedId/package")
            .get()
            .build()
        val tempFile = File(context.cacheDir, "pin_${UUID.randomUUID()}.mbypkg")
        runCatching {
            pinnedClient(creds).newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    if (tempFile.exists()) tempFile.delete()
                    return@withContext RemoteCallResult.Unauthorized()
                }
                if (!resp.isSuccessful) {
                    val detail = extractServerErrorMessage(resp.body?.string().orEmpty())
                    if (tempFile.exists()) tempFile.delete()
                    return@withContext RemoteCallResult.Failure(
                        if (detail.isNotBlank()) "HTTP ${resp.code}: $detail" else "HTTP ${resp.code}"
                    )
                }
                val bodyStream = resp.body?.byteStream()
                    ?: return@withContext RemoteCallResult.Failure("Empty package stream.")
                tempFile.outputStream().use { out -> bodyStream.copyTo(out) }
                RemoteCallResult.Success(tempFile.absolutePath)
            }
        }.getOrElse { err ->
            if (tempFile.exists()) tempFile.delete()
            RemoteCallResult.Failure(err.message ?: "Failed to download session package.")
        }
    }

    override suspend fun downloadReviewDeckPackage(
        creds: PairedDesktopCredentials,
        mode: String,
        limit: Int,
        workspaceId: String?,
        leechesOnly: Boolean
    ): RemoteCallResult<String> = withContext(ioDispatcher) {
        val body = LanSyncJson.encodeDeckRequest(
            LanDeckRequestDto(
                mode = mode,
                limit = limit,
                workspaceId = workspaceId,
                leechesOnly = leechesOnly
            )
        ).toRequestBody(jsonMediaType)

        val req = Request.Builder()
            .url("${baseUrl(creds)}/api/lan/review/deck")
            .post(body)
            .build()

        val tempFile = File(context.cacheDir, "deck_${UUID.randomUUID()}.mbypkg")
        runCatching {
            pinnedClient(creds).newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    if (tempFile.exists()) tempFile.delete()
                    return@withContext RemoteCallResult.Unauthorized()
                }
                if (!resp.isSuccessful) {
                    val detail = extractServerErrorMessage(resp.body?.string().orEmpty())
                    if (tempFile.exists()) tempFile.delete()
                    return@withContext RemoteCallResult.Failure("Deck request failed (HTTP ${resp.code}): $detail")
                }
                val stream = resp.body?.byteStream()
                    ?: return@withContext RemoteCallResult.Failure("Empty deck stream.")
                tempFile.outputStream().use { out -> stream.copyTo(out) }
                RemoteCallResult.Success(tempFile.absolutePath)
            }
        }.getOrElse { err ->
            if (tempFile.exists()) tempFile.delete()
            RemoteCallResult.Failure(err.message ?: "Failed to download review deck.")
        }
    }

    override suspend fun deleteTempFile(filePath: String) {
        withContext(ioDispatcher) {
            val f = File(filePath)
            if (f.exists()) f.delete()
        }
    }
}
