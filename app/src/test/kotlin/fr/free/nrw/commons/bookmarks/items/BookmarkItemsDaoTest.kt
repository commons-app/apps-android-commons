package fr.free.nrw.commons.bookmarks.items

import androidx.sqlite.db.SupportSQLiteDatabase
import com.nhaarman.mockitokotlin2.inOrder
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import fr.free.nrw.commons.bookmarks.items.BookmarkItemsTable.CREATE_TABLE_STATEMENT
import fr.free.nrw.commons.bookmarks.items.BookmarkItemsTable.DROP_TABLE_STATEMENT
import fr.free.nrw.commons.bookmarks.items.BookmarkItemsTable.onCreate
import fr.free.nrw.commons.bookmarks.items.BookmarkItemsTable.onDelete
import fr.free.nrw.commons.bookmarks.items.BookmarkItemsTable.onUpdate
import fr.free.nrw.commons.category.CategoryItem
import fr.free.nrw.commons.db.InMemoryDatabaseTest
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.verifyNoInteractions

class BookmarkItemsDaoTest : InMemoryDatabaseTest() {
    private val database: SupportSQLiteDatabase = mock()

    private lateinit var testObject: BookmarkItemsRoomDao
    private val exampleItemBookmark =
        DepictedItem(
            "itemName",
            "itemDescription",
            "itemImageUrl",
            listOf("instance"),
            listOf(
                CategoryItem(
                    "category name",
                    "category description",
                    "category thumbnail",
                    false,
                ),
            ),
            false,
            "itemID",
        )

    @Before
    fun setUp() {
        testObject = roomDatabase.bookmarkItemsRoomDao()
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
    fun getAllItemsBookmarks() {
        testObject.updateBookmarkItem(exampleItemBookmark).blockingGet()

        val result = testObject.getAllBookmarksItems().blockingGet()

        assertEquals(1, result.size)
        val item = result[0]
        assertEquals("itemName", item.name)
        assertEquals("itemDescription", item.description)
        assertEquals("itemImageUrl", item.imageUrl)
        assertEquals(listOf("instance"), item.instanceOfs)
        assertEquals(
            listOf(CategoryItem("category name", "category description", "category thumbnail", false)),
            item.commonsCategories,
        )
        assertFalse(item.isSelected)
        assertEquals("itemID", item.id)
    }

    @Test
    fun getAllItemsBookmarksWhenEmpty() {
        assertTrue(testObject.getAllBookmarksItems().blockingGet().isEmpty())
    }

    @Test
    fun updateNewItemBookmark() {
        assertTrue(testObject.updateBookmarkItem(exampleItemBookmark).blockingGet())
        assertTrue(testObject.findBookmark(exampleItemBookmark.id).blockingGet())
    }

    @Test
    fun updateExistingItemBookmark() {
        testObject.updateBookmarkItem(exampleItemBookmark).blockingGet()

        assertFalse(testObject.updateBookmarkItem(exampleItemBookmark).blockingGet())
        assertFalse(testObject.findBookmark(exampleItemBookmark.id).blockingGet())
    }

    @Test
    fun findNotExistingItemBookmark() {
        assertFalse(testObject.findBookmark(exampleItemBookmark.id).blockingGet())
    }

    @Test
    fun findNullItemBookmark() {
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
        // Table didn't change in version 8
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v8_to_v9() {
        onUpdate(database, 8, 9)
        // Table didn't change in version 9
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v9_to_v10() {
        onUpdate(database, 9, 10)
        // Table didn't change in version 10
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v10_to_v11() {
        onUpdate(database, 10, 11)
        // Table didn't change in version 11
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v11_to_v12() {
        onUpdate(database, 11, 12)
        // Table didn't change in version 12
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v12_to_v13() {
        onUpdate(database, 12, 13)
        // Table didn't change in version 13
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v13_to_v14() {
        onUpdate(database, 13, 14)
        // Table didn't change in version 14
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v14_to_v15() {
        onUpdate(database, 14, 15)
        // Table didn't change in version 15
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v15_to_v16() {
        onUpdate(database, 15, 16)
        // Table didn't change in version 16
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v16_to_v17() {
        onUpdate(database, 16, 17)
        // Table didn't change in version 17
        verifyNoInteractions(database)
    }

    @Test
    fun migrateTableVersionFrom_v18_to_v19() {
        onUpdate(database, 18, 19)
        verify(database).execSQL(CREATE_TABLE_STATEMENT)
    }

    @Test
    fun migrateTableVersionFrom_v19_to_v19() {
        onUpdate(database, 19, 19)
        verifyNoInteractions(database)
    }
}
