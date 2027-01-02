package com.meloberry.android.ui.capture

import com.meloberry.android.domain.model.DesktopCapturePhoto
import com.meloberry.android.ui.common.UserMessage

data class PendingCapturePreview(
    val jpegBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PendingCapturePreview) return false
        return jpegBytes.contentEquals(other.jpegBytes)
    }

    override fun hashCode(): Int = jpegBytes.contentHashCode()
}

data class DesktopCaptureUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val maxPhotos: Int = 4,
    val totalSizeBytes: Long = 0L,
    val maxTotalSizeBytes: Long = 30L * 1024L * 1024L,
    val photos: List<DesktopCapturePhoto> = emptyList(),
    val pendingPreview: PendingCapturePreview? = null,
    val pendingCameraUriString: String? = null,
    val showExpiredDialog: Boolean = false,
    val isCompleted: Boolean = false,
    val messages: List<UserMessage> = emptyList()
) {
    val projectedTotalBytes: Long
        get() = totalSizeBytes + (pendingPreview?.jpegBytes?.size?.toLong() ?: 0L)

    val isOverSizeLimit: Boolean
        get() = projectedTotalBytes > maxTotalSizeBytes

    val isFull: Boolean
        get() = photos.size >= maxPhotos
}
