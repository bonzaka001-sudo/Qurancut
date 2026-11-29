package com.example.legendes

import com.example.data.db.QuranCacheDao
import com.example.data.db.QuranCacheEntity
import com.example.data.db.SurahDao
import com.example.data.db.SurahEntity
import com.example.data.db.SurahVerseEntity
import com.example.data.db.SurahWithVerses
import com.example.data.model.QuranEvent
import com.example.data.model.QuranWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Résultat d'une récupération de verset depuis le cache local ou api.alquran.cloud.
 */
data class FetchedAyah(
    val surah: Int,
    val ayah: Int,
    val uthmaniText: String,
    val frenchTranslation: String,
    val surahArabicName: String,
    val surahEnglishName: String
)

/**
 * Source de référence unique pour le rechargement des versets et le téléchargement
 * hors-ligne des sourates en script Uthmani :
 * https://api.alquran.cloud (éditions "quran-uthmani" et "fr.hamidullah"),
 * stockées localement dans Room.
 */
class AlQuranRepository(
    private val cacheDao: QuranCacheDao,
    private val surahDao: SurahDao
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun observeCachedSurahs(): Flow<List<SurahEntity>> = surahDao.observeCachedSurahs()

    fun observeSurahWithVerses(surahNumber: Int): Flow<SurahWithVerses?> =
        surahDao.observeSurahWithVerses(surahNumber)

    suspend fun fetchAyah(surah: Int, ayah: Int): Result<FetchedAyah> = withContext(Dispatchers.IO) {
        if (surah !in 1..114 || ayah < 1) {
            return@withContext Result.failure(
                IllegalArgumentException("Référence invalide : sourate $surah, verset $ayah.")
            )
        }

        // 1. Vérifier d'abord la table normalisée des sourates/versets Room
        val normalizedVerse = surahDao.getVerse(surah, ayah)
        if (normalizedVerse != null) {
            val surahMeta = surahDao.getSurah(surah)
            return@withContext Result.success(
                FetchedAyah(
                    surah = surah,
                    ayah = ayah,
                    uthmaniText = normalizedVerse.uthmaniText,
                    frenchTranslation = normalizedVerse.frenchTranslation,
                    surahArabicName = surahMeta?.arabicName ?: "سورة $surah",
                    surahEnglishName = surahMeta?.englishName ?: "Sourate $surah"
                )
            )
        }

        // 2. Vérifier ensuite l'ancien cache plat quran_cache et rétro-alimenter surah_verses
        val key = "$surah:$ayah"
        val cached = cacheDao.getVerse(key)
        if (cached != null) {
            saveSingleVerseToSurahTables(
                surah = cached.surah,
                ayah = cached.ayah,
                uthmaniText = cached.uthmaniText,
                frenchTranslation = cached.frenchTranslation,
                surahArabicName = cached.surahArabicName,
                surahEnglishName = cached.surahEnglishName,
                totalAyahs = ayah
            )
            return@withContext Result.success(
                FetchedAyah(
                    surah = cached.surah,
                    ayah = cached.ayah,
                    uthmaniText = cached.uthmaniText,
                    frenchTranslation = cached.frenchTranslation,
                    surahArabicName = cached.surahArabicName,
                    surahEnglishName = cached.surahEnglishName
                )
            )
        }

        try {
            val url = "https://api.alquran.cloud/v1/ayah/$surah:$ayah/editions/quran-uthmani,fr.hamidullah"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Erreur api.alquran.cloud (${response.code}). Vérifiez le numéro de verset.")
                    )
                }
                val body = response.body?.string()
                    ?: return@withContext Result.failure(IllegalStateException("Réponse vide de api.alquran.cloud."))

                val root = JSONObject(body)
                val dataArr = root.getJSONArray("data")
                if (dataArr.length() < 2) {
                    return@withContext Result.failure(IllegalStateException("Éditions manquantes dans la réponse api.alquran.cloud."))
                }

                val arObj = dataArr.getJSONObject(0)
                val frObj = dataArr.getJSONObject(1)

                val uthmaniText = arObj.getString("text")
                val frenchTranslation = frObj.getString("text")
                val surahMeta = arObj.getJSONObject("surah")
                val surahArabicName = surahMeta.optString("name", "سورة $surah")
                val surahEnglishName = surahMeta.optString("englishName", "Sourate $surah")
                val numberOfAyahs = surahMeta.optInt("numberOfAyahs", ayah).coerceAtLeast(ayah)

                cacheDao.saveVerse(
                    QuranCacheEntity(
                        key = key,
                        surah = surah,
                        ayah = ayah,
                        uthmaniText = uthmaniText,
                        frenchTranslation = frenchTranslation,
                        surahArabicName = surahArabicName,
                        surahEnglishName = surahEnglishName
                    )
                )
                saveSingleVerseToSurahTables(
                    surah = surah,
                    ayah = ayah,
                    uthmaniText = uthmaniText,
                    frenchTranslation = frenchTranslation,
                    surahArabicName = surahArabicName,
                    surahEnglishName = surahEnglishName,
                    totalAyahs = numberOfAyahs
                )

                Result.success(
                    FetchedAyah(
                        surah = surah,
                        ayah = ayah,
                        uthmaniText = uthmaniText,
                        frenchTranslation = frenchTranslation,
                        surahArabicName = surahArabicName,
                        surahEnglishName = surahEnglishName
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Impossible de contacter api.alquran.cloud : ${e.localizedMessage ?: "erreur réseau"}")
            )
        }
    }

    /**
     * Télécharge une sourate complète en script Uthmani + traduction française
     * et l'enregistre localement dans Room pour une utilisation et vérification hors-ligne.
     */
    suspend fun fetchAndCacheSurah(surah: Int): Result<SurahWithVerses> = withContext(Dispatchers.IO) {
        if (surah !in 1..114) {
            return@withContext Result.failure(
                IllegalArgumentException("Numéro de sourate invalide : $surah (1 à 114).")
            )
        }

        val existing = surahDao.getSurahWithVersesOnce(surah)
        if (existing != null && existing.surah.isFullSurahCached && existing.verses.size >= existing.surah.ayahCount) {
            return@withContext Result.success(existing)
        }

        try {
            val url = "https://api.alquran.cloud/v1/surah/$surah/editions/quran-uthmani,fr.hamidullah"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Erreur api.alquran.cloud (${response.code}) lors du chargement de la sourate $surah.")
                    )
                }
                val body = response.body?.string()
                    ?: return@withContext Result.failure(IllegalStateException("Réponse vide de api.alquran.cloud."))

                val root = JSONObject(body)
                val dataArr = root.getJSONArray("data")
                if (dataArr.length() < 2) {
                    return@withContext Result.failure(IllegalStateException("Éditions manquantes pour la sourate $surah."))
                }

                val arSurah = dataArr.getJSONObject(0)
                val frSurah = dataArr.getJSONObject(1)

                val arabicName = arSurah.optString("name", "سورة $surah")
                val englishName = arSurah.optString("englishName", "Sourate $surah")
                val arAyahs = arSurah.getJSONArray("ayahs")
                val frAyahs = frSurah.getJSONArray("ayahs")
                val count = arAyahs.length()
                val now = System.currentTimeMillis()

                val verseEntities = ArrayList<SurahVerseEntity>(count)
                for (i in 0 until count) {
                    val arAyahObj = arAyahs.getJSONObject(i)
                    val ayahNumber = arAyahObj.getInt("numberInSurah")
                    // Copie EXACTE du script Uthmani sans normalisation
                    val uthmaniText = arAyahObj.getString("text")
                    val frenchText = if (i < frAyahs.length()) frAyahs.getJSONObject(i).optString("text", "") else ""

                    verseEntities.add(
                        SurahVerseEntity(
                            id = "$surah:$ayahNumber",
                            surahNumber = surah,
                            ayahNumber = ayahNumber,
                            uthmaniText = uthmaniText,
                            frenchTranslation = frenchText,
                            cachedAtMillis = now
                        )
                    )
                    cacheDao.saveVerse(
                        QuranCacheEntity(
                            key = "$surah:$ayahNumber",
                            surah = surah,
                            ayah = ayahNumber,
                            uthmaniText = uthmaniText,
                            frenchTranslation = frenchText,
                            surahArabicName = arabicName,
                            surahEnglishName = englishName,
                            cachedAtMillis = now
                        )
                    )
                }

                val surahEntity = SurahEntity(
                    surahNumber = surah,
                    arabicName = arabicName,
                    englishName = englishName,
                    ayahCount = arSurah.optInt("numberOfAyahs", count).coerceAtLeast(count),
                    isFullSurahCached = true,
                    cachedAtMillis = now
                )
                surahDao.saveSurahAndVerses(surahEntity, verseEntities)

                Result.success(SurahWithVerses(surah = surahEntity, verses = verseEntities))
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Impossible de télécharger la sourate $surah : ${e.localizedMessage ?: "erreur réseau"}")
            )
        }
    }

    private suspend fun saveSingleVerseToSurahTables(
        surah: Int,
        ayah: Int,
        uthmaniText: String,
        frenchTranslation: String,
        surahArabicName: String,
        surahEnglishName: String,
        totalAyahs: Int
    ) {
        val existingSurah = surahDao.getSurah(surah)
        val surahEntity = SurahEntity(
            surahNumber = surah,
            arabicName = existingSurah?.arabicName?.takeIf { it.isNotBlank() } ?: surahArabicName,
            englishName = existingSurah?.englishName?.takeIf { it.isNotBlank() } ?: surahEnglishName,
            ayahCount = maxOf(existingSurah?.ayahCount ?: 0, totalAyahs),
            isFullSurahCached = existingSurah?.isFullSurahCached ?: false
        )
        val verseEntity = SurahVerseEntity(
            id = "$surah:$ayah",
            surahNumber = surah,
            ayahNumber = ayah,
            uthmaniText = uthmaniText,
            frenchTranslation = frenchTranslation
        )
        surahDao.saveSurahAndVerses(surahEntity, listOf(verseEntity))
    }

    /**
     * Met à jour un événement coranique existant avec le texte exact téléchargé
     * et répartit les mots régulièrement sur la durée [debut, fin] existante (Partie 5).
     */
    fun applyFetchedAyahToEvent(event: QuranEvent, fetched: FetchedAyah): QuranEvent {
        // Découpage uniquement sur les espaces ASCII pour préserver tous les signes arabes collés aux mots
        val tokens = fetched.uthmaniText.split(' ').filter { it.isNotEmpty() }
        val duration = (event.fin - event.debut).coerceAtLeast(0.5)
        val step = if (tokens.isNotEmpty()) duration / tokens.size else duration

        val distributedWords = tokens.mapIndexed { idx, token ->
            val wStart = event.debut + idx * step
            val wEnd = if (idx == tokens.lastIndex) event.fin else event.debut + (idx + 1) * step
            QuranWord(
                raw = token,
                debut = wStart,
                fin = wEnd,
                sure = 1.0
            )
        }

        return event.copy(
            sourate = fetched.surah,
            verset = fetched.ayah,
            titre = "${fetched.surahArabicName} — ${fetched.surahEnglishName} | Verset ${fetched.ayah}",
            traduction = fetched.frenchTranslation,
            complet = true,
            fiabilite = 1.0,
            mots = distributedWords,
            isValidated = true
        )
    }
}
