package fr.free.nrw.commons.di

import android.app.Activity
import android.content.ContentProviderClient
import android.content.ContentResolver
import android.content.Context
import android.database.CursorIndexOutOfBoundsException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.view.inputmethod.InputMethodManager
import androidx.annotation.VisibleForTesting
import androidx.collection.LruCache
import androidx.room.Room.databaseBuilder
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.Gson
import dagger.Module
import dagger.Provides
import fr.free.nrw.commons.BuildConfig
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.bookmarks.category.BookmarkCategoriesDao
import fr.free.nrw.commons.bookmarks.locations.BookmarkLocationsDao
import fr.free.nrw.commons.bookmarks.locations.bookmarkLocationKey
import fr.free.nrw.commons.contributions.ContributionDao
import fr.free.nrw.commons.customselector.database.NotForUploadStatusDao
import fr.free.nrw.commons.customselector.database.UploadedStatusDao
import fr.free.nrw.commons.customselector.ui.selector.ImageFileLoader
import fr.free.nrw.commons.data.DBOpenHelper
import fr.free.nrw.commons.db.AppDatabase
import fr.free.nrw.commons.di.CommonsApplicationModule.Companion.appContext
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.location.LocationServiceManager
import fr.free.nrw.commons.mediaTypeFrom
import fr.free.nrw.commons.nearby.PlaceDao
import fr.free.nrw.commons.review.ReviewDao
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.upload.UploadController
import fr.free.nrw.commons.upload.depicts.DepictsDao
import fr.free.nrw.commons.utils.ConfigUtils.isBetaFlavour
import fr.free.nrw.commons.utils.TimeProvider
import fr.free.nrw.commons.wikidata.WikidataEditListener
import fr.free.nrw.commons.wikidata.WikidataEditListenerImpl
import io.reactivex.Scheduler
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.util.Objects
import javax.inject.Named
import javax.inject.Singleton

/**
 * The Dependency Provider class for Commons Android.
 * Provides all sorts of ContentProviderClients used by the app
 * along with the Liscences, AccountUtility, UploadController, Logged User,
 * Location manager etc
 *
 * TooManyFunctions is suppressed: every member function is an independent Dagger @Provides
 * method for one app-wide dependency, so splitting the module would only add wiring.
 */
