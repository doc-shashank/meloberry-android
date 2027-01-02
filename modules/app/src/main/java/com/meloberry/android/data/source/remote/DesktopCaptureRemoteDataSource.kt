package com.meloberry.android.data.source.remote

import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.model.CaptureQrData
import com.meloberry.android.domain.model.DesktopCaptureOutcome
import com.meloberry.android.domain.model.DesktopCapturePhoto
import com.meloberry.android.domain.model.DesktopCaptureSnapshot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class CapturePhotoWireDto(
    val attachmentId: String = "",
    val mimeType: String = "image/jpeg",
    val sha256: String = "",
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val dataUri: String = "",
    val sizeBytes: Int = 0
)

@Serializable
private data class CaptureSnapshotWireDto(
    val ticketId: String = "",
    val maxPhotos: Int = 4,
    val totalSizeBytes: Long = 0,
    val maxTotalSizeBytes: Long = 30L * 1024L * 1024L,
    val isExpired: Boolean = false,
    val isDone: Boolean = false,
    val photos: List<CapturePhotoWireDto> = emptyList()
)

interface DesktopCaptureRemoteDataSource {
    suspend fun fetchState(qr: CaptureQrData): DesktopCaptureOutcome<DesktopCaptureSnapshot>
    suspend fun uploadPhoto(qr: CaptureQrData, jpegBytes: ByteArray): DesktopCaptureOutcome<DesktopCaptureSnapshot>
    suspend fun deletePhoto(qr: CaptureQrData, attachmentId: String): DesktopCaptureOutcome<DesktopCaptureSnapshot>
    suspend fun finishSession(qr: CaptureQrData): DesktopCaptureOutcome<Unit>
}

@Singleton
class OkHttpDesktopCaptureRemoteDataSource @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : DesktopCaptureRemoteDataSource {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun baseUrl(qr: CaptureQrData): String =
        "https://${qr.host}:${qr.tlsPort}/capture/${qr.ticketId}"

    override suspend fun fetchState(qr: CaptureQrData): DesktopCaptureOutcome<DesktopCaptureSnapshot> =
        executeSnapshotRequest(qr) {
            Request.Builder()
                .url("${baseUrl(qr)}/state")
                .get()
                .build()
        }

    override suspend fun uploadPhoto(
        qr: CaptureQrData,
        jpegBytes: ByteArray
    ): DesktopCaptureOutcome<DesktopCaptureSnapshot> =
        executeSnapshotRequest(qr) {
            Request.Builder()
                .url("${baseUrl(qr)}/photos")
                .post(jpegBytes.toRequestBody("image/jpeg".toMediaType()))
                .build()
        }

    override suspend fun deletePhoto(
        qr: CaptureQrData,
        attachmentId: String
    ): DesktopCaptureOutcome<DesktopCaptureSnapshot> =
        executeSnapshotRequest(qr) {
            Request.Builder()
                .url("${baseUrl(qr)}/photos/$attachmentId")
                .delete()
                .build()
        }

    override suspend fun finishSession(qr: CaptureQrData): DesktopCaptureOutcome<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val client = PinnedTlsOkHttpFactory.createPinnedClient(qr.certFingerprintSha256)
                val req = Request.Builder()
                    .url("${baseUrl(qr)}/done")
                    .post(ByteArray(0).toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    when (resp.code) {
                        in 200..299 -> DesktopCaptureOutcome.Success(Unit)
                        404, 410 -> DesktopCaptureOutcome.Expired
                        else -> DesktopCaptureOutcome.Failure("Desktop returned HTTP ${resp.code}.")
                    }
                }
            }.getOrElse { err ->
                DesktopCaptureOutcome.Failure(err.message ?: "Could not reach Desktop.")
            }
        }

    private suspend fun executeSnapshotRequest(
        qr: CaptureQrData,
        buildRequest: () -> Request
    ): DesktopCaptureOutcome<DesktopCaptureSnapshot> = withContext(ioDispatcher) {
        runCatching {
            val client = PinnedTlsOkHttpFactory.createPinnedClient(qr.certFingerprintSha256)
            client.newCall(buildRequest()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> {
                        val dto = json.decodeFromString(CaptureSnapshotWireDto.serializer(), body)
                        DesktopCaptureOutcome.Success(dto.toDomain())
                    }
                    404, 410 -> DesktopCaptureOutcome.Expired
                    413 -> DesktopCaptureOutcome.TooLarge("Total photo size exceeds 30 MB limit.")
                    else -> DesktopCaptureOutcome.Failure("Desktop returned HTTP ${resp.code}.")
                }
            }
        }.getOrElse { err ->
            DesktopCaptureOutcome.Failure(err.message ?: "Could not reach Desktop over LAN.")
        }
    }

    private fun CaptureSnapshotWireDto.toDomain(): DesktopCaptureSnapshot = DesktopCaptureSnapshot(
        ticketId = ticketId,
        maxPhotos = maxPhotos,
        totalSizeBytes = totalSizeBytes,
        maxTotalSizeBytes = maxTotalSizeBytes,
        isExpired = isExpired,
        isDone = isDone,
        photos = photos.map { p ->
            DesktopCapturePhoto(
                attachmentId = p.attachmentId,
                mimeType = p.mimeType,
                sha256 = p.sha256,
                widthPx = p.widthPx,
                heightPx = p.heightPx,
                dataUri = p.dataUri,
                sizeBytes = p.sizeBytes
            )
        }
    )
}
