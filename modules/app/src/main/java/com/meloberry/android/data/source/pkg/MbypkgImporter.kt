package com.meloberry.android.data.source.pkg

import com.meloberry.android.data.model.PackageManifest
import com.meloberry.android.data.model.PackageSessionEntryDto
import com.meloberry.android.data.model.SessionPackageDto
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

sealed class MbypkgImportError(val message: String) {
    data class UnsafePath(val entryName: String) : MbypkgImportError("Unsafe archive entry path: '$entryName'")
    data class UnsupportedVersion(val version: String) : MbypkgImportError("Unsupported package version '$version'. Expected '0.0'.")
    data class LimitExceeded(val reason: String) : MbypkgImportError(reason)
    data class IntegrityMismatch(val reason: String) : MbypkgImportError(reason)
    data class InvalidManifest(val reason: String) : MbypkgImportError(reason)
    data class InvalidArchive(val reason: String) : MbypkgImportError(reason)
    data class IoFailure(val reason: String) : MbypkgImportError(reason)
}

data class ImportedSession(
    val entry: PackageSessionEntryDto,
    val session: SessionPackageDto,
    val workspaceJsonPath: String,
    val assetsRootPath: String
)

data class ImportedPackage(
    val manifest: PackageManifest,
    val sessions: List<ImportedSession>,
    val extractedDir: File
)

sealed class MbypkgImportResult {
    data class Success(val data: ImportedPackage) : MbypkgImportResult()
    data class Failure(val error: MbypkgImportError) : MbypkgImportResult()
}

@OptIn(ExperimentalSerializationApi::class)
class MbypkgImporter {