@Module
@Suppress("unused", "TooManyFunctions")
open class CommonsApplicationModule(
    private val applicationContext: Context,
) {
    init {
        appContext = applicationContext
    }

    @Provides
    fun providesImageFileLoader(context: Context): ImageFileLoader = ImageFileLoader(context)

    @Provides
    fun providesApplicationContext(): Context = applicationContext

    @Provides
    fun provideInputMethodManager(): InputMethodManager =
        applicationContext.getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager

    @Provides
    @Named("licenses")
    fun provideLicenses(context: Context): List<String> =
        listOf(
            context.getString(R.string.license_name_cc0),
            context.getString(R.string.license_name_cc_by),
            context.getString(R.string.license_name_cc_by_sa),
            context.getString(R.string.license_name_cc_by_four),
            context.getString(R.string.license_name_cc_by_sa_four),
        )

    @Provides
    @Named("licenses_by_name")
    fun provideLicensesByName(context: Context): Map<String, String> =
        mapOf(
            context.getString(R.string.license_name_cc0) to Prefs.Licenses.CC0,
            context.getString(R.string.license_name_cc_by) to Prefs.Licenses.CC_BY_3,
            context.getString(R.string.license_name_cc_by_sa) to Prefs.Licenses.CC_BY_SA_3,
            context.getString(R.string.license_name_cc_by_four) to Prefs.Licenses.CC_BY_4,
            context.getString(R.string.license_name_cc_by_sa_four) to Prefs.Licenses.CC_BY_SA_4,
        )

    /**
     * Provides an instance of CategoryContentProviderClient i.e. the categories
     * that are there in local storage
     */
    @Provides
    @Named("category")
    open fun provideCategoryContentProviderClient(context: Context): ContentProviderClient? =
        context.contentResolver.acquireContentProviderClient(BuildConfig.CATEGORY_AUTHORITY)

    @Provides
    @Named("recentsearch")
    fun provideRecentSearchContentProviderClient(context: Context): ContentProviderClient? =
        context.contentResolver.acquireContentProviderClient(BuildConfig.RECENT_SEARCH_AUTHORITY)

    @Provides
    @Named("contribution")
    open fun provideContributionContentProviderClient(context: Context): ContentProviderClient? =
        context.contentResolver.acquireContentProviderClient(BuildConfig.CONTRIBUTION_AUTHORITY)

    @Provides
    @Named("modification")
    open fun provideModificationContentProviderClient(context: Context): ContentProviderClient? =
        context.contentResolver.acquireContentProviderClient(BuildConfig.MODIFICATION_AUTHORITY)

    @Provides
    @Named("bookmarks")
    fun provideBookmarkContentProviderClient(context: Context): ContentProviderClient? =
        context.contentResolver.acquireContentProviderClient(BuildConfig.BOOKMARK_AUTHORITY)

    @Provides
    @Named("bookmarksItem")
    fun provideBookmarkItemContentProviderClient(context: Context): ContentProviderClient? =
        context.contentResolver.acquireContentProviderClient(BuildConfig.BOOKMARK_ITEMS_AUTHORITY)

    /**
     * This method is used to provide instance of RecentLanguagesContentProvider
     * which provides content of recent used languages from database
     * @param context Context
     * @return returns RecentLanguagesContentProvider
     */
    @Provides
    @Named("recent_languages")
    fun provideRecentLanguagesContentProviderClient(context: Context): ContentProviderClient? =
        context.contentResolver.acquireContentProviderClient(BuildConfig.RECENT_LANGUAGE_AUTHORITY)

    /**
     * Provides a Json store instance(JsonKvStore) which keeps
     * the provided Gson in it's instance
     * @param gson stored inside the store instance
     */
    @Provides
    @Named("default_preferences")
    open fun providesDefaultKvStore(
        context: Context,
        gson: Gson,
    ): JsonKvStore = JsonKvStore(context, "${context.packageName}_preferences", gson)

    @Provides
    fun providesUploadController(
        sessionManager: SessionManager,
        @Named("default_preferences") kvStore: JsonKvStore,
        context: Context,
    ): UploadController = UploadController(sessionManager, context, kvStore)

    @Provides
    @Singleton
    open fun provideLocationServiceManager(context: Context): LocationServiceManager = LocationServiceManager(context)

    @Provides
    @Singleton
    open fun provideDBOpenHelper(context: Context): DBOpenHelper = DBOpenHelper(context)

    @Provides
    @Singleton
    @Named("thumbnail-cache")
    open fun provideLruCache(): LruCache<String, String> = LruCache(THUMBNAIL_CACHE_ENTRIES)

    @Provides
    @Singleton
    fun provideWikidataEditListener(): WikidataEditListener = WikidataEditListenerImpl()

    @Named("isBeta")
    @Provides
    @Singleton
    fun provideIsBetaVariant(): Boolean = isBetaFlavour

    @Named(IO_THREAD)
    @Provides
    fun providesIoThread(): Scheduler = Schedulers.io()

    @Named(MAIN_THREAD)
    @Provides
    fun providesMainThread(): Scheduler = AndroidSchedulers.mainThread()

    @Named("username")
    @Provides
    fun provideLoggedInUsername(sessionManager: SessionManager): String = Objects.toString(sessionManager.userName, "")

    @Provides
    @Singleton
    fun provideAppDataBase(): AppDatabase =
        databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "commons_room.db",
        ).addMigrations(
            MIGRATION_1_2,
            MIGRATION_19_TO_20,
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
        ).fallbackToDestructiveMigration()
            .build()

    @Provides
    fun providesContributionsDao(appDatabase: AppDatabase): ContributionDao = appDatabase.contributionDao()

    @Provides
    fun providesPlaceDao(appDatabase: AppDatabase): PlaceDao = appDatabase.PlaceDao()

    @Provides
    fun providesBookmarkLocationsDao(appDatabase: AppDatabase): BookmarkLocationsDao =
        appDatabase.bookmarkLocationsDao()

    @Provides
    fun providesDepictDao(appDatabase: AppDatabase): DepictsDao = appDatabase.DepictsDao()

    @Provides
    fun providesUploadedStatusDao(appDatabase: AppDatabase): UploadedStatusDao = appDatabase.UploadedStatusDao()

    @Provides
    fun providesNotForUploadStatusDao(appDatabase: AppDatabase): NotForUploadStatusDao =
        appDatabase.NotForUploadStatusDao()

    @Provides
    fun providesReviewDao(appDatabase: AppDatabase): ReviewDao = appDatabase.ReviewDao()

    @Provides
    fun providesBookmarkCategoriesDao(appDatabase: AppDatabase): BookmarkCategoriesDao =
        appDatabase.bookmarkCategoriesDao()

    @Provides
    fun providesContentResolver(context: Context): ContentResolver = context.contentResolver

    @Provides
    fun provideTimeProvider(): TimeProvider = TimeProvider(System::currentTimeMillis)

    companion object {
        private const val THUMBNAIL_CACHE_ENTRIES = 1_024
        private const val VERSION_BEFORE_LOCATION_BOOKMARKS = 19
        private const val LOCATION_BOOKMARKS_VERSION = 20

        const val IO_THREAD: String = "io_thread"
        const val MAIN_THREAD: String = "main_thread"

        lateinit var appContext: Context
            private set

        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE contribution " + " ADD COLUMN hasInvalidLocation INTEGER NOT NULL DEFAULT 0",
                    )
                }
            }

        private val MIGRATION_19_TO_20 =
            object : Migration(VERSION_BEFORE_LOCATION_BOOKMARKS, LOCATION_BOOKMARKS_VERSION) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                CREATE TABLE IF NOT EXISTS bookmarks_locations (
                    location_name TEXT NOT NULL PRIMARY KEY,
                    location_language TEXT NOT NULL,
                    location_description TEXT NOT NULL,
                    location_lat REAL NOT NULL,
                    location_long REAL NOT NULL,
                    location_category TEXT NOT NULL,
                    location_label_text TEXT NOT NULL,
                    location_label_icon INTEGER,
                    location_image_url TEXT NOT NULL DEFAULT '',
                    location_wikipedia_link TEXT NOT NULL,
                    location_wikidata_link TEXT NOT NULL,
                    location_commons_link TEXT NOT NULL,
                    location_pic TEXT NOT NULL,
                    location_exists INTEGER NOT NULL CHECK(location_exists IN (0, 1))
                )
            """,
                    )

                    val oldDbPath = appContext.getDatabasePath("commons.db").path
                    val oldDb =
                        SQLiteDatabase
                            .openDatabase(oldDbPath, null, SQLiteDatabase.OPEN_READONLY)

                    copyLegacyBookmarkLocations(oldDb, db)
                    oldDb.close()
                }
            }
    }
}

/**
 * Tables created by [MIGRATION_21_22], in the order they are created.
 */
private val ROOM_TABLES_ADDED_IN_22 =
    listOf(
        """
        CREATE TABLE IF NOT EXISTS `categories` (
            `_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT,
            `thumbnail` TEXT,
            `last_used` INTEGER,
            `times_used` INTEGER NOT NULL DEFAULT 0
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `bookmarks` (
            `media_name` TEXT NOT NULL,
            `media_creator` TEXT,
            PRIMARY KEY(`media_name`)
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `bookmarksItems` (
            `item_name` TEXT NOT NULL,
            `item_description` TEXT,
            `item_image_url` TEXT,
            `item_instance_of` TEXT NOT NULL,
            `item_name_categories` TEXT NOT NULL,
            `item_description_categories` TEXT NOT NULL,
            `item_thumbnail_categories` TEXT NOT NULL,
            `item_is_selected` INTEGER NOT NULL,
            `item_id` TEXT NOT NULL,
            PRIMARY KEY(`item_id`)
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `recent_searches` (
            `_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `last_used` INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `recent_languages` (
            `language_name` TEXT NOT NULL,
            `language_code` TEXT NOT NULL,
            PRIMARY KEY(`language_code`)
        )
        """.trimIndent(),
    )

private const val VERSION_BEFORE_LEGACY_IMPORT = 21
private const val LEGACY_IMPORT_VERSION = 22

val MIGRATION_21_22 =
    object : Migration(VERSION_BEFORE_LEGACY_IMPORT, LEGACY_IMPORT_VERSION) {
        override fun migrate(db: SupportSQLiteDatabase) {
            ROOM_TABLES_ADDED_IN_22.forEach { db.execSQL(it) }
            // copying data from old "commons.db"  to new "commons_room.db".
            try {
                val legacyDbFile = appContext.getDatabasePath("commons.db")
                if (!legacyDbFile.exists()) {
                    return
                }
                val legacyDbPath = legacyDbFile.path

                val oldDb =
                    SQLiteDatabase.openDatabase(
                        legacyDbPath,
                        null,
                        SQLiteDatabase.OPEN_READONLY,
                    )

                copyLegacyCategories(oldDb, db)
                copyLegacyBookmarks(oldDb, db)
                copyLegacyBookmarkItems(oldDb, db)
                copyLegacyRecentSearches(oldDb, db)
                copyLegacyRecentLanguages(oldDb, db)
                oldDb.close()
            } catch (e: SQLiteException) {
                Timber.e(e, "Exception during legacy database migration")
                throw e
            } catch (e: CursorIndexOutOfBoundsException) {
                Timber.e(e, "Exception during legacy database migration")
                throw e
            } catch (e: IllegalArgumentException) {
                Timber.e(e, "Exception during legacy database migration")
                throw e
            } catch (e: IllegalStateException) {
                Timber.e(e, "Exception during legacy database migration")
                throw e
            } catch (e: SecurityException) {
                Timber.e(e, "Exception during legacy database migration")
                throw e
            }
        }
    }

@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_22_23 =
    object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Add column if it is not there yet, so running this twice does not crash
            val hasCachedAt =
                db.query("PRAGMA table_info(place)").use { cursor ->
                    generateSequence {
                        if (cursor.moveToNext()) cursor.getString(cursor.getColumnIndexOrThrow("name")) else null
                    }.any { it == "cachedAt" }
                }
            if (!hasCachedAt) {
                // Old cached places get 0, so they are fetched again once
                db.execSQL("ALTER TABLE place ADD COLUMN cachedAt INTEGER NOT NULL DEFAULT 0")
            }
        }
    }

@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_23_24 =
    object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE contribution ADD COLUMN media_mimeType TEXT")
            db.execSQL("ALTER TABLE contribution ADD COLUMN media_mediaType TEXT NOT NULL DEFAULT 'OTHER'")
            backfillMediaTypes(db)
        }
    }

@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_24_25 =
    object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE contribution ADD COLUMN uploadedFilename TEXT")
        }
    }

@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_25_26 =
    object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE contribution ADD COLUMN retryNotBefore INTEGER")
            if ("uploadedFilename" !in contributionColumns(db)) {
                db.execSQL("ALTER TABLE contribution ADD COLUMN uploadedFilename TEXT")
            }
        }
    }

/**
 * Fills in media_mediaType for rows that predate the column.
 *
 * Uses the same mime type and extension fallback the app applies when the API reports no media
 * type. Rows those two can't classify keep the 'OTHER' default until the API refreshes them.
 */
private fun backfillMediaTypes(db: SupportSQLiteDatabase) {
    val mediaTypesByPageId = mutableMapOf<String, String>()

    db.query("SELECT pageId, mimeType, media_filename FROM contribution").use { cursor ->
        while (cursor.moveToNext()) {
            val pageId = cursor.getString(0)
            val mimeType = if (cursor.isNull(1)) null else cursor.getString(1)
            val filename = if (cursor.isNull(2)) null else cursor.getString(2)
            mediaTypesByPageId[pageId] = mediaTypeFrom(mimeType, filename).name
        }
    }

    mediaTypesByPageId.forEach { (pageId, mediaType) ->
        db.execSQL(
            "UPDATE contribution SET media_mediaType = ? WHERE pageId = ?",
            arrayOf(mediaType, pageId),
        )
    }
}

@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_26_27 =
    object : Migration(26, 27) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val columns = contributionColumns(db)
            if ("locationOfCreation" !in columns) {
                db.execSQL("ALTER TABLE contribution ADD COLUMN locationOfCreation TEXT")
            }
            if ("retryNotBefore" !in columns) {
                db.execSQL("ALTER TABLE contribution ADD COLUMN retryNotBefore INTEGER")
            }
        }
    }

/** Replaces the location name primary key with the stable bookmark key. */
@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_27_28 =
    object : Migration(27, 28) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE bookmarks_locations_new (
                    location_key TEXT NOT NULL PRIMARY KEY,
                    location_name TEXT NOT NULL,
                    location_language TEXT NOT NULL,
                    location_description TEXT NOT NULL,
                    location_lat REAL NOT NULL,
                    location_long REAL NOT NULL,
                    location_category TEXT NOT NULL,
                    location_label_text TEXT NOT NULL,
                    location_label_icon INTEGER,
                    location_image_url TEXT NOT NULL,
                    location_wikipedia_link TEXT NOT NULL,
                    location_wikidata_link TEXT NOT NULL,
                    location_commons_link TEXT NOT NULL,
                    location_pic TEXT NOT NULL,
                    location_exists INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            copyBookmarksWithLocationKeys(db)
            db.execSQL("DROP TABLE bookmarks_locations")
            db.execSQL("ALTER TABLE bookmarks_locations_new RENAME TO bookmarks_locations")
        }
    }

/** Adds the pending Wikidata item that is created once the upload succeeds. */
@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_28_29 =
    object : Migration(28, 29) {
        override fun migrate(db: SupportSQLiteDatabase) {
            if ("pendingWikidataItem" !in contributionColumns(db)) {
                db.execSQL("ALTER TABLE contribution ADD COLUMN pendingWikidataItem TEXT")
            }
        }
    }

@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_30_31 =
    object : Migration(30, 31) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `place` ADD COLUMN `streetAddress` TEXT")
        }
    }

/**
 * Creates the `bookmarks_categories` table, which was added to [AppDatabase] without a migration,
 * so that upgraded installs do not crash when bookmarking a category.
 */
@Suppress("MagicNumber") // Version numbers of the migration
val MIGRATION_29_30 =
    object : Migration(29, 30) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `bookmarks_categories` (
                    `categoryName` TEXT NOT NULL,
                    PRIMARY KEY(`categoryName`)
                )
                """.trimIndent(),
            )
        }
    }

