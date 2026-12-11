package fr.free.nrw.commons.explore.recentsearches

import androidx.sqlite.db.SupportSQLiteDatabase
import com.nhaarman.mockitokotlin2.inOrder
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.explore.recentsearches.RecentSearchesTable.CREATE_TABLE_STATEMENT
import fr.free.nrw.commons.explore.recentsearches.RecentSearchesTable.DROP_TABLE_STATEMENT
import fr.free.nrw.commons.explore.recentsearches.RecentSearchesTable.onCreate
import fr.free.nrw.commons.explore.recentsearches.RecentSearchesTable.onDelete
import fr.free.nrw.commons.explore.recentsearches.RecentSearchesTable.onUpdate
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verifyNoInteractions
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class RecentSearchesDaoTest {
    private val database: SupportSQLiteDatabase = mock()

    /**
     * Unit Test for creating a table for recent Searches
     */
    @Test
    fun createTable() {
        onCreate(database)
        verify(database).execSQL(CREATE_TABLE_STATEMENT)
    }

    /**
     * Unit Test for deleting table for recent Searches
     */
    @Test
    fun deleteTable() {
        onDelete(database)
        inOrder(database) {
            verify(database).execSQL(DROP_TABLE_STATEMENT)
            verify(database).execSQL(CREATE_TABLE_STATEMENT)
        }
    }

    /**
     * Unit Test for migrating from database version 1 to 2 for recent Searches Table
     */
    @Test
    fun migrateTableVersionFrom_v1_to_v2() {
        onUpdate(database, 1, 2)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    /**
     * Unit Test for migrating from database version 2 to 3 for recent Searches Table
     */
    @Test
    fun migrateTableVersionFrom_v2_to_v3() {
        onUpdate(database, 2, 3)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    /**
     * Unit Test for migrating from database version 3 to 4 for recent Searches Table
     */
    @Test
    fun migrateTableVersionFrom_v3_to_v4() {
        onUpdate(database, 3, 4)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    /**
     * Unit Test for migrating from database version 4 to 5 for recent Searches Table
     */
    @Test
    fun migrateTableVersionFrom_v4_to_v5() {
        onUpdate(database, 4, 5)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    /**
     * Unit Test for migrating from database version 5 to 6 for recent Searches Table
     */
    @Test
    fun migrateTableVersionFrom_v5_to_v6() {
        onUpdate(database, 5, 6)
        // Table didnt exist before v7
        verifyNoInteractions(database)
    }

    /**
     * Unit Test for migrating from database version 6 to 7 for recent Searches Table
     */
    @Test
    fun migrateTableVersionFrom_v6_to_v7() {
        onUpdate(database, 6, 7)
        verify(database).execSQL(CREATE_TABLE_STATEMENT)
    }

    /**
     * Unit Test for migrating from database version 7 to 8 for recent Searches Table
     */
    @Test
    fun migrateTableVersionFrom_v7_to_v8() {
        onUpdate(database, 7, 8)
        // Table didnt change in version 8
        verifyNoInteractions(database)
    }
}
