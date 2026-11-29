package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProjectEntity::class,
        QuranCacheEntity::class,
        LibraryItemEntity::class,
        SurahEntity::class,
        SurahVerseEntity::class,
        QuranTimingMappingEntity::class,
        QuranWordTimingEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun quranCacheDao(): QuranCacheDao
    abstract fun surahDao(): SurahDao
    abstract fun quranTimingDao(): QuranTimingDao
    abstract fun libraryDao(): LibraryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `surahs` (
                        `surahNumber` INTEGER NOT NULL,
                        `arabicName` TEXT NOT NULL,
                        `englishName` TEXT NOT NULL,
                        `ayahCount` INTEGER NOT NULL,
                        `isFullSurahCached` INTEGER NOT NULL,
                        `cachedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`surahNumber`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `surah_verses` (
                        `id` TEXT NOT NULL,
                        `surahNumber` INTEGER NOT NULL,
                        `ayahNumber` INTEGER NOT NULL,
                        `uthmaniText` TEXT NOT NULL,
                        `frenchTranslation` TEXT NOT NULL,
                        `cachedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`surahNumber`) REFERENCES `surahs`(`surahNumber`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_surah_verses_surah_ayah` ON `surah_verses` (`surahNumber`, `ayahNumber`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quran_timing_mappings` (
                        `id` TEXT NOT NULL,
                        `projectId` TEXT NOT NULL,
                        `surahNumber` INTEGER NOT NULL,
                        `ayahNumber` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `translation` TEXT NOT NULL,
                        `startSec` REAL NOT NULL,
                        `endSec` REAL NOT NULL,
                        `isComplete` INTEGER NOT NULL,
                        `confidence` REAL NOT NULL,
                        `isValidated` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_quran_timing_mappings_project_id` ON `quran_timing_mappings` (`projectId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_quran_timing_mappings_project_window` ON `quran_timing_mappings` (`projectId`, `startSec`, `endSec`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_quran_timing_mappings_ref` ON `quran_timing_mappings` (`surahNumber`, `ayahNumber`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quran_word_timings` (
                        `id` TEXT NOT NULL,
                        `mappingId` TEXT NOT NULL,
                        `wordIndex` INTEGER NOT NULL,
                        `rawWord` TEXT NOT NULL,
                        `startSec` REAL NOT NULL,
                        `endSec` REAL NOT NULL,
                        `confidence` REAL NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`mappingId`) REFERENCES `quran_timing_mappings`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_quran_word_timings_mapping_word` ON `quran_word_timings` (`mappingId`, `wordIndex`)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "qurancut_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
