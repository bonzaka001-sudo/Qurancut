package com.example.data.model

import com.squareup.moshi.JsonClass
import java.util.UUID

/**
 * Formats d'image supportés pour le projet vidéo.
 */
enum class AspectRatioPreset(
    val label: String,
    val width: Int,
    val height: Int
) {
    RATIO_9_16("9:16 (Vertical)", 720, 1280),
    RATIO_16_9("16:9 (Paysage)", 1280, 720),
    RATIO_1_1("1:1 (Carré)", 1080, 1080)
}

/**
 * Filtres visuels prédéfinis appliqués via ColorMatrix / Canvas.
 */
enum class FilterPreset(val label: String) {
    AUCUN("Aucun"),
    NOIR_ET_BLANC("Noir & Blanc"),
    SEPIA("Sépia"),
    FROID("Froid"),
    CHAUD("Chaud"),
    CONTRASTE("Contraste"),
    VIGNETTE("Vignette"),
    CINEMA("Cinéma"),
    RETRO("Rétro"),
    LUMINEUX("Lumineux")
}

/**
 * Effets visuels dynamiques appliqués dans le moteur de rendu.
 */
enum class EffectPreset(val label: String) {
    AUCUN("Aucun"),
    FLOU("Flou doux"),
    LUEUR("Lueur dorée"),
    GRAIN_FILM("Grain de film"),
    FONDU_NOIR("Fondu au noir"),
    KEN_BURNS("Zoom lent (Ken Burns)")
}

/**
 * Animations d'entrée et de sortie pour les textes libres et sous-titres.
 */
enum class TextAnimationType(val label: String) {
    AUCUNE("Aucune"),
    FONDU("Fondu"),
    GLISSEMENT("Glissement"),
    ZOOM("Zoom"),
    MACHINE_A_ECRIRE("Machine à écrire")
}

/**
 * Rôle d'une piste audio dans le mixage.
 */
enum class AudioTrackRole(val label: String) {
    RECITATION("Récitation"),
    MUSIQUE("Musique"),
    EFFETS("Effets sonores"),
    VOIX("Voix")
}

/**
 * Catégories de la bibliothèque personnelle (Partie 10).
 */
enum class LibraryCategory(val label: String) {
    MUSIQUE("Musiques"),
    EFFETS_SONORES("Effets sonores"),
    VIDEOS_AMBIANCE("Vidéos d'ambiance"),
    POLICES("Polices")
}

/**
 * Mot individuel d'un événement coranique issu de analyse.json.
 * RÈGLE ABSOLUE : ne jamais modifier le champ [raw].
 */
@JsonClass(generateAdapter = true)
data class QuranWord(
    val raw: String,
    val debut: Double,
    val fin: Double,
    val sure: Double = 1.0
)

/**
 * Événement coranique (un verset ou une partie de verset) issu de analyse.json.
 */
@JsonClass(generateAdapter = true)
data class QuranEvent(
    val id: String = UUID.randomUUID().toString(),
    val sourate: Int,
    val verset: Int,
    val titre: String,
    val traduction: String = "",
    val debut: Double,
    val fin: Double,
    val complet: Boolean = true,
    val fiabilite: Double = 1.0,
    val mots: List<QuranWord> = emptyList(),
    val isValidated: Boolean = false
) {
    val requiresVerification: Boolean
        get() = !isValidated && (fiabilite < 0.80 || !complet)
}

/**
 * Format exact du fichier analyse.json produit par le script Python Colab.
 */
@JsonClass(generateAdapter = true)
data class AnalyseJsonDocument(
    val largeur: Int = 720,
    val hauteur: Int = 1280,
    val duree: Double = 0.0,
    val audio_seul: Boolean = false,
    val evenements: List<QuranEvent> = emptyList()
)

/**
 * Clip vidéo ou image sur la piste visuelle principale.
 */
@JsonClass(generateAdapter = true)
data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val isImage: Boolean,
    val startTimeSec: Double = 0.0,
    val durationSec: Double = 5.0,
    val trimStartSec: Double = 0.0,
    val sourceDurationSec: Double = 5.0,
    val speed: Float = 1.0f,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val rotationDeg: Int = 0,
    val mirrorH: Boolean = false,
    val zoom: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val transitionFadeSec: Float = 0.4f,
    val filterPreset: FilterPreset = FilterPreset.AUCUN,
    val filterIntensity: Float = 0.7f,
    val effectPreset: EffectPreset = EffectPreset.AUCUN,
    val effectIntensity: Float = 0.5f
)

/**
 * Clip audio sur les pistes Récitation, Musique, Effets sonores ou Voix.
 */
@JsonClass(generateAdapter = true)
data class AudioClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val role: AudioTrackRole = AudioTrackRole.RECITATION,
    val startTimeSec: Double = 0.0,
    val durationSec: Double = 10.0,
    val trimStartSec: Double = 0.0,
    val sourceDurationSec: Double = 10.0,
    val speed: Float = 1.0f,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val fadeInSec: Float = 0.0f,
    val fadeOutSec: Float = 0.0f,
    val eqBassDb: Float = 0f,
    val eqTrebleDb: Float = 0f
)

