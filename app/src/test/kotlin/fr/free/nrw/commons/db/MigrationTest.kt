package fr.free.nrw.commons.db

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.data.DBOpenHelper
import fr.free.nrw.commons.di.MIGRATION_21_22
import fr.free.nrw.commons.di.MIGRATION_22_23
import fr.free.nrw.commons.di.MIGRATION_23_24
import fr.free.nrw.commons.di.MIGRATION_24_25
import fr.free.nrw.commons.di.MIGRATION_25_26
import fr.free.nrw.commons.di.MIGRATION_26_27
import fr.free.nrw.commons.di.MIGRATION_27_28
import fr.free.nrw.commons.di.MIGRATION_28_29
import fr.free.nrw.commons.di.MIGRATION_29_30
import fr.free.nrw.commons.di.MIGRATION_30_31
import fr.free.nrw.commons.di.copyLegacyBookmarkLocations
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ROOM_DB = "commons_room.db"
private const val LEGACY_DB = "commons.db"

/** Every migration from version 21 up to the current schema. */
private val ALL_MIGRATIONS =
    arrayOf(
        MIGRATION_21_22,
        MIGRATION_22_23,
        MIGRATION_23_24,
        MIGRATION_24_25,
        MIGRATION_25_26,
        MIGRATION_26_27,
        MIGRATION_27_28,
        MIGRATION_28_29,
        MIGRATION_29_30,
        MIGRATION_30_31,
    )

/**
 * The version [AppDatabase] currently declares.
 */