/**
 * Copies existing bookmarks using their Wikidata IDs, retaining one row per item if it was
 * bookmarked under multiple names and preserving legacy locations without a Wikidata link.
 */
private fun copyBookmarksWithLocationKeys(db: SupportSQLiteDatabase) {
    val columns =
        "location_name, location_language, location_description, location_lat, location_long, " +
            "location_category, location_label_text, location_label_icon, location_image_url, " +
            "location_wikipedia_link, location_wikidata_link, location_commons_link, location_pic, location_exists"
    db
        .query(
            "SELECT location_name, location_wikidata_link, location_lat, location_long " +
                "FROM bookmarks_locations ORDER BY rowid",
        ).use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("location_name")
            val linkIndex = cursor.getColumnIndexOrThrow("location_wikidata_link")
            val latitudeIndex = cursor.getColumnIndexOrThrow("location_lat")
            val longitudeIndex = cursor.getColumnIndexOrThrow("location_long")
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex)
                val key =
                    bookmarkLocationKey(
                        cursor.getString(linkIndex),
                        name,
                        cursor.getDouble(latitudeIndex),
                        cursor.getDouble(longitudeIndex),
                    )
                db.execSQL(
                    "INSERT OR IGNORE INTO bookmarks_locations_new (location_key, $columns) " +
                        "SELECT ?, $columns FROM bookmarks_locations WHERE location_name = ?",
                    arrayOf(key, name),
                )
            }
        }
}

