package com.example.legendes

import com.example.data.model.QuranEvent
import com.example.data.model.QuranWord

/**
 * Groupe de mots prêt pour le rendu sur le Canvas.
 * Contient les mots exacts sans aucune transformation de caractères.
 */
data class WordGroup(
    val eventId: String,
    val words: List<QuranWord>,
    val debut: Double,
    val fin: Double,
    val appendEndMedallion: Boolean,
    val verseNumber: Int
) {
    /**
     * Construit le texte complet à afficher (et les indices de chaque mot pour la surbrillance)
     * sans jamais découper ou altérer les caractères arabes.
     */
    fun buildDisplayData(): Pair<String, List<IntRange>> {
        val builder = StringBuilder()
        val ranges = ArrayList<IntRange>(words.size)

        words.forEachIndexed { index, word ->
            if (index > 0) {
                builder.append(' ')
            }
            val start = builder.length
            builder.append(word.raw)
            val end = builder.length
            ranges.add(start until end)
        }

        if (appendEndMedallion && verseNumber >= 1) {
            builder.append(' ')
            builder.append('\u06DD')
            builder.append(WordGroupingEngine.toArabicIndicDigits(verseNumber))
        }

        return builder.toString() to ranges
    }
}

/**
 * Moteur de découpage en groupes de mots selon les règles strictes de la Partie 4 :
 * - On coupe après un mot contenant un signe de pause coranique (U+06D6 à U+06DC)
 *   si le groupe courant a au moins 3 mots, ou au plus tous les 8 mots ;
 * - Si le dernier groupe d'un verset n'a que 1 ou 2 mots, on le fusionne avec le précédent ;
 * - À la fin du dernier groupe d'un verset complet (verset >= 1) :
 *   ajouter un espace, le caractère ۝ (U+06DD) puis le numéro en chiffres arabes-indiens.
 */
object WordGroupingEngine {

    private val ARABIC_INDIC_DIGITS = charArrayOf(
        '\u0660', '\u0661', '\u0662', '\u0663', '\u0664',
        '\u0665', '\u0666', '\u0667', '\u0668', '\u0669'
    )

    fun toArabicIndicDigits(number: Int): String {
        if (number <= 0) return ARABIC_INDIC_DIGITS[0].toString()
        return number.toString().map { ch ->
            val digit = ch - '0'
            if (digit in 0..9) ARABIC_INDIC_DIGITS[digit] else ch
        }.joinToString("")
    }

    fun containsQuranicPauseSign(word: String): Boolean {
        for (ch in word) {
            if (ch in '\u06D6'..'\u06DC') return true
        }
        return false
    }

    fun buildGroupsForEvent(event: QuranEvent): List<WordGroup> {
        val mots = event.mots
        if (mots.isEmpty()) return emptyList()

        val rawBuckets = mutableListOf<MutableList<QuranWord>>()
        var current = mutableListOf<QuranWord>()

        for (word in mots) {
            current.add(word)
            val hasPause = containsQuranicPauseSign(word.raw)
            val shouldCut = (hasPause && current.size >= 3) || current.size >= 8
            if (shouldCut) {
                rawBuckets.add(current)
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) {
            rawBuckets.add(current)
        }

        // Si le dernier groupe d'un verset n'a que 1 ou 2 mots, fusionner avec le précédent
        if (rawBuckets.size >= 2 && rawBuckets.last().size <= 2) {
            val last = rawBuckets.removeAt(rawBuckets.lastIndex)
            rawBuckets.last().addAll(last)
        }

        val lastIndex = rawBuckets.lastIndex
        val isCompleteVerse = event.complet && event.verset >= 1

        return rawBuckets.mapIndexed { idx, bucket ->
            val groupStart = if (idx == 0) event.debut else bucket.first().debut
            val groupEnd = if (idx == lastIndex) event.fin else bucket.last().fin
            WordGroup(
                eventId = event.id,
                words = bucket,
                debut = groupStart,
                fin = groupEnd.coerceAtLeast(groupStart + 0.05),
                appendEndMedallion = isCompleteVerse && (idx == lastIndex),
                verseNumber = event.verset
            )
        }
    }

    fun buildAllGroups(events: List<QuranEvent>): Map<String, List<WordGroup>> {
        return events.associate { event -> event.id to buildGroupsForEvent(event) }
    }
}
