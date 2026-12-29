package com.meloberry.android.data.pkg

import android.content.Context
import android.net.Uri
import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageEntity
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.db.StudyProgressDao
import com.meloberry.android.data.db.StudyProgressEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PackageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryDao: LibraryDao,
    private val progressDao: StudyProgressDao,
    private val importer: MbypkgImporter
) {
    val packagesRootDir: File
        get() = File(context.filesDir, "packages")

    fun observePackages(): Flow<List<PackageEntity>> = libraryDao.observePackages()

    fun observeSessions(): Flow<List<SessionEntity>> = libraryDao.observeAllSessions()

    fun observeProgress(): Flow<List<StudyProgressEntity>> = progressDao.observeAllProgress()

    suspend fun importFromUri(
        uri: Uri,
        source: String = PackageSource.LOCAL_IMPORT,
        desktopContentHash: String? = null
    ): MbypkgImportResult = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: return@withContext MbypkgImportResult.Failure(
                MbypkgImportError.IoFailure("Could not open selected .mbypkg file.")
            )
        val result = stream.use { raw ->
            importer.importPackage(BufferedInputStream(raw), packagesRootDir)
        }
        if (result is MbypkgImportResult.Success) {
            persistImportedPackage(result.data, source, desktopContentHash)
        }
        result
    }

    suspend fun importFromFile(
        file: File,
        source: String,
        desktopContentHash: String? = null
    ): MbypkgImportResult = withContext(Dispatchers.IO) {
        val result = importer.importPackage(file, packagesRootDir)
        if (result is MbypkgImportResult.Success) {
            persistImportedPackage(result.data, source, desktopContentHash)
        }
        result
    }

    suspend fun deletePackage(packageId: String) = withContext(Dispatchers.IO) {
        val existing = libraryDao.getPackageById(packageId)
        val sessions = libraryDao.getSessionsForPackage(packageId)
        sessions.forEach { progressDao.deleteProgress(it.sessionKey) }
        libraryDao.deletePackageById(packageId)
        if (existing != null) {
            val dir = File(existing.extractedDirPath)
            val rootCanonical = packagesRootDir.canonicalPath + File.separator
            if (dir.exists() && dir.canonicalPath.startsWith(rootCanonical)) {
                dir.deleteRecursively()
            }
        }
    }

    suspend fun persistImportedPackage(
        imported: ImportedPackage,
        source: String,
        desktopContentHash: String?
    ) {
        val m = imported.manifest
        val coverRel = m.preview?.coverImagePath?.trim()?.replace('\\', '/')?.trimStart('/')
        val resolvedCover = coverRel?.let { rel ->
            val candidate = File(imported.extractedDir, rel)
            if (candidate.exists()) candidate.absolutePath else null
        }

        val totalArticles = imported.sessions.sumOf { s ->
            if (s.entry.articleCount > 0) s.entry.articleCount
            else s.session.components.sumOf { it.articleBlocks.size }
        }
        val totalQuestions = imported.sessions.sumOf { s ->
            if (s.entry.questionCount > 0) s.entry.questionCount
            else s.session.components.sumOf { it.quiz?.questions?.size ?: 0 }
        }

        val pkgEntity = PackageEntity(
            packageId = m.id,
            kind = m.kind.lowercase(),
            title = m.preview?.title?.ifBlank { m.id } ?: m.id,
            description = m.preview?.description.orEmpty(),
            source = source,
            desktopContentHash = desktopContentHash,
            extractedDirPath = imported.extractedDir.absolutePath,
            coverImagePath = resolvedCover,
            sessionCount = imported.sessions.size,
            articleCount = totalArticles,
            questionCount = totalQuestions,
            isCompletedPendingSync = false,
            importedAtUtc = System.currentTimeMillis()
        )

        val sessionEntities = imported.sessions.map { s ->
            val articleCount = if (s.entry.articleCount > 0) s.entry.articleCount
            else s.session.components.sumOf { it.articleBlocks.size }
            val questionCount = if (s.entry.questionCount > 0) s.entry.questionCount
            else s.session.components.sumOf { it.quiz?.questions?.size ?: 0 }
            SessionEntity(
                sessionKey = "${m.id}::${s.entry.id}",
                packageId = m.id,
                sessionId = s.entry.id,
                title = s.session.name?.ifBlank { s.entry.title } ?: s.entry.title.ifBlank { s.entry.id },
                description = s.session.description ?: s.entry.description,
                subject = s.session.subject.orEmpty(),
                topic = s.session.topic.orEmpty(),
                articleCount = articleCount,
                questionCount = questionCount,
                workspaceJsonPath = s.workspaceJsonPath,
                assetsRootPath = s.assetsRootPath,
                coverImagePath = resolvedCover
            )
        }

        libraryDao.replacePackageWithSessions(pkgEntity, sessionEntities)
    }
}
