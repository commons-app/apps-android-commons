package fr.free.nrw.commons.settings.sync

import android.content.Context
import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.actions.PageEditClient
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.bookmarks.category.BookmarkCategoriesDao
import fr.free.nrw.commons.bookmarks.items.BookmarkItemsDao
import fr.free.nrw.commons.bookmarks.locations.BookmarkLocationsDao
import fr.free.nrw.commons.bookmarks.locations.BookmarksLocations
import fr.free.nrw.commons.bookmarks.pictures.BookmarkPicturesDao
import fr.free.nrw.commons.category.CategoryItem
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations

class UserSettingsSyncManagerTest {
    @Mock
    private lateinit var context: Context

    @Mock
    private lateinit var sessionManager: SessionManager

    @Mock
    private lateinit var pageEditClient: PageEditClient

    @Mock
    private lateinit var defaultKvStore: JsonKvStore

    @Mock
    private lateinit var bookmarkLocationsDao: BookmarkLocationsDao

    @Mock
    private lateinit var bookmarkCategoriesDao: BookmarkCategoriesDao

    @Mock
    private lateinit var bookmarkItemsDao: BookmarkItemsDao

    @Mock
    private lateinit var bookmarkPicturesDao: BookmarkPicturesDao

    @Mock
    private lateinit var pictureChecksumsBackup: PictureChecksumsBackup

    private val gson = Gson()

