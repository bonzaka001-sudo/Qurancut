package com.example.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Gère l'exportation et le partage d'un projet complet en un seul fichier JSON (.qurancut).
 */
class ProjectBackupManager(private val context: Context) {

    fun createShareBackupIntent(projectName: String, jsonContent: String): Intent {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val safe = projectName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "projet" }
        val file = File(dir, "$safe.qurancut.json")
        file.writeText(jsonContent, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Sauvegarde QuranCut : $projectName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Exporter la sauvegarde du projet")
    }
}
