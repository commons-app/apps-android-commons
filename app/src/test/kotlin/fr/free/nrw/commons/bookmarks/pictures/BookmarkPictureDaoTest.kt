package fr.free.nrw.commons.bookmarks.pictures

import androidx.sqlite.db.SupportSQLiteDatabase
import com.nhaarman.mockitokotlin2.inOrder
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import fr.free.nrw.commons.bookmarks.models.Bookmark
import fr.free.nrw.commons.bookmarks.pictures.BookmarksTable.CREATE_TABLE_STATEMENT
import fr.free.nrw.commons.bookmarks.pictures.BookmarksTable.DROP_TABLE_STATEMENT
import fr.free.nrw.commons.bookmarks.pictures.BookmarksTable.onCreate
import fr.free.nrw.commons.bookmarks.pictures.BookmarksTable.onDelete
import fr.free.nrw.commons.bookmarks.pictures.BookmarksTable.onUpdate
import fr.free.nrw.commons.db.InMemoryDatabaseTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.verifyNoInteractions

class BookmarkPictureDaoTest : InMemoryDatabaseTest() {
    private val database: SupportSQLiteDatabase = mock()

    private lateinit var testObject: BookmarkPicturesRoomDao
    private val exampleBookmark = Bookmark("mediaName", "creatorName")

    @Before
    fun setUp() {
        testObject = roomDatabase.bookmarkPicturesRoomDao()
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
            verify(database).execSQL(CREATE_TABLE_STATEMENT)
        }
    }

    @Test
    fun getAllBookmarks() {
        for (i in 1..5) {
            testObject.updateBookmark(Bookmark("media $i", "creator $i")).blockingGet()
        }

        val result = testObject.getAllBookmarks().blockingGet()

        assertEquals(5, result.size)
        assertEquals("media 1", result[0].mediaName)
        assertEquals("creator 1", result[0].mediaCreator)
    }

    @Test
    fun getAllBookmarksWhenEmpty() {
        assertTrue(testObject.getAllBookmarks().blockingGet().isEmpty())
    }

    @Test
    fun updateNewBookmark() {
        assertTrue(testObject.updateBookmark(exampleBookmark).blockingGet())
        assertTrue(testObject.findBookmark(exampleBookmark).blockingGet())
    }

    @Test
    fun updateExistingBookmark() {
        testObject.updateBookmark(exampleBookmark).blockingGet()

        assertFalse(testObject.updateBookmark(exampleBookmark).blockingGet())
        assertFalse(testObject.findBookmark(exampleBookmark).blockingGet())
    }

    @Test
    fun findNotExistingBookmark() {
        assertFalse(testObject.findBookmark(exampleBookmark).blockingGet())
    }

    @Test
    fun findNullBookmark() {
        assertFalse(testObject.findBookmark(null).blockingGet())
    }

    @Test
    fun migrateTableVersionFrom_v1_to_v2() {
        onUpdate(database, 1, 2)
        // Table didn't exist before v5
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v2_to_v3() {
        onUpdate(database, 2, 3)
        // Table didn't exist before v5
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v3_to_v4() {
        onUpdate(database, 3, 4)
        // Table didn't exist before v5
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v4_to_v5() {
        onUpdate(database, 4, 5)
        // Table didn't change in version 5
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v5_to_v6() {
        onUpdate(database, 5, 6)
        // Table didn't change in version 6
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v6_to_v7() {
        onUpdate(database, 6, 7)
        // Table didn't change in version 7
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v7_to_v8() {
        onUpdate(database, 7, 8)
        verify(database).execSQL(CREATE_TABLE_STATEMENT)
    }
}
