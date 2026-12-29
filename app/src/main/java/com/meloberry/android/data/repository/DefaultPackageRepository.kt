package com.meloberry.android.data.repository

import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.PackageEntity
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.db.StudyProgressDao
import com.meloberry.android.data.mapper.toDomain
import com.meloberry.android.data.source.local.PackageFileDataSource
import com.meloberry.android.data.source.pkg.ImportedPackage
import com.meloberry.android.data.source.pkg.MbypkgImportResult
import com.meloberry.android.di.ApplicationScope
import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.StudyProgress
import com.meloberry.android.domain.model.StudySession
import com.meloberry.android.domain.repository.PackageRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultPackageRepository @Inject constructor(
    private val libraryDao: LibraryDao,
    private val progressDao: StudyProgressDao,
    private val fileDataSource: PackageFileDataSource,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val externalScope: CoroutineScope
) : PackageRepository {

    override fun observePackages(): Flow<List<StudyPackage>> =
        libraryDao.observePackages()
            .map { entities ->
                entities.map { entity ->
                    val verifiedCover = fileDataSource.verifyExistingFilePath(entity.coverImagePath)
                    entity.toDomain(verifiedCoverImagePath = verifiedCover)
                }
            }
            .flowOn(ioDispatcher)

    override fun observeSessions(): Flow<List<StudySession>> =
        libraryDao.observeAllSessions()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeProgress(): Flow<List<StudyProgress>> =
        progressDao.observeAllProgress()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun importFromUriString(
        uriString: String,
        origin: PackageOrigin,
        desktopContentHash: String?
    ): Result<PackageImportResult> = withContext(ioDispatcher) {
        when (val result = fileDataSource.importFromUriString(uriString)) {
            is MbypkgImportResult.Success -> {
                val persisted = persistImportedPackage(result.data, origin, desktopContentHash)
                Result.success(persisted)
            }
            is MbypkgImportResult.Failure -> Result.failure(IllegalStateException(result.error.message))
        }
    }

    override suspend fun importFromFilePath(
        filePath: String,
        origin: PackageOrigin,
        desktopContentHash: String?
    ): Result<PackageImportResult> = withContext(ioDispatcher) {
        when (val result = fileDataSource.importFromFilePath(filePath)) {
            is MbypkgImportResult.Success -> {
                val persisted = persistImportedPackage(result.data, origin, desktopContentHash)
                Result.success(persisted)
            }
            is MbypkgImportResult.Failure -> Result.failure(IllegalStateException(result.error.message))
        }
    }

    override suspend fun deletePackage(packageId: String) {
        externalScope.async(ioDispatcher) {
            val existing = libraryDao.getPackageById(packageId)
            val sessions = libraryDao.getSessionsForPackage(packageId)
            sessions.forEach { progressDao.deleteProgress(it.sessionKey) }
            libraryDao.deletePackageById(packageId)
            if (existing != null) {
                fileDataSource.deleteExtractedDirectory(existing.extractedDirPath)
            }
        }.await()
    }

    private suspend fun persistImportedPackage(
        imported: ImportedPackage,
        origin: PackageOrigin,
        desktopContentHash: String?
    ): PackageImportResult {
        val m = imported.manifest
        val resolvedCover = fileDataSource.resolveCoverPath(imported)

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
            source = origin.wireValue,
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
        return PackageImportResult(
            pkg = pkgEntity.toDomain(verifiedCoverImagePath = resolvedCover),
            sessions = sessionEntities.map { it.toDomain() }
        )
    }
}
