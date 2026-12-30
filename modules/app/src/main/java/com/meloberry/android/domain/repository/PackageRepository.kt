package com.meloberry.android.domain.repository

import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.StudyProgress
import com.meloberry.android.domain.model.StudySession
import kotlinx.coroutines.flow.Flow

interface PackageRepository {
    fun observePackages(): Flow<List<StudyPackage>>
    fun observeSessions(): Flow<List<StudySession>>
    fun observeProgress(): Flow<List<StudyProgress>>

    suspend fun importFromUriString(
        uriString: String,
        origin: PackageOrigin = PackageOrigin.LOCAL_IMPORT,
        desktopContentHash: String? = null
    ): Result<PackageImportResult>

    suspend fun importFromFilePath(
        filePath: String,
        origin: PackageOrigin = PackageOrigin.LOCAL_IMPORT,
        desktopContentHash: String? = null
    ): Result<PackageImportResult>

    suspend fun deletePackage(packageId: String)
}
