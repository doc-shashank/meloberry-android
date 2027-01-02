package com.meloberry.android.domain.model

data class CaptureQrData(
    val host: String,
    val tlsPort: Int,
    val ticketId: String,
    val certFingerprintSha256: String
)

data class DesktopCapturePhoto(
    val attachmentId: String,
    val mimeType: String,
    val sha256: String,
    val widthPx: Int,
    val heightPx: Int,
    val dataUri: String,
    val sizeBytes: Int
)

data class DesktopCaptureSnapshot(
    val ticketId: String,
    val maxPhotos: Int,
    val totalSizeBytes: Long,
    val maxTotalSizeBytes: Long,
    val isExpired: Boolean,
    val isDone: Boolean,
    val photos: List<DesktopCapturePhoto>
)

sealed interface DesktopCaptureOutcome<out T> {
    data class Success<T>(val data: T) : DesktopCaptureOutcome<T>
    data object Expired : DesktopCaptureOutcome<Nothing>
    data class TooLarge(val message: String) : DesktopCaptureOutcome<Nothing>
    data class Failure(val message: String) : DesktopCaptureOutcome<Nothing>
}
