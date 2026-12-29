package com.meloberry.android.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        PackageEntity::class,
        SessionEntity::class,
        StudyProgressEntity::class,
        PendingTelemetryEntity::class,
        PairedDesktopEntity::class,
        CachedDashboardEntity::class,
        PendingExamMutationEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class MeloberryDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun studyProgressDao(): StudyProgressDao
    abstract fun telemetryDao(): TelemetryDao
    abstract fun syncDao(): SyncDao
}
