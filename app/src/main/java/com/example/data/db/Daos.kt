package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMillis DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}

@Dao
interface QuranCacheDao {
    @Query("SELECT * FROM quran_cache WHERE key = :key LIMIT 1")
    suspend fun getVerse(key: String): QuranCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVerse(entity: QuranCacheEntity)
}

@Dao
interface SurahDao {
    @Query("SELECT * FROM surahs ORDER BY surahNumber ASC")
    fun observeCachedSurahs(): Flow<List<SurahEntity>>

    @Query("SELECT * FROM surahs WHERE surahNumber = :surahNumber LIMIT 1")
    suspend fun getSurah(surahNumber: Int): SurahEntity?

    @Transaction
    @Query("SELECT * FROM surahs WHERE surahNumber = :surahNumber LIMIT 1")
    fun observeSurahWithVerses(surahNumber: Int): Flow<SurahWithVerses?>

    @Transaction
    @Query("SELECT * FROM surahs WHERE surahNumber = :surahNumber LIMIT 1")
    suspend fun getSurahWithVersesOnce(surahNumber: Int): SurahWithVerses?

    @Query("SELECT * FROM surah_verses WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getVerse(surahNumber: Int, ayahNumber: Int): SurahVerseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSurah(surah: SurahEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVerses(verses: List<SurahVerseEntity>)

    @Transaction
    suspend fun saveSurahAndVerses(surah: SurahEntity, verses: List<SurahVerseEntity>) {
        upsertSurah(surah)
        if (verses.isNotEmpty()) {
            upsertVerses(verses)
        }
    }

    @Query("DELETE FROM surahs WHERE surahNumber = :surahNumber")
    suspend fun deleteSurah(surahNumber: Int)
}

@Dao
interface QuranTimingDao {
    @Transaction
    @Query("SELECT * FROM quran_timing_mappings WHERE projectId = :projectId ORDER BY startSec ASC")
    fun observeProjectMappings(projectId: String): Flow<List<QuranTimingMappingWithWords>>

    @Transaction
    @Query(
        "SELECT * FROM quran_timing_mappings " +
            "WHERE projectId = :projectId AND startSec <= :timeSec AND endSec >= :timeSec " +
            "ORDER BY startSec ASC"
    )
    fun observeActiveMappingsAt(projectId: String, timeSec: Double): Flow<List<QuranTimingMappingWithWords>>

    @Transaction
    @Query("SELECT * FROM quran_timing_mappings WHERE projectId = :projectId ORDER BY startSec ASC")
    suspend fun getProjectMappingsOnce(projectId: String): List<QuranTimingMappingWithWords>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMappings(mappings: List<QuranTimingMappingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWordTimings(words: List<QuranWordTimingEntity>)

    @Query("DELETE FROM quran_timing_mappings WHERE projectId = :projectId")
    suspend fun deleteMappingsForProject(projectId: String)

    @Query("DELETE FROM quran_timing_mappings WHERE id = :mappingId")
    suspend fun deleteMappingById(mappingId: String)

    @Transaction
    suspend fun replaceProjectMappings(
        projectId: String,
        mappings: List<QuranTimingMappingEntity>,
        words: List<QuranWordTimingEntity>
    ) {
        deleteMappingsForProject(projectId)
        if (mappings.isNotEmpty()) {
            upsertMappings(mappings)
        }
        if (words.isNotEmpty()) {
            upsertWordTimings(words)
        }
    }
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_items ORDER BY isFavorite DESC, addedAtMillis DESC")
    fun observeLibrary(): Flow<List<LibraryItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: LibraryItemEntity)

    @Query("UPDATE library_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM library_items WHERE id = :id")
    suspend fun deleteItem(id: String)
}
