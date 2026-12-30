package com.meloberry.android.data.source.local

import android.content.Context
import android.net.Uri
import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.data.model.SpecPayloadParser
import com.meloberry.android.data.source.pkg.ImportedPackage
import com.meloberry.android.data.source.pkg.MbypkgImportError
import com.meloberry.android.data.source.pkg.MbypkgImportResult
import com.meloberry.android.data.source.pkg.MbypkgImporter
import com.meloberry.android.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface PackageFileDataSource {
    suspend fun importFromUriString(uriString: String): MbypkgImportResult
    suspend fun importFromFilePath(filePath: String): MbypkgImportResult
    suspend fun deleteExtractedDirectory(extractedDirPath: String)
    suspend fun verifyExistingFilePath(path: String?): String?
    suspend fun resolveCoverPath(imported: ImportedPackage): String?
    suspend fun readSessionPackage(workspaceJsonPath: String): SessionPackageDto
    suspend fun resolveSessionAssetPaths(assetsRootPath: String, session: SessionPackageDto): Map<String, String>
    suspend fun writeAnalysisReportFile(workspaceId: String, jsonContent: String): String
}

@Singleton
class AndroidPackageFileDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val importer: MbypkgImporter,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : PackageFileDataSource {

    private val packagesRootDir: File
        get() = File(context.filesDir, "packages")

    override suspend fun importFromUriString(uriString: String): MbypkgImportResult =
        withContext(ioDispatcher) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
                ?: return@withContext MbypkgImportResult.Failure(
                    MbypkgImportError.IoFailure("Invalid .mbypkg URI.")
                )
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext MbypkgImportResult.Failure(
                    MbypkgImportError.IoFailure("Could not open selected .mbypkg file.")
                )
            stream.use { raw ->
                importer.importPackage(BufferedInputStream(raw), packagesRootDir)
            }
        }

    override suspend fun importFromFilePath(filePath: String): MbypkgImportResult =
        withContext(ioDispatcher) {
            importer.importPackage(File(filePath), packagesRootDir)
        }

    override suspend fun deleteExtractedDirectory(extractedDirPath: String) {
        withContext(ioDispatcher) {
            val dir = File(extractedDirPath)
            val rootCanonical = packagesRootDir.canonicalPath + File.separator
            if (dir.exists() && dir.canonicalPath.startsWith(rootCanonical)) {
                dir.deleteRecursively()
            }
        }
    }

    override suspend fun verifyExistingFilePath(path: String?): String? =
        withContext(ioDispatcher) {
            if (path.isNullOrBlank()) return@withContext null
            val f = File(path)
            if (f.exists() && f.isFile) f.absolutePath else null
        }

    override suspend fun resolveCoverPath(imported: ImportedPackage): String? =
        withContext(ioDispatcher) {
            val coverRel = imported.manifest.preview?.coverImagePath
                ?.trim()
                ?.replace('\\', '/')
                ?.trimStart('/')
                ?: return@withContext null
            val candidate = File(imported.extractedDir, coverRel)
            if (candidate.exists() && candidate.isFile) candidate.absolutePath else null
        }

    override suspend fun readSessionPackage(workspaceJsonPath: String): SessionPackageDto =
        withContext(ioDispatcher) {
            val file = File(workspaceJsonPath)
            if (!file.exists()) error("Session file missing on device.")
            val raw = MbypkgImporter.stripUtf8Bom(file.readBytes()).toString(Charsets.UTF_8)
            MbypkgImporter.ReadJson.decodeFromString<SessionPackageDto>(raw)
        }

    override suspend fun resolveSessionAssetPaths(
        assetsRootPath: String,
        session: SessionPackageDto
    ): Map<String, String> = withContext(ioDispatcher) {
        if (assetsRootPath.isBlank()) return@withContext emptyMap()
        val rawPaths = linkedSetOf<String>()
        fun addIfPresent(p: String?) {
            val trimmed = p?.trim()
            if (!trimmed.isNullOrEmpty()) {
                rawPaths.add(p)
                rawPaths.add(trimmed)
            }
        }

        for (comp in session.components) {
            comp.links?.forEach { addIfPresent(it.imagePath) }
            for (block in comp.articleBlocks) {
                addIfPresent(block.imagePath)
                if (!block.payloadJson.isNullOrBlank()) {
                    val k = block.kind.trim().lowercase()
                    if (k == "diagram-explore" || k == "diagramexplore") {
                        runCatching { SpecPayloadParser.parseDiagramExplore(block.payloadJson) }
                            .getOrNull()?.let { addIfPresent(it.imagePath) }
                    }
                }
            }
            comp.quiz?.questions?.forEach { q ->
                addIfPresent(q.promptImagePath)
                addIfPresent(q.front?.imagePath)
                addIfPresent(q.back?.imagePath)
                q.options.forEach { addIfPresent(it.imagePath) }
                if (!q.payloadJson.isNullOrBlank()) {
                    when (q.questionType.trim().lowercase()) {
                        "numeric" -> runCatching { SpecPayloadParser.parseNumeric(q.payloadJson) }
                            .getOrNull()?.let { addIfPresent(it.imagePath) }
                        "relabel" -> runCatching { SpecPayloadParser.parseRelabel(q.payloadJson) }
                            .getOrNull()?.let { addIfPresent(it.imagePath) }
                        "spot-error", "spoterror" -> runCatching { SpecPayloadParser.parseSpotError(q.payloadJson) }
                            .getOrNull()?.let { addIfPresent(it.imagePath) }
                    }
                }
            }
        }

        val resolved = linkedMapOf<String, String>()
        for (raw in rawPaths) {
            val file = resolveLocalAssetFile(assetsRootPath, raw)
            if (file != null) {
                resolved[raw] = file.absolutePath
            }
        }
        resolved
    }

    override suspend fun writeAnalysisReportFile(workspaceId: String, jsonContent: String): String =
        withContext(ioDispatcher) {
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = workspaceId.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            val file = File(dir, "${safeName}_${System.currentTimeMillis()}.analysis.json")
            file.writeText(jsonContent, Charsets.UTF_8)
            file.absolutePath
        }

    internal fun resolveLocalAssetFile(assetsRootPath: String, rawPath: String?): File? {
        if (rawPath.isNullOrBlank() || assetsRootPath.isBlank()) return null
        val normalized = rawPath.trim().replace('\\', '/').trimStart('/')
        if (normalized.contains("..") || normalized.contains('\u0000')) return null

        val root = File(assetsRootPath)
        val candidates = buildList {
            add(File(root, normalized))
            if (normalized.startsWith("assets/")) {
                val stripped = normalized.removePrefix("assets/")
                add(File(root, stripped))
                root.parentFile?.let { add(File(it, normalized)) }
            } else {
                add(File(root, "assets/$normalized"))
            }
        }

        val rootParentCanonical = root.parentFile?.canonicalPath ?: root.canonicalPath
        return candidates.firstOrNull { candidate ->
            runCatching {
                val c = candidate.canonicalFile
                c.exists() && c.isFile && c.path.startsWith(rootParentCanonical)
            }.getOrDefault(false)
        }
    }
}
