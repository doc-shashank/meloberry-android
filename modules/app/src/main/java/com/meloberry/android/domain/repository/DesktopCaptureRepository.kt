package com.meloberry.android.domain.repository

import com.meloberry.android.domain.model.CameraCaptureTarget
import com.meloberry.android.domain.model.CaptureQrData
import com.meloberry.android.domain.model.DesktopCaptureOutcome
import com.meloberry.android.domain.model.DesktopCaptureSnapshot

interface DesktopCaptureRepository {
    suspend fun createTempCameraTarget(ticketId: String): Result<CameraCaptureTarget>
    suspend fun compressPhotoUri(sourceUriString: String): Result<ByteArray>
    suspend fun fetchState(qr: CaptureQrData): DesktopCaptureOutcome<DesktopCaptureSnapshot>
    suspend fun uploadPhoto(qr: CaptureQrData, jpegBytes: ByteArray): DesktopCaptureOutcome<DesktopCaptureSnapshot>
    suspend fun deletePhoto(qr: CaptureQrData, attachmentId: String): DesktopCaptureOutcome<DesktopCaptureSnapshot>
    suspend fun finishSession(qr: CaptureQrData): DesktopCaptureOutcome<Unit>
}