/** Returns the contribution columns so migrations can also handle earlier preview schemas. */
private fun contributionColumns(db: SupportSQLiteDatabase): Set<String> =
    db.query("PRAGMA table_info(contribution)").use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow("name")
        buildSet {
            while (cursor.moveToNext()) {
                add(cursor.getString(nameIndex))
            }
        }
    }

/**
 * Copies the bookmarked locations of the old "commons.db" into `bookmarks_locations`.
 * Used by the 19 to 20 migration.
 */
@VisibleForTesting
internal fun copyLegacyBookmarkLocations(
    oldDb: SQLiteDatabase,
    db: SupportSQLiteDatabase,
) {
    val cursor = oldDb.rawQuery("SELECT * FROM bookmarksLocations", null)

    while (cursor.moveToNext()) {
        db.execSQL(
            """
                    INSERT OR REPLACE INTO bookmarks_locations (
                        location_name, location_language, location_description, location_category,
                        location_label_text, location_label_icon, location_lat, location_long,
                        location_image_url, location_wikipedia_link, location_wikidata_link,
                        location_commons_link, location_pic, location_exists
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
            arrayOf(
                cursor.getString(cursor.getColumnIndexOrThrow("location_name")),
                cursor.getString(cursor.getColumnIndexOrThrow("location_language")),
                cursor.getString(cursor.getColumnIndexOrThrow("location_description")),
                cursor.getString(cursor.getColumnIndexOrThrow("location_category")),
                cursor.getString(cursor.getColumnIndexOrThrow("location_label_text")),
                cursor.getInt(cursor.getColumnIndexOrThrow("location_label_icon")),
                cursor.getDouble(cursor.getColumnIndexOrThrow("location_lat")),
                cursor.getDouble(cursor.getColumnIndexOrThrow("location_long")),
                // Handle NULL values safely
                cursor.getString(cursor.getColumnIndexOrThrow("location_image_url")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("location_wikipedia_link")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("location_wikidata_link")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("location_commons_link")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("location_pic")) ?: "",
                cursor.getInt(cursor.getColumnIndexOrThrow("location_exists")),
            ),
        )
    }

    cursor.close()
}

private fun copyLegacyCategories(
    oldDb: SQLiteDatabase,
    db: SupportSQLiteDatabase,
) {
    val cursor = oldDb.rawQuery("SELECT * FROM categories", null)
    while (cursor.moveToNext()) {
        db.execSQL(
            "INSERT OR IGNORE INTO categories (_id, name, description, " +
                "thumbnail, last_used, times_used) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf(
                cursor.getLong(cursor.getColumnIndexOrThrow("_id")),
                cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("description")),
                cursor.getString(cursor.getColumnIndexOrThrow("thumbnail")),
                cursor.getLong(cursor.getColumnIndexOrThrow("last_used")),
                cursor.getInt(cursor.getColumnIndexOrThrow("times_used")),
            ),
        )
    }
    cursor.close()
}

private fun copyLegacyBookmarks(
    oldDb: SQLiteDatabase,
    db: SupportSQLiteDatabase,
) {
    val cursor = oldDb.rawQuery("SELECT * FROM bookmarks", null)
    while (cursor.moveToNext()) {
        db.execSQL(
            "INSERT OR IGNORE INTO bookmarks (media_name, media_creator) VALUES (?, ?)",
            arrayOf(
                cursor.getString(cursor.getColumnIndexOrThrow("media_name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("media_creator")),
            ),
        )
    }
    cursor.close()
}

private fun copyLegacyBookmarkItems(
    oldDb: SQLiteDatabase,
    db: SupportSQLiteDatabase,
) {
    val cursor = oldDb.rawQuery("SELECT * FROM bookmarksItems", null)
    while (cursor.moveToNext()) {
        db.execSQL(
            "INSERT OR IGNORE INTO bookmarksItems (item_name, item_description, " +
                "item_image_url, item_instance_of, item_name_categories, " +
                "item_description_categories, item_thumbnail_categories, " +
                "item_is_selected, item_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            arrayOf(
                cursor.getString(cursor.getColumnIndexOrThrow("item_name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("item_description")),
                cursor.getString(cursor.getColumnIndexOrThrow("item_image_url")),
                cursor.getString(cursor.getColumnIndexOrThrow("item_instance_of")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("item_name_categories"))
                    ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("item_description_categories"))
                    ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("item_thumbnail_categories"))
                    ?: "",
                cursor.getInt(cursor.getColumnIndexOrThrow("item_is_selected")),
                cursor.getString(cursor.getColumnIndexOrThrow("item_id")) ?: "",
            ),
        )
    }
    cursor.close()
}

private fun copyLegacyRecentSearches(
    oldDb: SQLiteDatabase,
    db: SupportSQLiteDatabase,
) {
    val cursor = oldDb.rawQuery("SELECT * FROM recent_searches", null)
    while (cursor.moveToNext()) {
        db.execSQL(
            "INSERT OR IGNORE INTO recent_searches (_id, name, last_used) VALUES (?, ?, ?)",
            arrayOf(
                cursor.getLong(cursor.getColumnIndexOrThrow("_id")),
                cursor.getString(cursor.getColumnIndexOrThrow("name")) ?: "",
                cursor.getLong(cursor.getColumnIndexOrThrow("last_used")),
            ),
        )
    }
    cursor.close()
}

private fun copyLegacyRecentLanguages(
    oldDb: SQLiteDatabase,
    db: SupportSQLiteDatabase,
) {
    val cursor = oldDb.rawQuery("SELECT * FROM recent_languages", null)
    while (cursor.moveToNext()) {
        db.execSQL(
            "INSERT OR IGNORE INTO recent_languages (language_name, language_code) VALUES (?, ?)",
            arrayOf(
                cursor.getString(cursor.getColumnIndexOrThrow("language_name")) ?: "",
                cursor.getString(cursor.getColumnIndexOrThrow("language_code")) ?: "",
            ),
        )
    }
    cursor.close()
}
