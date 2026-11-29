package com.example.data.repository

import com.example.data.db.LibraryDao
import com.example.data.db.LibraryItemEntity
import com.example.data.db.ProjectDao
import com.example.data.db.ProjectEntity
import com.example.data.model.LibraryCategory
import com.example.data.model.ProjectDocument
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Dépôt central gérant la persistance locale Room des projets et de la bibliothèque personnelle.
 */
class ProjectRepository(
    private val projectDao: ProjectDao,
    private val libraryDao: LibraryDao
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val projectAdapter = moshi.adapter(ProjectDocument::class.java)

    val allProjects: Flow<List<ProjectDocument>> = projectDao.observeAllProjects().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { projectAdapter.fromJson(entity.documentJson) }.getOrNull()
        }
    }

    val libraryItems: Flow<List<LibraryItemEntity>> = libraryDao.observeLibrary()

    suspend fun createProject(name: String): ProjectDocument {
        val doc = ProjectDocument(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Nouveau montage" }
        )
        saveProject(doc)
        return doc
    }

    suspend fun getProject(id: String): ProjectDocument? {
        val entity = projectDao.getProjectById(id) ?: return null
        return runCatching { projectAdapter.fromJson(entity.documentJson) }.getOrNull()
    }

    suspend fun saveProject(document: ProjectDocument) {
        val updated = document.copy(
            updatedAtMillis = System.currentTimeMillis(),
            thumbnailUri = document.thumbnailUri ?: document.videoClips.firstOrNull()?.uriString
        )
        val json = projectAdapter.toJson(updated)
        projectDao.upsertProject(
            ProjectEntity(
                id = updated.id,
                name = updated.name,
                createdAtMillis = updated.createdAtMillis,
                updatedAtMillis = updated.updatedAtMillis,
                thumbnailUri = updated.thumbnailUri,
                documentJson = json
            )
        )
    }

    suspend fun renameProject(id: String, newName: String) {
        val existing = getProject(id) ?: return
        saveProject(existing.copy(name = newName.trim().ifBlank { existing.name }))
    }

    suspend fun deleteProject(id: String) {
        projectDao.deleteProjectById(id)
    }

    fun exportProjectToJson(document: ProjectDocument): String {
        return projectAdapter.toJson(document)
    }

    suspend fun importProjectFromJson(json: String): Result<ProjectDocument> {
        return try {
            val parsed = projectAdapter.fromJson(json)
                ?: return Result.failure(IllegalArgumentException("Fichier de sauvegarde invalide."))
            val cloned = parsed.copy(
                id = UUID.randomUUID().toString(),
                name = "${parsed.name} (Importé)",
                updatedAtMillis = System.currentTimeMillis()
            )
            saveProject(cloned)
            Result.success(cloned)
        } catch (e: Exception) {
            Result.failure(
                IllegalArgumentException("Impossible d'importer le projet : ${e.localizedMessage ?: "format inconnu"}")
            )
        }
    }

    suspend fun addLibraryItem(
        displayName: String,
        uriString: String,
        category: LibraryCategory
    ) {
        libraryDao.insertItem(
            LibraryItemEntity(
                id = UUID.randomUUID().toString(),
                displayName = displayName,
                uriString = uriString,
                category = category.name
            )
        )
    }

    suspend fun toggleLibraryFavorite(id: String, isFavorite: Boolean) {
        libraryDao.setFavorite(id, isFavorite)
    }

    suspend fun deleteLibraryItem(id: String) {
        libraryDao.deleteItem(id)
    }
}