    companion object {
        const val SUPPORTED_PACKAGE_VERSION = "0.0"
        const val MAX_ARCHIVE_ENTRIES = 1000
        const val MAX_ENTRY_BYTES = 50L * 1024L * 1024L
        const val MAX_TOTAL_BYTES = 250L * 1024L * 1024L

        val CanonicalJson: Json = Json {
            encodeDefaults = true
            explicitNulls = false
            ignoreUnknownKeys = true
        }

        val ReadJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

        fun stripUtf8Bom(bytes: ByteArray): ByteArray =
            if (bytes.size >= 3 && bytes[0] == UTF8_BOM[0] && bytes[1] == UTF8_BOM[1] && bytes[2] == UTF8_BOM[2]) {
                bytes.copyOfRange(3, bytes.size)
            } else {
                bytes
            }

        fun stripUtf8Bom(text: String): String =
            if (text.startsWith('\uFEFF')) text.substring(1) else text

        fun sha256HexLower(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    fun importPackage(packageFile: File, storageRoot: File): MbypkgImportResult {
        if (!packageFile.exists() || !packageFile.isFile) {
            return MbypkgImportResult.Failure(MbypkgImportError.InvalidArchive("Package file not found: '${packageFile.path}'."))
        }
        return try {
            FileInputStream(packageFile).use { fis ->
                importPackage(BufferedInputStream(fis), storageRoot)
            }
        } catch (ex: IOException) {
            MbypkgImportResult.Failure(MbypkgImportError.IoFailure(ex.message ?: "Failed reading package file."))
        }
    }

    fun importPackage(inputStream: InputStream, storageRoot: File): MbypkgImportResult {
        if (!storageRoot.exists() && !storageRoot.mkdirs()) {
            return MbypkgImportResult.Failure(MbypkgImportError.IoFailure("Failed to create package storage root '${storageRoot.path}'."))
        }

        val stageDir = File(storageRoot, ".staging_${UUID.randomUUID().toString().replace("-", "")}")
        if (!stageDir.mkdirs()) {
            return MbypkgImportResult.Failure(MbypkgImportError.IoFailure("Failed to create staging directory."))
        }

        var moveSucceeded = false
        return try {
            val stageCanonical = stageDir.canonicalPath + File.separator
            val entryHashes = linkedMapOf<String, String>()
            var entryCount = 0
            var totalBytes = 0L
            val buffer = ByteArray(16 * 1024)

            ZipInputStream(inputStream).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ARCHIVE_ENTRIES) {
                        return MbypkgImportResult.Failure(
                            MbypkgImportError.LimitExceeded("Archive exceeds maximum entry count ($MAX_ARCHIVE_ENTRIES).")
                        )
                    }

                    val normalized = normalizeAndValidateEntryPath(entry.name)
                        ?: return MbypkgImportResult.Failure(MbypkgImportError.UnsafePath(entry.name))

                    val targetFile = File(stageDir, normalized).canonicalFile
                    if (!targetFile.path.startsWith(stageCanonical)) {
                        return MbypkgImportResult.Failure(MbypkgImportError.UnsafePath(entry.name))
                    }

                    if (entry.isDirectory) {
                        targetFile.mkdirs()
                        zis.closeEntry()
                        continue
                    }

                    val parent = targetFile.parentFile
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        return MbypkgImportResult.Failure(MbypkgImportError.IoFailure("Failed to create directory '${parent.name}'."))
                    }

                    val digest = MessageDigest.getInstance("SHA-256")
                    var entryBytes = 0L
                    FileOutputStream(targetFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytes += read
                            if (entryBytes > MAX_ENTRY_BYTES) {
                                return MbypkgImportResult.Failure(
                                    MbypkgImportError.LimitExceeded("Entry '$normalized' exceeds maximum size (${MAX_ENTRY_BYTES / (1024 * 1024)} MB).")
                                )
                            }
                            if (totalBytes > MAX_TOTAL_BYTES) {
                                return MbypkgImportResult.Failure(
                                    MbypkgImportError.LimitExceeded("Archive exceeds maximum uncompressed size (${MAX_TOTAL_BYTES / (1024 * 1024)} MB).")
                                )
                            }
                            digest.update(buffer, 0, read)
                            fos.write(buffer, 0, read)
                        }
                    }

                    entryHashes[normalized] = digest.digest().joinToString("") { "%02x".format(it) }
                    zis.closeEntry()
                }
            }

            val manifestFile = File(stageDir, "manifest.json")
            if (!manifestFile.exists()) {
                return MbypkgImportResult.Failure(MbypkgImportError.InvalidManifest("Archive is missing manifest.json."))
            }

            val manifestRaw = stripUtf8Bom(manifestFile.readBytes()).toString(Charsets.UTF_8)
            val manifest = try {
                ReadJson.decodeFromString<PackageManifest>(manifestRaw)
            } catch (ex: SerializationException) {
                return MbypkgImportResult.Failure(MbypkgImportError.InvalidManifest("Malformed manifest.json: ${ex.message}"))
            }

            if (manifest.packageVersion != SUPPORTED_PACKAGE_VERSION) {
                return MbypkgImportResult.Failure(MbypkgImportError.UnsupportedVersion(manifest.packageVersion))
            }

            val integrity = manifest.integrity
                ?: return MbypkgImportResult.Failure(MbypkgImportError.IntegrityMismatch("manifest.json is missing required integrity map."))

            // Verify canonical manifest metadata hash (integrity = null, compact camelCase omitting nulls).
            val expectedManifestHash = integrity["manifest.json"]?.lowercase()
                ?: return MbypkgImportResult.Failure(MbypkgImportError.IntegrityMismatch("Integrity map is missing manifest.json digest."))
            val canonicalManifestBytes = CanonicalJson.encodeToString(manifest.copy(integrity = null)).toByteArray(Charsets.UTF_8)
            val actualManifestHash = sha256HexLower(canonicalManifestBytes)
            if (!constantTimeHexEquals(expectedManifestHash, actualManifestHash)) {
                return MbypkgImportResult.Failure(
                    MbypkgImportError.IntegrityMismatch("Manifest metadata SHA-256 mismatch (package may have been tampered with).")
                )
            }

            // Verify every file entry hash matches manifest.integrity.
            for ((path, expectedRaw) in integrity) {
                if (path == "manifest.json") continue
                val normKey = normalizeAndValidateEntryPath(path)
                    ?: return MbypkgImportResult.Failure(MbypkgImportError.UnsafePath(path))
                val actualHash = entryHashes[normKey]
                    ?: return MbypkgImportResult.Failure(MbypkgImportError.IntegrityMismatch("Missing archive entry '$normKey' listed in integrity map."))
                if (!constantTimeHexEquals(expectedRaw.lowercase(), actualHash)) {
                    return MbypkgImportResult.Failure(MbypkgImportError.IntegrityMismatch("SHA-256 mismatch for '$normKey'."))
                }
            }

            // Ensure no unsigned stray files were injected alongside signed entries.
            for (actualPath in entryHashes.keys) {
                if (actualPath == "manifest.json") continue
                if (!integrity.containsKey(actualPath)) {
                    return MbypkgImportResult.Failure(MbypkgImportError.IntegrityMismatch("Unsigned unexpected entry '$actualPath' in archive."))
                }
            }

            val sessionEntries = if (!manifest.sessions.isNullOrEmpty()) {
                manifest.sessions
            } else if (manifest.kind.equals("session", ignoreCase = true)) {
                listOf(
                    PackageSessionEntryDto(
                        id = manifest.id,
                        title = manifest.preview?.title ?: manifest.id,
                        description = manifest.preview?.description ?: "",
                        entryPath = "workspace.json",
                        assetPrefix = "assets/"
                    )
                )
            } else {
                emptyList()
            }

            val safePackageId = sanitizeDirSegment(manifest.id)
            val targetDir = File(storageRoot, safePackageId)

            val parsedSessions = mutableListOf<ImportedSession>()
            for (entry in sessionEntries) {
                val safeEntryPath = normalizeAndValidateEntryPath(entry.entryPath)
                    ?: return MbypkgImportResult.Failure(MbypkgImportError.UnsafePath(entry.entryPath))
                val wsStageFile = File(stageDir, safeEntryPath)
                if (!wsStageFile.exists()) {
                    return MbypkgImportResult.Failure(MbypkgImportError.InvalidManifest("Session entry file '$safeEntryPath' not found."))
                }
                val wsText = stripUtf8Bom(wsStageFile.readBytes()).toString(Charsets.UTF_8)
                val sessionDto = try {
                    ReadJson.decodeFromString<SessionPackageDto>(wsText)
                } catch (ex: SerializationException) {
                    return MbypkgImportResult.Failure(MbypkgImportError.InvalidManifest("Malformed session JSON '$safeEntryPath': ${ex.message}"))
                }

                val assetPrefixNorm = entry.assetPrefix.trim().replace('\\', '/').trim('/')
                parsedSessions.add(
                    ImportedSession(
                        entry = entry,
                        session = sessionDto,
                        workspaceJsonPath = File(targetDir, safeEntryPath).absolutePath,
                        assetsRootPath = if (assetPrefixNorm.isEmpty()) targetDir.absolutePath else File(targetDir, assetPrefixNorm).absolutePath
                    )
                )
            }

            // Atomically replace targetDir only after every verification succeeds.
            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            if (!stageDir.renameTo(targetDir)) {
                stageDir.copyRecursively(targetDir, overwrite = true)
                stageDir.deleteRecursively()
            }
            moveSucceeded = true

            MbypkgImportResult.Success(
                ImportedPackage(
                    manifest = manifest,
                    sessions = parsedSessions,
                    extractedDir = targetDir
                )
            )
        } catch (ex: ZipException) {
            MbypkgImportResult.Failure(MbypkgImportError.InvalidArchive("Corrupt ZIP archive: ${ex.message}"))
        } catch (ex: IOException) {
            MbypkgImportResult.Failure(MbypkgImportError.IoFailure(ex.message ?: "I/O error while importing package."))
        } finally {
            if (!moveSucceeded && stageDir.exists()) {
                stageDir.deleteRecursively()
            }
        }
    }

    private fun normalizeAndValidateEntryPath(rawPath: String): String? {
        if (rawPath.isBlank() || rawPath.contains('\u0000')) return null
        if (rawPath.contains('\\')) return null
        if (rawPath.startsWith("/")) return null
        if (rawPath.length >= 2 && rawPath[1] == ':') return null

        val trimmed = rawPath.trimEnd('/')
        if (trimmed.isEmpty()) return null
        val segments = trimmed.split('/')
        for (seg in segments) {
            if (seg.isEmpty() || seg == "." || seg == "..") return null
        }
        return trimmed
    }

    private fun sanitizeDirSegment(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            if (ch.isLetterOrDigit() || ch == '-' || ch == '_') sb.append(ch) else sb.append('_')
        }
        val clean = sb.toString()
        return if (clean.isBlank()) "pkg_${UUID.randomUUID().toString().take(8)}" else clean
    }

    private fun constantTimeHexEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}
