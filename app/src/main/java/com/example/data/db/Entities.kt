package com.example.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Projet stocké localement dans la base Room (remplace IndexedDB sur Android).
 */
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val thumbnailUri: String?,
    val documentJson: String
)

/**
 * Cache local des versets téléchargés depuis https://api.alquran.cloud
 * (téléchargé une seule fois puis mis en cache local).
 */
@Entity(tableName = "quran_cache")
data class QuranCacheEntity(
    @PrimaryKey val key: String, // format "surah:ayah"
    val surah: Int,
    val ayah: Int,
    val uthmaniText: String,
    val frenchTranslation: String,
    val surahArabicName: String,
    val surahEnglishName: String,
    val cachedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Métadonnées d'une sourate stockée localement dans Room.
 */
@Entity(tableName = "surahs")
data class SurahEntity(
    @PrimaryKey val surahNumber: Int,
    val arabicName: String,
    val englishName: String,
    val ayahCount: Int,
    val isFullSurahCached: Boolean = false,
    val cachedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Verset coranique stocké localement en script Uthmani strict (jamais modifié ni normalisé).
 */
@Entity(
    tableName = "surah_verses",
    foreignKeys = [
        ForeignKey(
            entity = SurahEntity::class,
            parentColumns = ["surahNumber"],
            childColumns = ["surahNumber"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(
            value = ["surahNumber", "ayahNumber"],
            unique = true,
            name = "index_surah_verses_surah_ayah"
        )
    ]
)
data class SurahVerseEntity(
    @PrimaryKey val id: String, // format "surah:ayah"
    val surahNumber: Int,
    val ayahNumber: Int,
    val uthmaniText: String,
    val frenchTranslation: String,
    val cachedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Relation Room regroupant une sourate et l'ensemble de ses versets Uthmani locaux.
 */
data class SurahWithVerses(
    @Embedded val surah: SurahEntity,
    @Relation(
        parentColumn = "surahNumber",
        entityColumn = "surahNumber"
    )
    val verses: List<SurahVerseEntity>
)

/**
 * Mapping temporel d'un verset (sous-titre coranique) lié à un projet pour la synchronisation.
 */
@Entity(
    tableName = "quran_timing_mappings",
    indices = [
        Index(value = ["projectId"], name = "index_quran_timing_mappings_project_id"),
        Index(
            value = ["projectId", "startSec", "endSec"],
            name = "index_quran_timing_mappings_project_window"
        ),
        Index(value = ["surahNumber", "ayahNumber"], name = "index_quran_timing_mappings_ref")
    ]
)
data class QuranTimingMappingEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val surahNumber: Int,
    val ayahNumber: Int,
    val title: String,
    val translation: String,
    val startSec: Double,
    val endSec: Double,
    val isComplete: Boolean,
    val confidence: Double,
    val isValidated: Boolean,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Mapping temporel mot-à-mot d'un sous-titre coranique en script Uthmani brut ([rawWord]).
 */
@Entity(
    tableName = "quran_word_timings",
    foreignKeys = [
        ForeignKey(
            entity = QuranTimingMappingEntity::class,
            parentColumns = ["id"],
            childColumns = ["mappingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(
            value = ["mappingId", "wordIndex"],
            unique = true,
            name = "index_quran_word_timings_mapping_word"
        )
    ]
)
data class QuranWordTimingEntity(
    @PrimaryKey val id: String, // format "mappingId:wordIndex"
    val mappingId: String,
    val wordIndex: Int,
    val rawWord: String,
    val startSec: Double,
    val endSec: Double,
    val confidence: Double
)

/**
 * Relation Room regroupant un mapping de verset et ses horodatages mot-à-mot ordonnés.
 */
data class QuranTimingMappingWithWords(
    @Embedded val mapping: QuranTimingMappingEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "mappingId"
    )
    val words: List<QuranWordTimingEntity>
)

/**
 * Élément de la bibliothèque personnelle (Partie 10).
 */
@Entity(tableName = "library_items")
data class LibraryItemEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val uriString: String,
    val category: String,
    val isFavorite: Boolean = false,
    val addedAtMillis: Long = System.currentTimeMillis()
)
