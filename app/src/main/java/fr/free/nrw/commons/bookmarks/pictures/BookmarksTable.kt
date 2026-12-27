package fr.free.nrw.commons.bookmarks.pictures

import androidx.sqlite.db.SupportSQLiteDatabase

object BookmarksTable {
    const val TABLE_NAME: String = "bookmarks"
    const val COLUMN_MEDIA_NAME: String = "media_name"
    const val COLUMN_CREATOR: String = "media_creator"
    private const val TABLE_CREATED_IN_VERSION = 8

    // NOTE! KEEP IN SAME ORDER AS THEY ARE DEFINED UP THERE. HELPS HARD CODE COLUMN INDICES.
    val ALL_FIELDS =
        arrayOf(
            COLUMN_MEDIA_NAME,
            COLUMN_CREATOR,
        )

    const val DROP_TABLE_STATEMENT: String = "DROP TABLE IF EXISTS $TABLE_NAME"

    const val CREATE_TABLE_STATEMENT: String = (
        "CREATE TABLE $TABLE_NAME (" +
            "$COLUMN_MEDIA_NAME STRING PRIMARY KEY, " +
            "$COLUMN_CREATOR STRING" +
            ");"
    )

    fun onCreate(db: SupportSQLiteDatabase) = db.execSQL(CREATE_TABLE_STATEMENT)

    fun onDelete(db: SupportSQLiteDatabase) {
        db.execSQL(DROP_TABLE_STATEMENT)
        onCreate(db)
    }

    fun onUpdate(
        db: SupportSQLiteDatabase,
        from: Int,
        to: Int,
    ) {
        // table added in version 8
        if (from < TABLE_CREATED_IN_VERSION && to >= TABLE_CREATED_IN_VERSION) {
            onCreate(db)
        }
    }
}
