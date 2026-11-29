package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.legendes.AnalyseJsonParser
import com.example.legendes.AnalyseParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("QuranCut", appName)
    }

    @Test
    fun `parse analyse json preserves exact raw Arabic characters`() {
        val sampleJson = """
            {
              "largeur": 720, "hauteur": 1280, "duree": 12.0, "audio_seul": false,
              "evenements": [
                {
                  "sourate": 112, "verset": 1,
                  "titre": "سورة الإخلاص — Al-Ikhlaas | Verset 1",
                  "traduction": "Dis : Il est Allah, Unique.",
                  "debut": 1.0, "fin": 3.5, "complet": true, "fiabilite": 0.92,
                  "mots": [
                    {"raw": "قُلْ", "debut": 1.0, "fin": 1.5, "sure": 1.0},
                    {"raw": "هُوَ", "debut": 1.5, "fin": 2.0, "sure": 1.0},
                    {"raw": "ٱللَّهُ", "debut": 2.0, "fin": 2.7, "sure": 1.0},
                    {"raw": "أَحَدٌ", "debut": 2.7, "fin": 3.5, "sure": 1.0}
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = AnalyseJsonParser.parse(sampleJson)
        assertTrue(result is AnalyseParseResult.Success)
        val doc = (result as AnalyseParseResult.Success).document
        assertEquals(1, doc.evenements.size)
        assertEquals("قُلْ", doc.evenements[0].mots[0].raw)
        assertFalse(doc.evenements[0].requiresVerification)
    }
}