private fun latestVersion(context: Context): Int {
    val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    try {
        return database.openHelper.readableDatabase.version
    } finally {
        database.close()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase::class.java,
        )

    @Test
    fun testMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // legacy "commons.db", mock old data.
        val legacyOpenHelper = DBOpenHelper(context, null)
        val legacyDb = legacyOpenHelper.writableDatabase
        legacyDb.execSQL(
            "INSERT INTO categories (name, description, thumbnail, " +
                "last_used, times_used) VALUES ('Nature', 'desc', 'thumb', 0, 1)",
        )
        legacyDb.execSQL("INSERT INTO bookmarks (media_name, media_creator) VALUES ('media1', 'creator1')")
        legacyDb.execSQL(
            "INSERT INTO bookmarksItems (item_name, item_description, item_image_url, " +
                "item_instance_of, item_name_categories, item_description_categories, " +
                "item_thumbnail_categories, item_is_selected, item_id) VALUES " +
                "('item1', 'desc', 'url', 'inst', 'cat', 'cdesc', 'cthumb', 1, 'id1')",
        )
        legacyDb.execSQL("INSERT INTO recent_searches (name, last_used) VALUES ('search1', 123)")
        legacyDb.execSQL("INSERT INTO recent_languages (language_name, language_code) VALUES ('English', 'en')")
        legacyDb.close()

        // build "commons_room.db" as it was at version 21, then migrate it.
        helper.createDatabase(ROOM_DB, 21).close()
        val migratedDb =
            helper.runMigrationsAndValidate(ROOM_DB, latestVersion(context), true, *ALL_MIGRATIONS)

        // tests
        try {
            // categories
            var cursor: Cursor = migratedDb.query("SELECT * FROM categories")
            Assert.assertTrue("category migrated", cursor.moveToFirst())
            Assert.assertEquals("Nature", cursor.getString(cursor.getColumnIndex("name")))
            cursor.close()

            // bookmarks
            cursor = migratedDb.query("SELECT * FROM bookmarks")
            Assert.assertTrue("bookmark migrated", cursor.moveToFirst())
            Assert.assertEquals("media1", cursor.getString(cursor.getColumnIndex("media_name")))
            cursor.close()

            // bookmark items
            cursor = migratedDb.query("SELECT * FROM bookmarksItems")
            Assert.assertTrue("bookmarkItems migrated", cursor.moveToFirst())
            Assert.assertEquals("item1", cursor.getString(cursor.getColumnIndex("item_name")))
            cursor.close()

            // recent searches
            cursor = migratedDb.query("SELECT * FROM recent_searches")
            Assert.assertTrue("recent_searches migrated", cursor.moveToFirst())
            Assert.assertEquals("search1", cursor.getString(cursor.getColumnIndex("name")))
            cursor.close()

            // recent languages
            cursor = migratedDb.query("SELECT * FROM recent_languages")
            Assert.assertTrue("recent_languages migrated", cursor.moveToFirst())
            Assert.assertEquals("en", cursor.getString(cursor.getColumnIndex("language_code")))
            cursor.close()
        } finally {
            migratedDb.close()
            context.deleteDatabase(LEGACY_DB)
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testContributionsSurviveMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val oldDb = helper.createDatabase(ROOM_DB, 21)
        oldDb.execSQL(
            """
            INSERT INTO contribution (
                pageId, state, transferred, depictedItems, dataLength, hasInvalidLocation, retries,
                mimeType, media_pageId, media_filename, media_captions, media_descriptions,
                media_depictionIds, media_creatorIds, media_categoriesHiddenStatus
            ) VALUES
                (
                    '9000029', 1, 0, '[]', 0, 0, 0,
                    'application/ogg', '9000029', 'File:Big Buck Bunny medium.ogv',
                    '{}', '{}', '[]', '[]', '{}'
                ),
                (
                    '6428847', 1, 0, '[]', 0, 0, 0,
                    NULL, '6428847', 'File:Example.jpg',
                    '{}', '{}', '[]', '[]', '{}'
                )
            """.trimIndent(),
        )
        oldDb.close()

        val migratedDb =
            helper.runMigrationsAndValidate(ROOM_DB, latestVersion(context), true, *ALL_MIGRATIONS)

        try {
            var cursor: Cursor =
                migratedDb.query("SELECT * FROM contribution WHERE pageId = '9000029'")
            // Asserts a row came back, and moves the cursor onto it for the reads below.
            Assert.assertTrue("contribution migrated", cursor.moveToFirst())
            Assert.assertEquals(
                "File:Big Buck Bunny medium.ogv",
                cursor.getString(cursor.getColumnIndex("media_filename")),
            )
            // application/ogg with a .ogv name, so the extension fallback decides.
            Assert.assertEquals("VIDEO", cursor.getString(cursor.getColumnIndex("media_mediaType")))
            cursor.close()

            // Nothing to classify a row with no mime type, so it keeps the default.
            cursor = migratedDb.query("SELECT * FROM contribution WHERE pageId = '6428847'")
            Assert.assertTrue("contribution migrated", cursor.moveToFirst())
            Assert.assertEquals(
                "OTHER",
                cursor.getString(cursor.getColumnIndex("media_mediaType")),
            )
            cursor.close()
        } finally {
            migratedDb.close()
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testQueuedUploadSurvivesRetryWaitMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val oldDb = helper.createDatabase(ROOM_DB, 25)
        oldDb.execSQL(
            """
            INSERT INTO contribution (
                pageId, state, transferred, depictedItems, dataLength, hasInvalidLocation, retries,
                media_pageId, media_filename, media_captions, media_descriptions,
                media_depictionIds, media_creatorIds, media_categoriesHiddenStatus, media_mediaType
            ) VALUES (
                '6428847', 2, 0, '[]', 0, 0, 3,
                '6428847', 'File:Example.jpg', '{}', '{}', '[]', '[]', '{}', 'IMAGE'
            )
            """.trimIndent(),
        )
        oldDb.close()

        val migratedDb = helper.runMigrationsAndValidate(ROOM_DB, 26, true, MIGRATION_25_26)

        try {
            val cursor = migratedDb.query("SELECT * FROM contribution WHERE pageId = '6428847'")
            Assert.assertTrue("queued upload kept", cursor.moveToFirst())
            Assert.assertEquals(3, cursor.getInt(cursor.getColumnIndex("retries")))
            // An upload from before this version can be retried right away
            Assert.assertTrue(cursor.isNull(cursor.getColumnIndex("retryNotBefore")))
            cursor.close()
        } finally {
            migratedDb.close()
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testLocationOfCreationColumnAddedByMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val oldDb = helper.createDatabase(ROOM_DB, 26)
        oldDb.execSQL(
            """
            INSERT INTO contribution (
                pageId, state, transferred, depictedItems, dataLength, hasInvalidLocation, retries,
                mimeType, media_pageId, media_filename, media_captions, media_descriptions,
                media_depictionIds, media_creatorIds, media_categoriesHiddenStatus,
                media_mimeType, media_mediaType, uploadedFilename, retryNotBefore
            ) VALUES (
                '1', 1, 0, '[]', 0, 0, 0,
                'image/jpeg', '1', 'File:Example.jpg',
                '{}', '{}', '[]', '[]', '{}',
                'image/jpeg', 'BITMAP', 'Example.jpg', 1234
            )
            """.trimIndent(),
        )
        oldDb.close()

        val migratedDb =
            helper.runMigrationsAndValidate(
                ROOM_DB,
                latestVersion(context),
                true,
                MIGRATION_26_27,
                MIGRATION_27_28,
                MIGRATION_28_29,
                MIGRATION_29_30,
                MIGRATION_30_31,
            )

        try {
            migratedDb
                .query("SELECT locationOfCreation, uploadedFilename, retryNotBefore FROM contribution")
                .use {
                    Assert.assertTrue("contribution survived migration", it.moveToFirst())
                    Assert.assertTrue("existing rows have no location", it.isNull(0))
                    Assert.assertEquals("published filename is retained for retries", "Example.jpg", it.getString(1))
                    Assert.assertEquals("retry deadline is retained", 1234L, it.getLong(2))
                }
        } finally {
            migratedDb.close()
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testLocationPreservedFromEarlierPrBuild() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oldDb = helper.createDatabase(ROOM_DB, 24)
        oldDb.execSQL("ALTER TABLE contribution ADD COLUMN locationOfCreation TEXT")
        oldDb.execSQL(
            """
            INSERT INTO contribution (
                pageId, state, transferred, depictedItems, dataLength, hasInvalidLocation, retries,
                media_pageId, media_captions, media_descriptions, media_depictionIds,
                media_creatorIds, media_categoriesHiddenStatus, media_mediaType, locationOfCreation
            ) VALUES (
                '1', 1, 0, '[]', 0, 0, 0,
                '1', '{}', '{}', '[]', '[]', '{}', 'BITMAP', '{"id":"Q12439"}'
            )
            """.trimIndent(),
        )
        oldDb.version = 25
        oldDb.close()

        val migratedDb =
            helper.runMigrationsAndValidate(
                ROOM_DB,
                latestVersion(context),
                true,
                MIGRATION_25_26,
                MIGRATION_26_27,
                MIGRATION_27_28,
                MIGRATION_28_29,
                MIGRATION_29_30,
                MIGRATION_30_31,
            )
        migratedDb.use { db ->
            db.query("SELECT locationOfCreation, uploadedFilename FROM contribution WHERE pageId = '1'").use {
                Assert.assertTrue("contribution survived migration", it.moveToFirst())
                Assert.assertEquals("""{"id":"Q12439"}""", it.getString(0))
                Assert.assertTrue("published filename was unavailable in the earlier build", it.isNull(1))
            }
        }
        context.deleteDatabase(ROOM_DB)
    }

    @Test
    fun testLocationAndPublishedFilenamePreservedFromVersion26Preview() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oldDb = helper.createDatabase(ROOM_DB, 25)
        oldDb.execSQL("ALTER TABLE contribution ADD COLUMN locationOfCreation TEXT")
        oldDb.execSQL(
            """
            INSERT INTO contribution (
                pageId, state, transferred, depictedItems, dataLength, hasInvalidLocation, retries,
                media_pageId, media_captions, media_descriptions, media_depictionIds,
                media_creatorIds, media_categoriesHiddenStatus, media_mediaType,
                locationOfCreation, uploadedFilename
            ) VALUES (
                '1', 1, 0, '[]', 0, 0, 0,
                '1', '{}', '{}', '[]', '[]', '{}', 'BITMAP', '{"id":"Q12439"}', 'Example.jpg'
            )
            """.trimIndent(),
        )
        oldDb.version = 26
        oldDb.close()

        helper
            .runMigrationsAndValidate(
                ROOM_DB,
                latestVersion(context),
                true,
                MIGRATION_26_27,
                MIGRATION_27_28,
                MIGRATION_28_29,
                MIGRATION_29_30,
                MIGRATION_30_31,
            ).use { db ->
                db
                    .query("SELECT locationOfCreation, uploadedFilename, retryNotBefore FROM contribution")
                    .use {
                        Assert.assertTrue("contribution survived migration", it.moveToFirst())
                        Assert.assertEquals("""{"id":"Q12439"}""", it.getString(0))
                        Assert.assertEquals("Example.jpg", it.getString(1))
                        Assert.assertTrue("preview uploads can be retried right away", it.isNull(2))
                    }
            }
        context.deleteDatabase(ROOM_DB)
    }

    @Test
    fun testPendingWikidataItemColumnAddedByMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val oldDb = helper.createDatabase(ROOM_DB, 27)
        oldDb.execSQL(
            """
            INSERT INTO contribution (
                pageId, state, transferred, depictedItems, dataLength, hasInvalidLocation, retries,
                mimeType, media_pageId, media_filename, media_captions, media_descriptions,
                media_depictionIds, media_creatorIds, media_categoriesHiddenStatus,
                media_mimeType, media_mediaType, uploadedFilename, retryNotBefore
            ) VALUES (
                '42', 6, 0, '[]', 0, 0, 0,
                'image/jpeg', '42', 'File:Orb.jpg',
                '{}', '{}', '[]', '[]', '{}',
                'image/jpeg', 'BITMAP', 'Orb.jpg', 9999
            )
            """.trimIndent(),
        )
        oldDb.close()

        helper
            .runMigrationsAndValidate(
                ROOM_DB,
                latestVersion(context),
                true,
                MIGRATION_27_28,
                MIGRATION_28_29,
                MIGRATION_29_30,
                MIGRATION_30_31,
            ).use { db ->
                db
                    .query("SELECT pendingWikidataItem, uploadedFilename, retryNotBefore FROM contribution")
                    .use {
                        Assert.assertTrue("contribution survived migration", it.moveToFirst())
                        Assert.assertTrue("existing rows have no pending item", it.isNull(0))
                        Assert.assertEquals("Orb.jpg", it.getString(1))
                        Assert.assertEquals(9999L, it.getLong(2))
                    }
            }
        context.deleteDatabase(ROOM_DB)
    }

    @Test
    fun testMigrationPreservesLocationBookmarksWithAndWithoutWikidataIds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        helper.createDatabase(ROOM_DB, 27).use { db ->
            val locations =
                listOf(
                    "St Mary's Church" to "https://www.wikidata.org/wiki/Q7594355",
                    "Translated church name" to "http://www.wikidata.org/entity/Q7594355",
                    "Legacy place" to "",
                )
            for ((name, link) in locations) {
                db.execSQL(
                    """
                    INSERT INTO bookmarks_locations (
                        location_name, location_language, location_description, location_lat, location_long,
                        location_category, location_label_text, location_label_icon, location_image_url,
                        location_wikipedia_link, location_wikidata_link, location_commons_link, location_pic, location_exists
                    ) VALUES (?, 'en', 'description', 51.5, -0.1, 'category', 'label', NULL, '', '', ?, '', '', 1)
                    """.trimIndent(),
                    arrayOf(name, link),
                )
            }
        }

        try {
            helper.runMigrationsAndValidate(ROOM_DB, 28, true, MIGRATION_27_28).use { db ->
                db
                    .query(
                        "SELECT location_key, location_name, location_description, location_lat " +
                            "FROM bookmarks_locations ORDER BY location_key",
                    ).use { cursor ->
                        Assert.assertEquals(2, cursor.count)
                        Assert.assertTrue(cursor.moveToFirst())
                        Assert.assertEquals("Q7594355", cursor.getString(0))
                        Assert.assertEquals("St Mary's Church", cursor.getString(1))
                        Assert.assertEquals("description", cursor.getString(2))
                        Assert.assertEquals(51.5, cursor.getDouble(3), 0.0)
                        Assert.assertTrue(cursor.moveToNext())
                        Assert.assertEquals("legacy:Legacy place:51.5:-0.1", cursor.getString(0))
                        Assert.assertEquals("Legacy place", cursor.getString(1))
                    }
            }
        } finally {
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testMissingBookmarksCategoriesTableIsCreatedByMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // An install upgraded from before the table was added to the schema never got it.
        helper.createDatabase(ROOM_DB, 29).use { it.execSQL("DROP TABLE bookmarks_categories") }

        try {
            helper.runMigrationsAndValidate(ROOM_DB, 30, true, MIGRATION_29_30).use { db ->
                db.execSQL("INSERT INTO bookmarks_categories (categoryName) VALUES ('Nature')")
                db.query("SELECT categoryName FROM bookmarks_categories").use {
                    Assert.assertTrue("table exists after migration", it.moveToFirst())
                    Assert.assertEquals("Nature", it.getString(0))
                }
            }
        } finally {
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testExistingBookmarkedCategoriesSurviveMigration() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        helper.createDatabase(ROOM_DB, 29).use {
            it.execSQL("INSERT INTO bookmarks_categories (categoryName) VALUES ('Nature')")
        }

        try {
            helper.runMigrationsAndValidate(ROOM_DB, 30, true, MIGRATION_29_30).use { db ->
                db.query("SELECT categoryName FROM bookmarks_categories").use {
                    Assert.assertEquals(1, it.count)
                    Assert.assertTrue(it.moveToFirst())
                    Assert.assertEquals("Nature", it.getString(0))
                }
            }
        } finally {
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testMigration30To31AddsStreetAddressColumn() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        helper.createDatabase(ROOM_DB, 30).close()

        try {
            helper.runMigrationsAndValidate(ROOM_DB, 31, true, MIGRATION_30_31).use { db ->
                db.execSQL(
                    "INSERT INTO place (entityID, cachedAt, isMonument, streetAddress) " +
                        "VALUES ('Q42', 0, 0, 'Baker Street 221B')",
                )
                db.query("SELECT streetAddress FROM place WHERE entityID = 'Q42'").use {
                    Assert.assertTrue(it.moveToFirst())
                    Assert.assertEquals("Baker Street 221B", it.getString(0))
                }
            }
        } finally {
            context.deleteDatabase(ROOM_DB)
        }
    }

    @Test
    fun testLegacyBookmarkLocationsAreCopiedWithEmptyStringsForNulls() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oldDb = SQLiteDatabase.create(null)
        oldDb.execSQL(
            "CREATE TABLE bookmarksLocations (location_name TEXT, location_language TEXT, " +
                "location_description TEXT, location_lat REAL, location_long REAL, " +
                "location_category TEXT, location_label_text TEXT, location_label_icon INTEGER, " +
                "location_image_url TEXT, location_wikipedia_link TEXT, location_wikidata_link TEXT, " +
                "location_commons_link TEXT, location_pic TEXT, location_exists INTEGER)",
        )
        oldDb.execSQL(
            "INSERT INTO bookmarksLocations VALUES ('Colosseum', 'en', 'amphitheatre', 41.89, 12.49, " +
                "'monument', 'Monument', 7, NULL, NULL, 'https://www.wikidata.org/wiki/Q10285', " +
                "NULL, NULL, 1)",
        )
        val roomDb = helper.createDatabase(ROOM_DB, 21)

        try {
            copyLegacyBookmarkLocations(oldDb, roomDb)

            val cursor = roomDb.query("SELECT * FROM bookmarks_locations")
            Assert.assertTrue("bookmark location copied", cursor.moveToFirst())
            Assert.assertEquals("Colosseum", cursor.getString(cursor.getColumnIndex("location_name")))
            Assert.assertEquals("monument", cursor.getString(cursor.getColumnIndex("location_category")))
            Assert.assertEquals(7, cursor.getInt(cursor.getColumnIndex("location_label_icon")))
            Assert.assertEquals(41.89, cursor.getDouble(cursor.getColumnIndex("location_lat")), 0.0)
            Assert.assertEquals(12.49, cursor.getDouble(cursor.getColumnIndex("location_long")), 0.0)
            Assert.assertEquals("", cursor.getString(cursor.getColumnIndex("location_image_url")))
            Assert.assertEquals("", cursor.getString(cursor.getColumnIndex("location_wikipedia_link")))
            Assert.assertEquals(
                "https://www.wikidata.org/wiki/Q10285",
                cursor.getString(cursor.getColumnIndex("location_wikidata_link")),
            )
            Assert.assertEquals("", cursor.getString(cursor.getColumnIndex("location_commons_link")))
            Assert.assertEquals("", cursor.getString(cursor.getColumnIndex("location_pic")))
            Assert.assertEquals(1, cursor.getInt(cursor.getColumnIndex("location_exists")))
            Assert.assertFalse("only one row", cursor.moveToNext())
            cursor.close()
        } finally {
            roomDb.close()
            oldDb.close()
            context.deleteDatabase(ROOM_DB)
        }
    }
}
