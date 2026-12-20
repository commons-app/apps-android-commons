package fr.free.nrw.commons.bookmarks.locations

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.db.AppDatabase
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.Sitelinks
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class BookMarkLocationDaoTest {
    private lateinit var bookmarkLocationsDao: BookmarkLocationsDao

    private lateinit var database: AppDatabase

    private lateinit var examplePlaceBookmark: Place
    private lateinit var exampleLabel: Label
    private lateinit var exampleUri: Uri
    private lateinit var exampleLocation: LatLng
    private lateinit var builder: Sitelinks.Builder

    @Before
    fun setUp() {
        exampleLabel = Label.FOREST
        exampleUri = Uri.parse("wikimedia/uri")
        exampleLocation = LatLng(40.0, 51.4, 1f)

        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()

        bookmarkLocationsDao = database.bookmarkLocationsDao()

        builder =
            Sitelinks.Builder().apply {
                setWikipediaLink("wikipediaLink")
                setWikidataLink("https://www.wikidata.org/wiki/Q7594355")
                setCommonsLink("commonsLink")
            }

        examplePlaceBookmark =
            Place(
                "en",
                "placeName",
                exampleLabel,
                "placeDescription",
                exampleLocation,
                "placeCategory",
                builder.build(),
                "picName",
                false,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun testForAddAndGetAllBookmarkLocations() =
        runBlocking {
            bookmarkLocationsDao.addBookmarkLocation(examplePlaceBookmark.toBookmarksLocations())

            val bookmarks = bookmarkLocationsDao.getAllBookmarksLocations()

            assertEquals(1, bookmarks.size)
            val retrievedBookmark = bookmarks.first()
            assertEquals(examplePlaceBookmark.name, retrievedBookmark.locationName)
            assertEquals(examplePlaceBookmark.language, retrievedBookmark.locationLanguage)
        }

    @Test
    fun testFindBookmarkByKeyForTrue() =
        runBlocking {
            bookmarkLocationsDao.addBookmarkLocation(examplePlaceBookmark.toBookmarksLocations())

            val exists = bookmarkLocationsDao.findBookmarkLocation("Q7594355")
            assertTrue(exists)
        }

    @Test
    fun testFindBookmarkByKeyForFalse() =
        runBlocking {
            bookmarkLocationsDao.addBookmarkLocation(examplePlaceBookmark.toBookmarksLocations())

            val exists = bookmarkLocationsDao.findBookmarkLocation("Q7590184")
            assertFalse(exists)
        }

    @Test
    fun testDeleteBookmark() =
        runBlocking {
            val bookmarkLocation = examplePlaceBookmark.toBookmarksLocations()
            bookmarkLocationsDao.addBookmarkLocation(bookmarkLocation)

            bookmarkLocationsDao.deleteBookmarkLocation(bookmarkLocation)

            val bookmarks = bookmarkLocationsDao.getAllBookmarksLocations()
            assertTrue(bookmarks.isEmpty())
        }

    @Test
    fun testUpdateBookmarkForTrue() =
        runBlocking {
            val exists = bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark)

            assertTrue(exists)
        }

    @Test
    fun testUpdateBookmarkForFalse() =
        runBlocking {
            val newBookmark = examplePlaceBookmark.toBookmarksLocations()
            bookmarkLocationsDao.addBookmarkLocation(newBookmark)

            val exists = bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark)
            assertFalse(exists)
        }

    @Test
    fun testGetAllBookmarksLocationsPlace() =
        runBlocking {
            val bookmarkLocation = examplePlaceBookmark.toBookmarksLocations()
            bookmarkLocationsDao.addBookmarkLocation(bookmarkLocation)

            val bookmarks = bookmarkLocationsDao.getAllBookmarksLocationsPlace()
            assertEquals(1, bookmarks.size)
            assertEquals(examplePlaceBookmark.name, bookmarks.first().name)
        }

    @Test
    fun testLocationsWithIdenticalNamesCanBeBookmarkedIndependently() =
        runBlocking {
            val first = examplePlaceBookmark
            val second =
                Place(
                    "en",
                    first.name,
                    exampleLabel,
                    "A different location",
                    LatLng(42.0, 52.0, 1f),
                    "placeCategory",
                    builder.setWikidataLink("http://www.wikidata.org/entity/Q7590184").build(),
                    "picName",
                    true,
                )

            assertTrue(bookmarkLocationsDao.updateBookmarkLocation(first))
            assertFalse(bookmarkLocationsDao.findBookmarkLocation(second.bookmarkKey()))
            assertTrue(bookmarkLocationsDao.updateBookmarkLocation(second))

            assertEquals(
                setOf("Q7594355", "Q7590184"),
                bookmarkLocationsDao.getAllBookmarksLocationsPlace().map { it.wikiDataEntityId }.toSet(),
            )

            assertFalse(bookmarkLocationsDao.updateBookmarkLocation(second))
            assertEquals("Q7594355", bookmarkLocationsDao.getAllBookmarksLocations().single().locationKey)
        }

    @Test
    fun testRenamedLocationKeepsItsBookmarkIdentity() =
        runBlocking {
            assertTrue(bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark))
            examplePlaceBookmark.name = "Translated place name"
            assertTrue(bookmarkLocationsDao.findBookmarkLocation(examplePlaceBookmark.bookmarkKey()))
            assertFalse(bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark))
            assertTrue(bookmarkLocationsDao.getAllBookmarksLocations().isEmpty())
        }

    @Test
    fun testLocationIdIsRetainedWhenWikidataLinkIsMissing() =
        runBlocking {
            examplePlaceBookmark.entityID = "Q7594355"
            examplePlaceBookmark.siteLinks = builder.setWikidataLink("").build()

            assertTrue(bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark))

            val bookmark = bookmarkLocationsDao.getAllBookmarksLocations().single()
            assertEquals("Q7594355", bookmark.locationKey)
            assertEquals("http://www.wikidata.org/entity/Q7594355", bookmark.locationWikidataLink)
            assertEquals("Q7594355", bookmark.toPlace().wikiDataEntityId)
        }

    @Test
    fun testLegacyLocationsWithSameNameUseCoordinatesForIdentity() =
        runBlocking {
            examplePlaceBookmark.siteLinks = builder.setWikidataLink("").build()
            assertTrue(bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark))
            val firstKey = examplePlaceBookmark.bookmarkKey()

            examplePlaceBookmark.location = LatLng(42.0, 52.0, 1f)
            assertFalse(bookmarkLocationsDao.findBookmarkLocation(examplePlaceBookmark.bookmarkKey()))
            assertTrue(bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark))
            assertEquals(2, bookmarkLocationsDao.getAllBookmarksLocations().size)

            assertFalse(bookmarkLocationsDao.updateBookmarkLocation(examplePlaceBookmark))
            assertEquals(firstKey, bookmarkLocationsDao.getAllBookmarksLocations().single().locationKey)
        }
}
