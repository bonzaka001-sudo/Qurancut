package com.example.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.model.AutoSubtitleClip
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "GeminiSubtitleService"

/**
 * Service de génération de sous-titres automatiques (Partie 9) pour les langues parlées
 * HORS texte coranique, propulsé par Firebase AI Logic (gemini-3.8-flash).
 */
class GeminiSubtitleService {

    private val subtitleSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(description = "Code langue détecté (ex: fr, en, ar)"),
            "containsQuranRecitation" to Schema.boolean(
                description = "True si l'audio semble contenir une récitation coranique"
            ),
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string(description = "Phrase transcrite"),
                        "startSec" to Schema.double(description = "Début en secondes"),
                        "endSec" to Schema.double(description = "Fin en secondes")
                    )
                ),
                description = "Liste chronologique des phrases transcrites"
            )
        )
    )

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "translations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Identifiant du segment"),
                        "translatedText" to Schema.string(description = "Traduction fidèle")
                    )
                )
            )
        )
    )

    private val transcriptionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = subtitleSchema
            }
        )
    }

    private val translationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationSchema
            }
        )
    }

    data class TranscriptionOutcome(
        val detectedLanguage: String,
        val containsQuranWarning: Boolean,
        val segments: List<AutoSubtitleClip>
    )

    suspend fun transcribeAudio(
        context: Context,
        audioUri: Uri,
        spokenLanguage: String
    ): Result<TranscriptionOutcome> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(audioUri)?.use { input ->
                input.readBytes()
            } ?: return@withContext Result.failure(
                IllegalStateException("Impossible de lire le fichier audio sélectionné.")
            )

            // Limite Firebase AI Logic : garder les médias inline sous 20 Mo
            if (bytes.size > 18 * 1024 * 1024) {
                return@withContext Result.failure(
                    IllegalArgumentException("Le fichier audio dépasse 18 Mo. Utilisez un extrait plus court ou compressé.")
                )
            }

            val mimeType = context.contentResolver.getType(audioUri) ?: "audio/mp4"
            val langInstruction = if (spokenLanguage == "auto") {
                "Détecte automatiquement la langue parlée."
            } else {
                "La langue parlée est : $spokenLanguage."
            }

            val promptText = """
                Transcris l'audio ci-joint en phrases naturelles avec horodatage exact en secondes (startSec, endSec).
                $langInstruction
                Indique containsQuranRecitation = true si tu détectes une récitation du Coran.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                transcriptionModel.generateContent(
                    content {
                        inlineData(bytes, mimeType)
                        text(promptText)
                    }
                )
            }

            val rawJson = response.text
                ?: return@withContext Result.failure(IllegalStateException("Réponse vide de Gemini."))

            val json = JSONObject(rawJson)
            val detectedLang = json.optString("detectedLanguage", spokenLanguage)
            val containsQuran = json.optBoolean("containsQuranRecitation", false)
            val segmentsArr = json.getJSONArray("segments")

            val clips = mutableListOf<AutoSubtitleClip>()
            for (i in 0 until segmentsArr.length()) {
                val seg = segmentsArr.getJSONObject(i)
                val text = seg.optString("text", "").trim()
                val start = seg.optDouble("startSec", 0.0).coerceAtLeast(0.0)
                val end = seg.optDouble("endSec", start + 2.0).coerceAtLeast(start + 0.2)
                if (text.isNotEmpty()) {
                    clips.add(
                        AutoSubtitleClip(
                            id = UUID.randomUUID().toString(),
                            text = text,
                            startTimeSec = start,
                            endTimeSec = end,
                            language = detectedLang
                        )
                    )
                }
            }

            Result.success(
                TranscriptionOutcome(
                    detectedLanguage = detectedLang,
                    containsQuranWarning = containsQuran,
                    segments = clips
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout Gemini transcription", e)
            Result.failure(IllegalStateException("La transcription a expiré après 60 secondes. Réessayez avec un extrait plus court."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Erreur Gemini transcription", e)
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Échec de la transcription automatique.")
            )
        }
    }

    suspend fun translateSubtitles(
        subtitles: List<AutoSubtitleClip>,
        targetLanguageLabel: String
    ): Result<List<AutoSubtitleClip>> = withContext(Dispatchers.IO) {
        if (subtitles.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val itemsPayload = subtitles.joinToString("\n") { "${it.id} | ${it.text}" }
            val prompt = """
                Traduis chaque ligne ci-dessous vers : $targetLanguageLabel.
                Conserve exactement l'identifiant (id) pour chaque segment.
                Segments :
                $itemsPayload
            """.trimIndent()

            val response = withTimeout(60_000L) {
                translationModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: return@withContext Result.failure(IllegalStateException("Réponse vide lors de la traduction."))

            val json = JSONObject(rawJson)
            val arr = json.getJSONArray("translations")
            val map = mutableMapOf<String, String>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                map[item.getString("id")] = item.getString("translatedText")
            }

            val updated = subtitles.map { clip ->
                clip.copy(translatedText = map[clip.id] ?: clip.translatedText)
            }
            Result.success(updated)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout Gemini translation", e)
            Result.failure(IllegalStateException("La traduction a expiré après 60 secondes."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Erreur Gemini translation", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Échec de la traduction."))
        }
    }
}
