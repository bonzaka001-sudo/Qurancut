package com.example.data.repository

import com.example.data.db.QuranTimingDao
import com.example.data.db.QuranTimingMappingEntity
import com.example.data.db.QuranTimingMappingWithWords
import com.example.data.db.QuranWordTimingEntity
import com.example.data.model.QuranEvent
import com.example.data.model.QuranWord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Dépôt Room dédié à la synchronisation temporelle des sous-titres coraniques
 * (mappings au niveau du verset et mot-à-mot) pour chaque projet.
 */
class QuranSyncRepository(
    private val timingDao: QuranTimingDao
) {
    fun observeProjectTimings(projectId: String): Flow<List<QuranEvent>> {
        return timingDao.observeProjectMappings(projectId).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeActiveTimingsAt(projectId: String, timeSec: Double): Flow<List<QuranEvent>> {
        return timingDao.observeActiveMappingsAt(projectId, timeSec).map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getProjectTimingsOnce(projectId: String): List<QuranEvent> {
        return timingDao.getProjectMappingsOnce(projectId).map { it.toDomain() }
    }

    suspend fun syncProjectEvents(projectId: String, events: List<QuranEvent>) {
        val now = System.currentTimeMillis()
        val mappings = mutableListOf<QuranTimingMappingEntity>()
        val wordTimings = mutableListOf<QuranWordTimingEntity>()

        for (event in events) {
            mappings.add(
                QuranTimingMappingEntity(
                    id = event.id,
                    projectId = projectId,
                    surahNumber = event.sourate,
                    ayahNumber = event.verset,
                    title = event.titre,
                    translation = event.traduction,
                    startSec = event.debut,
                    endSec = event.fin,
                    isComplete = event.complet,
                    confidence = event.fiabilite,
                    isValidated = event.isValidated,
                    updatedAtMillis = now
                )
            )
            event.mots.forEachIndexed { index, word ->
                wordTimings.add(
                    QuranWordTimingEntity(
                        id = "${event.id}:$index",
                        mappingId = event.id,
                        wordIndex = index,
                        // Copie brute sans aucune altération des diacritiques arabes
                        rawWord = word.raw,
                        startSec = word.debut,
                        endSec = word.fin,
                        confidence = word.sure
                    )
                )
            }
        }

        timingDao.replaceProjectMappings(
            projectId = projectId,
            mappings = mappings,
            words = wordTimings
        )
    }

    suspend fun deleteProjectTimings(projectId: String) {
        timingDao.deleteMappingsForProject(projectId)
    }

    private fun QuranTimingMappingWithWords.toDomain(): QuranEvent {
        val sortedWords = words
            .sortedBy { it.wordIndex }
            .map { wt ->
                QuranWord(
                    raw = wt.rawWord,
                    debut = wt.startSec,
                    fin = wt.endSec,
                    sure = wt.confidence
                )
            }
        return QuranEvent(
            id = mapping.id,
            sourate = mapping.surahNumber,
            verset = mapping.ayahNumber,
            titre = mapping.title,
            traduction = mapping.translation,
            debut = mapping.startSec,
            fin = mapping.endSec,
            complet = mapping.isComplete,
            fiabilite = mapping.confidence,
            mots = sortedWords,
            isValidated = mapping.isValidated
        )
    }
}
