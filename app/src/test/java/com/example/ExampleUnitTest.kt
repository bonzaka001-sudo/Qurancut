package com.example

import com.example.data.model.AutoSubtitleClip
import com.example.data.model.EffectPreset
import com.example.data.model.FilterPreset
import com.example.data.model.ProjectDocument
import com.example.data.model.QuranEvent
import com.example.data.model.QuranWord
import com.example.legendes.WordGroupingEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun wordGrouping_splitsAtPauseSignAndMergesShortTailWithMedallion() {
        val words = listOf(
            QuranWord("w1", 0.0, 0.5),
            QuranWord("w2", 0.5, 1.0),
            QuranWord("w3\u06D6", 1.0, 1.5), // signe de pause au 3e mot -> coupe
            QuranWord("w4", 1.5, 2.0),
            QuranWord("w5", 2.0, 2.5),
            QuranWord("w6", 2.5, 3.0),
            QuranWord("w7", 3.0, 3.5)
        )
        val event = QuranEvent(
            sourate = 2,
            verset = 12,
            titre = "test",
            debut = 0.0,
            fin = 3.5,
            complet = true,
            fiabilite = 0.95,
            mots = words
        )
        val groups = WordGroupingEngine.buildGroupsForEvent(event)
        assertEquals(2, groups.size)
        assertEquals(3, groups[0].words.size)
        assertEquals(4, groups[1].words.size)
        val (displayText, _) = groups[1].buildDisplayData()
        assertTrue(displayText.endsWith("\u06DD\u0661\u0662"))
    }

    @Test
    fun wordGrouping_mergesOneOrTwoWordTailIntoPreviousGroup() {
        val words = listOf(
            QuranWord("a1", 0.0, 0.5),
            QuranWord("a2", 0.5, 1.0),
            QuranWord("a3\u06D7", 1.0, 1.5),
            QuranWord("a4", 1.5, 2.0),
            QuranWord("a5", 2.0, 2.5) // reste de 2 mots -> fusionné
        )
        val event = QuranEvent(
            sourate = 112,
            verset = 1,
            titre = "test",
            debut = 0.0,
            fin = 2.5,
            complet = true,
            fiabilite = 0.95,
            mots = words
        )
        val groups = WordGroupingEngine.buildGroupsForEvent(event)
        assertEquals(1, groups.size)
        assertEquals(5, groups[0].words.size)
    }

    @Test
    fun wordGrouping_splitsAtEightWordsMaxWithoutPauseSign() {
        val words = (1..12).map { i -> QuranWord("k$i", (i - 1) * 0.4, i * 0.4) }
        val event = QuranEvent(
            sourate = 2,
            verset = 255,
            titre = "test",
            debut = 0.0,
            fin = 4.8,
            complet = true,
            fiabilite = 0.99,
            mots = words
        )
        val groups = WordGroupingEngine.buildGroupsForEvent(event)
        assertEquals(2, groups.size)
        assertEquals(8, groups[0].words.size)
        assertEquals(4, groups[1].words.size)
    }

    @Test
    fun project_blocksExportWhenVerificationPendingAndAllowsWhenValidated() {
        val lowConfidence = QuranEvent(
            sourate = 1,
            verset = 1,
            titre = "test",
            debut = 0.0,
            fin = 2.0,
            complet = true,
            fiabilite = 0.65,
            isValidated = false
        )
        val blockedDoc = ProjectDocument(name = "Test", quranEvents = listOf(lowConfidence))
        assertTrue(blockedDoc.hasPendingVerification)

        val validatedDoc = blockedDoc.copy(
            quranEvents = blockedDoc.quranEvents.map { it.copy(isValidated = true) }
        )
        assertFalse(validatedDoc.hasPendingVerification)
    }

    @Test
    fun projectDocument_moshiRoundTripPreservesAllSettings() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ProjectDocument::class.java)
        val doc = ProjectDocument(
            name = "Backup Test",
            globalFilter = FilterPreset.CINEMA,
            globalEffect = EffectPreset.FLOU,
            autoSubtitles = listOf(
                AutoSubtitleClip(
                    text = "Premier segment",
                    translatedText = "First segment",
                    startTimeSec = 0.5,
                    endTimeSec = 2.5
                )
            )
        )
        val json = adapter.toJson(doc)
        val restored = adapter.fromJson(json)
        assertEquals(doc.name, restored?.name)
        assertEquals(FilterPreset.CINEMA, restored?.globalFilter)
        assertEquals(EffectPreset.FLOU, restored?.globalEffect)
        assertEquals(1, restored?.autoSubtitles?.size)
        assertEquals("Premier segment", restored?.autoSubtitles?.first()?.text)
    }
}