    private lateinit var userSettingsSyncManager: UserSettingsSyncManager

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }

        val dataSources =
            SyncDataSources(
                bookmarkLocationsDao,
                bookmarkCategoriesDao,
                bookmarkItemsDao,
                bookmarkPicturesDao,
                pictureChecksumsBackup,
            )

        userSettingsSyncManager =
            UserSettingsSyncManager(
                context,
                sessionManager,
                pageEditClient,
                defaultKvStore,
                dataSources,
                gson,
            )
        runBlocking {
            whenever(pictureChecksumsBackup.collect(any())).thenReturn(PictureChecksumsData())
        }
    }

    @Test
    fun backupToUserPage_userNotLoggedIn_returnsError() {
        whenever(sessionManager.isUserLoggedIn).thenReturn(false)
        whenever(sessionManager.userName).thenReturn(null)

        userSettingsSyncManager
            .backupToUserPage()
            .test()
            .assertError(IllegalStateException::class.java)
    }

    @Test
    fun backupToUserPage_success() {
        whenever(sessionManager.isUserLoggedIn).thenReturn(true)
        whenever(sessionManager.userName).thenReturn("TestUser")
        whenever(defaultKvStore.all).thenReturn(mapOf("appThemePref" to "1"))
        kotlinx.coroutines.runBlocking {
            whenever(bookmarkLocationsDao.getAllBookmarksLocations()).thenReturn(emptyList())
        }
        whenever(bookmarkCategoriesDao.getAllCategories()).thenReturn(flowOf(emptyList()))
        whenever(bookmarkItemsDao.getAllBookmarksItems()).thenReturn(emptyList())
        whenever(bookmarkPicturesDao.getAllBookmarks()).thenReturn(emptyList())
        whenever(pageEditClient.edit(eq("User:TestUser/commons-android-app.json"), any(), any()))
            .thenReturn(Observable.just(true))

        userSettingsSyncManager
            .backupToUserPage()
            .test()
            .assertValue(true)
    }

    @Test
    fun restoreFromUserPage_noBackupFound_returnsError() {
        whenever(sessionManager.isUserLoggedIn).thenReturn(true)
        whenever(sessionManager.userName).thenReturn("TestUser")
        whenever(context.getString(any())).thenReturn("No settings backup found on user page.")
        whenever(pageEditClient.getCurrentWikiText("User:TestUser/commons-android-app.json"))
            .thenReturn(Single.just(""))

        userSettingsSyncManager
            .restoreFromUserPage()
            .test()
            .assertError(IllegalStateException::class.java)
    }

    @Test
    fun restoreFromUserPage_success() {
        whenever(sessionManager.isUserLoggedIn).thenReturn(true)
        whenever(sessionManager.userName).thenReturn("TestUser")

        val sampleData =
            UserSettingsData(
                preferences = mapOf("appThemePref" to PreferenceValueDto(PrefType.STRING, "1")),
                bookmarks = BookmarksData(),
            )
        val jsonString = gson.toJson(sampleData)

        whenever(pageEditClient.getCurrentWikiText("User:TestUser/commons-android-app.json"))
            .thenReturn(Single.just(jsonString))

        userSettingsSyncManager
            .restoreFromUserPage()
            .test()
            .assertValue(true)
    }

    @Test
    fun restoreFromUserPage_locationsWithSameName_restoreIndependently() =
        runBlocking {
            val pageTitle = "User:TestUser/commons-android-app.json"
            val locations =
                listOf(
                    BookmarkLocationDto(
                        name = "St Mary's Church",
                        wikidataLink = "https://www.wikidata.org/wiki/Q7594355",
                        lat = 51.538413,
                        long = -0.101794,
                    ),
                    BookmarkLocationDto(
                        name = "St Mary's Church",
                        wikidataLink = "http://www.wikidata.org/entity/Q7590184",
                        lat = 51.501414,
                        long = -0.053939,
                    ),
                    BookmarkLocationDto(name = "Legacy place", lat = 51.5, long = -0.1),
                )
            val backup = gson.toJson(UserSettingsData(bookmarks = BookmarksData(locations = locations)))
            whenever(sessionManager.isUserLoggedIn).thenReturn(true)
            whenever(sessionManager.userName).thenReturn("TestUser")
            whenever(pageEditClient.getCurrentWikiText(pageTitle)).thenReturn(Single.just(backup))
            whenever(bookmarkLocationsDao.findBookmarkLocation(any())).thenReturn(false)

            userSettingsSyncManager.restoreFromUserPage().test().assertResult(true)

            val restored = argumentCaptor<BookmarksLocations>()
            verify(bookmarkLocationsDao, times(3)).addBookmarkLocation(restored.capture())
            assertEquals(
                listOf("Q7594355", "Q7590184", "legacy:Legacy place:51.5:-0.1"),
                restored.allValues.map { it.locationKey },
            )
            assertEquals(locations.map { it.name }, restored.allValues.map { it.locationName })
        }

    @Test
    fun backupAndRestore_bookmarkWithCommonsCategories_preservesCategoryMetadata() {
        val pageTitle = "User:TestUser/commons-android-app.json"
        val bookmark =
            DepictedItem(
                name = "Bridge fixture",
                description = null,
                imageUrl = null,
                instanceOfs = emptyList(),
                commonsCategories =
                    listOf(
                        CategoryItem("Stone bridges", "Bridges made of stone", "https://example.org/bridge.jpg", false),
                        CategoryItem("Arch bridges", null, null, false),
                    ),
                isSelected = false,
                id = "Q123",
            )

        whenever(sessionManager.isUserLoggedIn).thenReturn(true)
        whenever(sessionManager.userName).thenReturn("TestUser")
        whenever(defaultKvStore.all).thenReturn(emptyMap<String, Any?>())
        runBlocking {
            whenever(bookmarkLocationsDao.getAllBookmarksLocations()).thenReturn(emptyList())
        }
        whenever(bookmarkCategoriesDao.getAllCategories()).thenReturn(flowOf(emptyList()))
        whenever(bookmarkItemsDao.getAllBookmarksItems()).thenReturn(listOf(bookmark))
        whenever(bookmarkPicturesDao.getAllBookmarks()).thenReturn(emptyList())
        whenever(pageEditClient.edit(eq(pageTitle), any(), any()))
            .thenReturn(Observable.just(true))

        userSettingsSyncManager.backupToUserPage().test().assertResult(true)

        val backupJson = argumentCaptor<String>()
        verify(pageEditClient).edit(eq(pageTitle), backupJson.capture(), any())

        whenever(pageEditClient.getCurrentWikiText(pageTitle))
            .thenReturn(Single.just(backupJson.firstValue))
        whenever(bookmarkItemsDao.findBookmarkItem(bookmark.id)).thenReturn(false)

        userSettingsSyncManager.restoreFromUserPage().test().assertResult(true)

        val restoredBookmark = argumentCaptor<DepictedItem>()
        verify(bookmarkItemsDao).updateBookmarkItem(restoredBookmark.capture())
        assertEquals(bookmark.id, restoredBookmark.firstValue.id)
        assertEquals(
            bookmark.commonsCategories.map { Triple(it.name, it.description, it.thumbnail) },
            restoredBookmark.firstValue.commonsCategories.map { Triple(it.name, it.description, it.thumbnail) },
        )
    }

    @Test
    fun restoreFromUserPage_legacyBookmarkWithoutCommonsCategories_restoresBookmark() {
        val pageTitle = "User:TestUser/commons-android-app.json"
        val legacyBackup =
            """
            {
              "schemaVersion": 1,
              "preferences": {},
              "bookmarks": {
                "locations": [],
                "categories": [],
                "items": [
                  {
                    "id": "Q123",
                    "name": "Bridge fixture",
                    "instanceOfs": [],
                    "isSelected": false
                  }
                ],
                "pictures": []
              }
            }
            """.trimIndent()

        whenever(sessionManager.isUserLoggedIn).thenReturn(true)
        whenever(sessionManager.userName).thenReturn("TestUser")
        whenever(pageEditClient.getCurrentWikiText(pageTitle)).thenReturn(Single.just(legacyBackup))
        whenever(bookmarkItemsDao.findBookmarkItem("Q123")).thenReturn(false)

        userSettingsSyncManager.restoreFromUserPage().test().assertResult(true)

        val restoredBookmark = argumentCaptor<DepictedItem>()
        verify(bookmarkItemsDao).updateBookmarkItem(restoredBookmark.capture())
        assertEquals("Q123", restoredBookmark.firstValue.id)
        assertTrue(restoredBookmark.firstValue.commonsCategories.isEmpty())
    }

    @Test
    fun backupAndRestore_includesPictureChecksums() {
        val pageTitle = "User:TestUser/commons-android-app.json"
        val checksums = PictureChecksumsData(notForUpload = listOf("aaa"), uploaded = listOf("bbb:ccc"))
        whenever(sessionManager.isUserLoggedIn).thenReturn(true)
        whenever(sessionManager.userName).thenReturn("TestUser")
        whenever(defaultKvStore.all).thenReturn(emptyMap<String, Any?>())
        runBlocking {
            whenever(bookmarkLocationsDao.getAllBookmarksLocations()).thenReturn(emptyList())
            whenever(pictureChecksumsBackup.collect(any())).thenReturn(checksums)
        }
        whenever(bookmarkCategoriesDao.getAllCategories()).thenReturn(flowOf(emptyList()))
        whenever(bookmarkItemsDao.getAllBookmarksItems()).thenReturn(emptyList())
        whenever(bookmarkPicturesDao.getAllBookmarks()).thenReturn(emptyList())
        whenever(pageEditClient.edit(eq(pageTitle), any(), any()))
            .thenReturn(Observable.just(true))

        userSettingsSyncManager.backupToUserPage().test().assertResult(true)

        val backupJson = argumentCaptor<String>()
        verify(pageEditClient).edit(eq(pageTitle), backupJson.capture(), any())
        whenever(pageEditClient.getCurrentWikiText(pageTitle))
            .thenReturn(Single.just(backupJson.firstValue))

        userSettingsSyncManager.restoreFromUserPage().test().assertResult(true)

        runBlocking { verify(pictureChecksumsBackup).restore(checksums) }
    }

    @Test
    fun restoreFromUserPage_backupWithoutPictureChecksums_restoresNone() {
        whenever(sessionManager.isUserLoggedIn).thenReturn(true)
        whenever(sessionManager.userName).thenReturn("TestUser")
        whenever(pageEditClient.getCurrentWikiText("User:TestUser/commons-android-app.json"))
            .thenReturn(Single.just("""{"schemaVersion":1,"preferences":{}}"""))

        userSettingsSyncManager.restoreFromUserPage().test().assertResult(true)

        runBlocking { verify(pictureChecksumsBackup).restore(PictureChecksumsData()) }
    }
}
