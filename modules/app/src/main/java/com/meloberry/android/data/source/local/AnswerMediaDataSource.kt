package com.meloberry.android.data.source.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.model.CameraCaptureTarget
import com.meloberry.android.domain.model.ResponseAttachmentDto
import com.meloberry.android.domain.model.SavedAnswerPhoto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

interface AnswerMediaDataSource {
    suspend fun createTempCameraCaptureTarget(sessionKey: String): Result<CameraCaptureTarget>
    suspend fun importAndCompressPhoto(
        sessionKey: String,
        questionId: String,
        sourceUriString: String
    ): Result<SavedAnswerPhoto>
    suspend fun compressPhotoToJpegBytes(sourceUriString: String): Result<ByteArray>
    suspend fun deletePhoto(filePath: String)
    suspend fun encodeAttachmentsForTelemetry(filePaths: List<String>): List<ResponseAttachmentDto>
}

@Singleton
class AndroidAnswerMediaDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : AnswerMediaDataSource {

    companion object {
        private const val MAX_EDGE_PX = 1600
        private const val JPEG_QUALITY = 82
        private const val MAX_ATTACHMENTS = 4
        private const val MAX_ENCODED_BYTES = 2 * 1024 * 1024 // 2 MB safety cap per compressed photo
    }

    private val answerMediaRootDir: File
        get() = File(context.filesDir, "answer_media")

    private val cameraCaptureCacheDir: File
        get() = File(context.cacheDir, "camera_captures")

    override suspend fun createTempCameraCaptureTarget(sessionKey: String): Result<CameraCaptureTarget> =
        withContext(ioDispatcher) {
            runCatching {
                val safeSession = sanitizeSegment(sessionKey)
                val dir = File(cameraCaptureCacheDir, safeSession)
                if (!dir.exists()) dir.mkdirs()
                val tempFile = File(dir, "capture_${UUID.randomUUID().toString().take(8)}.jpg")
                val authority = "${context.packageName}.fileprovider"
                val contentUri = FileProvider.getUriForFile(context, authority, tempFile)
                CameraCaptureTarget(
                    contentUriString = contentUri.toString(),
                    tempFilePath = tempFile.absolutePath
                )
            }
        }

    override suspend fun compressPhotoToJpegBytes(sourceUriString: String): Result<ByteArray> =
        withContext(ioDispatcher) {
            runCatching {
                val uri = Uri.parse(sourceUriString)
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected photo.")
                if (rawBytes.isEmpty()) error("Selected photo is empty.")

                val rotationDegrees = readExifRotationDegrees(rawBytes)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    error("Selected file is not a valid image.")
                }

                val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    ?: error("Failed to decode image.")

                val oriented = applyOrientationAndScale(decoded, rotationDegrees, MAX_EDGE_PX)
                ByteArrayOutputStream().use { out ->
                    oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    oriented.recycle()
                    out.toByteArray()
                }
            }
        }

    override suspend fun importAndCompressPhoto(
        sessionKey: String,
        questionId: String,
        sourceUriString: String
    ): Result<SavedAnswerPhoto> = withContext(ioDispatcher) {
        runCatching {
            val uri = Uri.parse(sourceUriString)
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Could not read selected photo.")
            if (rawBytes.isEmpty()) error("Selected photo is empty.")

            // Read EXIF orientation from bytes via temp stream
            val rotationDegrees = readExifRotationDegrees(rawBytes)

            // Decode bounds first for memory-safe subsampling
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                error("Selected file is not a valid image.")
            }

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: error("Failed to decode image.")

            val oriented = try {
                applyOrientationAndScale(decoded, rotationDegrees, MAX_EDGE_PX)
            } finally {
                // Recycled inside applyOrientationAndScale if replaced
            }

            val widthPx = oriented.width
            val heightPx = oriented.height
            val jpegBytes = ByteArrayOutputStream().use { out ->
                oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                oriented.recycle()
                out.toByteArray()
            }

            val sha256 = sha256Hex(jpegBytes)
            val safeSession = sanitizeSegment(sessionKey)
            val safeQuestion = sanitizeSegment(questionId)
            val destDir = File(File(answerMediaRootDir, safeSession), safeQuestion)
            if (!destDir.exists()) destDir.mkdirs()
            val destFile = File(destDir, "${sha256.take(24)}.jpg")
            destFile.writeBytes(jpegBytes)

            // Clean up temp capture file if it came from our camera cache
            cleanupIfCameraTemp(uri)

            SavedAnswerPhoto(
                filePath = destFile.absolutePath,
                sha256 = sha256,
                widthPx = widthPx,
                heightPx = heightPx
            )
        }
    }

    override suspend fun deletePhoto(filePath: String) {
        withContext(ioDispatcher) {
            if (filePath.isBlank()) return@withContext
            val target = File(filePath)
            val rootCanonical = answerMediaRootDir.canonicalPath + File.separator
            if (target.exists() && target.isFile && target.canonicalPath.startsWith(rootCanonical)) {
                target.delete()
            }
        }
    }

    override suspend fun encodeAttachmentsForTelemetry(filePaths: List<String>): List<ResponseAttachmentDto> =
        withContext(ioDispatcher) {
            val rootCanonical = answerMediaRootDir.canonicalPath + File.separator
            filePaths
                .distinct()
                .take(MAX_ATTACHMENTS)
                .mapNotNull { path ->
                    val file = File(path)
                    if (!file.exists() || !file.isFile) return@mapNotNull null
                    if (!file.canonicalPath.startsWith(rootCanonical)) return@mapNotNull null
                    if (file.length() <= 0L || file.length() > MAX_ENCODED_BYTES) return@mapNotNull null
                    runCatching {
                        val bytes = file.readBytes()
                        val sha256 = sha256Hex(bytes)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        ResponseAttachmentDto(
                            attachmentId = "att_${sha256.take(12)}",
                            mimeType = "image/jpeg",
                            sha256 = sha256,
                            widthPx = bounds.outWidth.takeIf { it > 0 },
                            heightPx = bounds.outHeight.takeIf { it > 0 },
                            dataUri = "data:image/jpeg;base64,$b64"
                        )
                    }.getOrNull()
                }
        }

    private fun readExifRotationDegrees(bytes: ByteArray): Int = runCatching {
        bytes.inputStream().use { stream ->
            when (ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
    }.getOrDefault(0)

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        while ((longest / (inSampleSize * 2)) >= maxEdge) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyOrientationAndScale(source: Bitmap, rotationDegrees: Int, maxEdge: Int): Bitmap {
        var current = source
        if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
            if (rotated !== current) {
                current.recycle()
                current = rotated
            }
        }
        val longest = max(current.width, current.height)
        if (longest > maxEdge) {
            val scale = maxEdge.toFloat() / longest.toFloat()
            val targetW = (current.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (current.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(current, targetW, targetH, true)
            if (scaled !== current) {
                current.recycle()
                current = scaled
            }
        }
        return current
    }

    private fun cleanupIfCameraTemp(uri: Uri) {
        runCatching {
            val lastSegment = uri.lastPathSegment ?: return
            if (!lastSegment.startsWith("capture_")) return
            val cacheDir = cameraCaptureCacheDir
            if (!cacheDir.exists()) return
            cacheDir.walkTopDown()
                .filter { it.isFile && it.name == lastSegment }
                .forEach { it.delete() }
        }
    }

    private fun sanitizeSegment(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "default" }.take(64)

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }
}
