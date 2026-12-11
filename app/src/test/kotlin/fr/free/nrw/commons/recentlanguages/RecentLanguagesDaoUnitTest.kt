package fr.free.nrw.commons.recentlanguages

import androidx.room.Room.inMemoryDatabaseBuilder
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nhaarman.mockitokotlin2.inOrder
import com.nhaarman.mockitokotlin2.mock
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.db.AppDatabase
import fr.free.nrw.commons.recentlanguages.RecentLanguagesTable.CREATE_TABLE_STATEMENT
import fr.free.nrw.commons.recentlanguages.RecentLanguagesTable.DROP_TABLE_STATEMENT
import fr.free.nrw.commons.recentlanguages.RecentLanguagesTable.onCreate
import fr.free.nrw.commons.recentlanguages.RecentLanguagesTable.onDelete
import fr.free.nrw.commons.recentlanguages.RecentLanguagesTable.onUpdate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class RecentLanguagesDaoUnitTest {
    private lateinit var recentLanguagesRoomDao: RecentLanguagesRoomDao
    private lateinit var appDatabase: AppDatabase
    private val database: SupportSQLiteDatabase = mock()
    private lateinit var exampleLanguage: Language

    @Before
    fun createDb() {
        appDatabase =
            inMemoryDatabaseBuilder(
                context = ApplicationProvider.getApplicationContext(),
                klass = AppDatabase::class.java,
            ).allowMainThreadQueries().build()
        recentLanguagesRoomDao = appDatabase.recentLanguagesRoomDao()
        exampleLanguage = Language("English", "en")
    }

    @After
    fun closeDb() {
        appDatabase.close()
    }

    @Test
    fun createTable() {
        onCreate(database)
        verify(database).execSQL(CREATE_TABLE_STATEMENT)
    }

    @Test
    fun deleteTable() {
        onDelete(database)
        inOrder(database) {
            verify(database).execSQL(DROP_TABLE_STATEMENT)
        }
    }

    @Test
    fun migrateTableVersionFrom_v1_to_v2() {
        onUpdate(database, 1, 2)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v2_to_v3() {
        onUpdate(database, 2, 3)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v3_to_v4() {
        onUpdate(database, 3, 4)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v4_to_v5() {
        onUpdate(database, 4, 5)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v5_to_v6() {
        onUpdate(database, 5, 6)
        // Table didnt exist in version 6
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v6_to_v7() {
        onUpdate(database, 6, 7)
        // Table didnt exist in version 7
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v7_to_v8() {
        onUpdate(database, 7, 8)
        // Table didnt exist in version 8
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v8_to_v9() {
        onUpdate(database, 8, 9)
        // Table didnt exist in version 9
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v9_to_v10() {
        onUpdate(database, 9, 10)
        // Table didnt exist in version 10
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v10_to_v11() {
        onUpdate(database, 10, 11)
        // Table didnt exist in version 11
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v11_to_v12() {
        onUpdate(database, 11, 12)
        // Table didnt exist in version 12
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v12_to_v13() {
        onUpdate(database, 12, 13)
        // Table didnt exist in version 13
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v13_to_v14() {
        onUpdate(database, 13, 14)
        // Table didnt exist in version 14
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v14_to_v15() {
        onUpdate(database, 14, 15)
        // Table didnt exist in version 15
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v15_to_v16() {
        onUpdate(database, 15, 16)
        // Table didnt exist in version 16
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v16_to_v17() {
        onUpdate(database, 16, 17)
        // Table didnt exist in version 17
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v18_to_v19() {
        onUpdate(database, 18, 19)
        // Table didnt exist in version 18
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v19_to_v20() {
        onUpdate(database, 19, 20)
        verify(database).execSQL(CREATE_TABLE_STATEMENT)
    }

    @Test
    fun migrateTableVersionFrom_v20_to_v20() {
        onUpdate(database, 20, 20)
        verifyNoInteractions(database)
    }

    @Test
    fun testGetRecentLanguages() {
        for (i in 1..5) {
            recentLanguagesRoomDao.addRecentLanguage(Language("Lang$i", "code$i")).blockingAwait()
        }

        val result = recentLanguagesRoomDao.getRecentLanguages().blockingGet()
        assertEquals(5, result.size)
    }

    @Test
    fun findExistingLanguage() {
        recentLanguagesRoomDao.addRecentLanguage(exampleLanguage).blockingAwait()
        assertTrue(recentLanguagesRoomDao.findRecentLanguage(exampleLanguage.languageCode).blockingGet())
    }

    @Test
    fun findNotExistingLanguage() {
        assertFalse(recentLanguagesRoomDao.findRecentLanguage(exampleLanguage.languageCode).blockingGet())
    }

    @Test
    fun testAddNewLanguage() {
        recentLanguagesRoomDao.addRecentLanguage(exampleLanguage).blockingAwait()
        val result = recentLanguagesRoomDao.getRecentLanguages().blockingGet()
        assertEquals(1, result.size)
        assertEquals(exampleLanguage.languageName, result[0].languageName)
    }

    @Test
    fun testAddExistingLanguageMovesItToTop() {
        recentLanguagesRoomDao.addRecentLanguage(exampleLanguage).blockingAwait()
        recentLanguagesRoomDao.addRecentLanguage(Language("French", "fr")).blockingAwait()
        recentLanguagesRoomDao.addRecentLanguage(exampleLanguage).blockingAwait()

        val result = recentLanguagesRoomDao.getRecentLanguages().blockingGet()
        assertEquals(listOf(exampleLanguage, Language("French", "fr")), result)
    }

    @Test
    fun testDeleteLanguage() {
        recentLanguagesRoomDao.addRecentLanguage(exampleLanguage).blockingAwait()
        assertTrue(recentLanguagesRoomDao.findRecentLanguage(exampleLanguage.languageCode).blockingGet())

        recentLanguagesRoomDao.deleteRecentLanguage(exampleLanguage.languageCode).blockingAwait()
        assertFalse(recentLanguagesRoomDao.findRecentLanguage(exampleLanguage.languageCode).blockingGet())
    }
}