/**
 * Paramètres de traitement audio globaux (Partie 8).
 */
@JsonClass(generateAdapter = true)
data class AudioProcessingSettings(
    val noiseReductionEnabled: Boolean = false,
    val highPassHz: Float = 80f,
    val lowPassHz: Float = 12000f,
    val noiseGateThresholdDb: Float = -45f,
    val compareBypass: Boolean = false,
    val duckingEnabled: Boolean = true,
    val duckingAmount: Float = 0.65f
)

/**
 * Réglages d'affichage des légendes coraniques (Partie 4).
 * Valeurs par défaut : style coranique minimal (titre, traduction et surbrillance désactivés).
 */
@JsonClass(generateAdapter = true)
data class LegendStyleSettings(
    val fontSizePercent: Float = 0.06f,
    val verticalPositionPercent: Float = 0.39f,
    val textColorHex: Long = 0xFFFFFFFF,
    val highlightColorHex: Long = 0xFFD4AF37,
    val shadowEnabled: Boolean = true,
    val fadeDurationMs: Int = 300,
    val showTitle: Boolean = false,
    val showTranslation: Boolean = false,
    val highlightWordByWord: Boolean = false
)

/**
 * Texte libre superposé (français ou autre langue — JAMAIS pour du texte coranique).
 */
@JsonClass(generateAdapter = true)
data class TextOverlayClip(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val fontName: String = "PlusJakarta",
    val fontSizePercent: Float = 0.048f,
    val colorHex: Long = 0xFFFFFFFF,
    val strokeColorHex: Long = 0xFF000000,
    val strokeWidthPx: Float = 3f,
    val shadowEnabled: Boolean = true,
    val xPercent: Float = 0.5f,
    val yPercent: Float = 0.72f,
    val startTimeSec: Double = 0.0,
    val durationSec: Double = 4.0,
    val animation: TextAnimationType = TextAnimationType.FONDU
)

/**
 * Sticker image importé par l'utilisateur.
 */
@JsonClass(generateAdapter = true)
data class StickerOverlayClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val xPercent: Float = 0.5f,
    val yPercent: Float = 0.22f,
    val scale: Float = 0.25f,
    val rotationDeg: Float = 0f,
    val startTimeSec: Double = 0.0,
    val durationSec: Double = 4.0
)

/**
 * Phrase de sous-titre automatique générée par Gemini (hors texte coranique).
 */
@JsonClass(generateAdapter = true)
data class AutoSubtitleClip(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val translatedText: String = "",
    val startTimeSec: Double,
    val endTimeSec: Double,
    val language: String = "fr"
)

/**
 * Style des sous-titres automatiques (Partie 9).
 */
@JsonClass(generateAdapter = true)
data class AutoSubtitleStyle(
    val fontName: String = "Inter",
    val fontSizePercent: Float = 0.042f,
    val textColorHex: Long = 0xFFFFFFFF,
    val backgroundColorHex: Long = 0x99000000,
    val yPercent: Float = 0.80f,
    val animation: TextAnimationType = TextAnimationType.FONDU,
    val showTranslation: Boolean = false
)

/**
 * Document complet d'un projet de montage QuranCut.
 */
@JsonClass(generateAdapter = true)
data class ProjectDocument(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Nouveau montage",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val thumbnailUri: String? = null,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16,
    val videoClips: List<VideoClip> = emptyList(),
    val audioClips: List<AudioClip> = emptyList(),
    val quranEvents: List<QuranEvent> = emptyList(),
    val legendStyle: LegendStyleSettings = LegendStyleSettings(),
    val textOverlays: List<TextOverlayClip> = emptyList(),
    val stickerOverlays: List<StickerOverlayClip> = emptyList(),
    val autoSubtitles: List<AutoSubtitleClip> = emptyList(),
    val autoSubtitleStyle: AutoSubtitleStyle = AutoSubtitleStyle(),
    val globalFilter: FilterPreset = FilterPreset.AUCUN,
    val globalFilterIntensity: Float = 0.7f,
    val globalEffect: EffectPreset = EffectPreset.AUCUN,
    val globalEffectIntensity: Float = 0.5f,
    val audioProcessing: AudioProcessingSettings = AudioProcessingSettings()
) {
    val totalDurationSec: Double
        get() {
            val vMax = videoClips.maxOfOrNull { it.startTimeSec + it.durationSec } ?: 0.0
            val aMax = audioClips.maxOfOrNull { it.startTimeSec + it.durationSec } ?: 0.0
            val qMax = quranEvents.maxOfOrNull { it.fin } ?: 0.0
            val tMax = textOverlays.maxOfOrNull { it.startTimeSec + it.durationSec } ?: 0.0
            val sMax = stickerOverlays.maxOfOrNull { it.startTimeSec + it.durationSec } ?: 0.0
            val subMax = autoSubtitles.maxOfOrNull { it.endTimeSec } ?: 0.0
            return maxOf(vMax, aMax, qMax, tMax, sMax, subMax, 1.0)
        }

    val hasPendingVerification: Boolean
        get() = quranEvents.any { it.requiresVerification }
}
