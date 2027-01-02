package com.meloberry.android.data.repository

import com.meloberry.android.data.source.local.AnswerMediaDataSource
import com.meloberry.android.data.source.remote.DesktopCaptureRemoteDataSource
import com.meloberry.android.domain.model.CameraCaptureTarget
import com.meloberry.android.domain.model.CaptureQrData
import com.meloberry.android.domain.model.DesktopCaptureOutcome
import com.meloberry.android.domain.model.DesktopCaptureSnapshot
import com.meloberry.android.domain.repository.DesktopCaptureRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultDesktopCaptureRepository @Inject constructor(
    private val mediaDataSource: AnswerMediaDataSource,
    private val remoteDataSource: DesktopCaptureRemoteDataSource
) : DesktopCaptureRepository {

    override suspend fun createTempCameraTarget(ticketId: String): Result<CameraCaptureTarget> =
        mediaDataSource.createTempCameraCaptureTarget("desktop_capture_$ticketId")

    override suspend fun compressPhotoUri(sourceUriString: String): Result<ByteArray> =
        mediaDataSource.compressPhotoToJpegBytes(sourceUriString)

    override suspend fun fetchState(qr: CaptureQrData): DesktopCaptureOutcome<DesktopCaptureSnapshot> =
        remoteDataSource.fetchState(qr)

    override suspend fun uploadPhoto(
        qr: CaptureQrData,
        jpegBytes: ByteArray
    ): DesktopCaptureOutcome<DesktopCaptureSnapshot> =
        remoteDataSource.uploadPhoto(qr, jpegBytes)

    override suspend fun deletePhoto(
        qr: CaptureQrData,
        attachmentId: String
    ): DesktopCaptureOutcome<DesktopCaptureSnapshot> =
        remoteDataSource.deletePhoto(qr, attachmentId)

    override suspend fun finishSession(qr: CaptureQrData): DesktopCaptureOutcome<Unit> =
        remoteDataSource.finishSession(qr)
}
