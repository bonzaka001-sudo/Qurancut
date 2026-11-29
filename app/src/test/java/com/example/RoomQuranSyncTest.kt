package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.SurahEntity
import com.example.data.db.SurahVerseEntity
import com.example.data.model.QuranEvent
import com.example.data.model.QuranWord
import com.example.data.repository.QuranSyncRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomQuranSyncTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `store and observe full surah in exact Uthmani script`() = runTest {
        val surah = SurahEntity(
            surahNumber = 112,
            arabicName = "سُورَةُ الإِخْلَاصِ",
            englishName = "Al-Ikhlaas",
            ayahCount = 4,
            isFullSurahCached = true
        )
        val verses = listOf(
            SurahVerseEntity(
                id = "112:1",
                surahNumber = 112,
                ayahNumber = 1,
                uthmaniText = "قُلْ هُوَ ٱللَّهُ أَحَدٌ",
                frenchTranslation = "Dis : Il est Allah, Unique."
            ),
            SurahVerseEntity(
                id = "112:2",
                surahNumber = 112,
                ayahNumber = 2,
                uthmaniText = "ٱللَّهُ ٱلصَّمَدُ",
                frenchTranslation = "Allah, Le Seul à être imploré."
            )
        )

        db.surahDao().saveSurahAndVerses(surah, verses)

        val cachedSurahs = db.surahDao().observeCachedSurahs().first()
        assertEquals(1, cachedSurahs.size)
        assertTrue(cachedSurahs[0].isFullSurahCached)

        val withVerses = db.surahDao().observeSurahWithVerses(112).first()
        assertNotNull(withVerses)
        assertEquals(2, withVerses!!.verses.size)
        assertEquals("قُلْ هُوَ ٱللَّهُ أَحَدٌ", withVerses.verses[0].uthmaniText)

        db.surahDao().deleteSurah(112)
        assertNull(db.surahDao().getVerse(112, 1))
    }

    @Test
    fun `sync temporal mappings and query active subtitle by timestamp`() = runTest {
        val syncRepo = QuranSyncRepository(db.quranTimingDao())
        val projectId = "proj_sync_test"

        val events = listOf(
            QuranEvent(
                id = "ev_1",
                sourate = 112,
                verset = 1,
                titre = "Sourate 112 | Verset 1",
                traduction = "Dis : Il est Allah, Unique.",
                debut = 1.0,
                fin = 4.0,
                complet = true,
                fiabilite = 0.95,
                mots = listOf(
                    QuranWord(raw = "قُلْ", debut = 1.0, fin = 1.7, sure = 1.0),
                    QuranWord(raw = "هُوَ", debut = 1.7, fin = 2.4, sure = 0.96),
                    QuranWord(raw = "ٱللَّهُ", debut = 2.4, fin = 3.2, sure = 0.98),
                    QuranWord(raw = "أَحَدٌ", debut = 3.2, fin = 4.0, sure = 0.94)
                ),
                isValidated = true
            ),
            QuranEvent(
                id = "ev_2",
                sourate = 112,
                verset = 2,
                titre = "Sourate 112 | Verset 2",
                traduction = "Allah, Le Seul à être imploré.",
                debut = 5.0,
                fin = 8.0,
                complet = true,
                fiabilite = 0.91,
                mots = listOf(
                    QuranWord(raw = "ٱللَّهُ", debut = 5.0, fin = 6.5, sure = 0.95),
                    QuranWord(raw = "ٱلصَّمَدُ", debut = 6.5, fin = 8.0, sure = 0.92)
                ),
                isValidated = true
            )
        )

        syncRepo.syncProjectEvents(projectId, events)

        val allMappings = syncRepo.observeProjectTimings(projectId).first()
        assertEquals(2, allMappings.size)
        assertEquals(4, allMappings[0].mots.size)
        assertEquals("ٱللَّهُ", allMappings[0].mots[2].raw)

        val activeAt25 = syncRepo.observeActiveTimingsAt(projectId, 2.5).first()
        assertEquals(1, activeAt25.size)
        assertEquals(1, activeAt25[0].verset)

        val activeAt45 = syncRepo.observeActiveTimingsAt(projectId, 4.5).first()
        assertTrue(activeAt45.isEmpty())

        val activeAt60 = syncRepo.observeActiveTimingsAt(projectId, 6.0).first()
        assertEquals(1, activeAt60.size)
        assertEquals(2, activeAt60[0].verset)

        syncRepo.deleteProjectTimings(projectId)
        assertTrue(syncRepo.getProjectTimingsOnce(projectId).isEmpty())
    }

    @Test
    fun `migration from v1 to v2 preserves projects and creates new tables`() = runTest {
        val dbName = "migration_test_v1_v2.db"
        File(context.getDatabasePath(dbName).path).delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, `thumbnailUri` TEXT, `documentJson` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `quran_cache` (`key` TEXT NOT NULL, `surah` INTEGER NOT NULL, `ayah` INTEGER NOT NULL, `uthmaniText` TEXT NOT NULL, `frenchTranslation` TEXT NOT NULL, `surahArabicName` TEXT NOT NULL, `surahEnglishName` TEXT NOT NULL, `cachedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`key`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `library_items` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `uriString` TEXT NOT NULL, `category` TEXT NOT NULL, `isFavorite` INTEGER NOT NULL, `addedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "INSERT INTO `projects` (`id`, `name`, `createdAtMillis`, `updatedAtMillis`, `thumbnailUri`, `documentJson`) VALUES ('p1', 'Test V1', 100, 200, NULL, '{}')"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        val preserved = migratedDb.projectDao().getProjectById("p1")
        assertNotNull(preserved)
        assertEquals("Test V1", preserved!!.name)

        migratedDb.surahDao().saveSurahAndVerses(
            SurahEntity(1, "سُورَةُ ٱلْفَاتِحَةِ", "Al-Faatiha", 7, true),
            listOf(SurahVerseEntity("1:1", 1, 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "Au nom d'Allah"))
        )
        assertEquals("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", migratedDb.surahDao().getVerse(1, 1)?.uthmaniText)

        migratedDb.close()
        context.deleteDatabase(dbName)
    }
}
