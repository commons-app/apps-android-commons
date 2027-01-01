package fr.free.nrw.commons.recentlanguages

import android.annotation.SuppressLint
import androidx.sqlite.db.SupportSQLiteDatabase

object RecentLanguagesTable {
    private const val VERSION_BEFORE_TABLE_CREATION = 19
    const val TABLE_NAME = "recent_languages"
    const val COLUMN_NAME = "language_name"
    const val COLUMN_CODE = "language_code"

    // NOTE! KEEP IN SAME ORDER AS THEY ARE DEFINED UP THERE. HELPS HARD CODE COLUMN INDICES.
    @JvmStatic
    val ALL_FIELDS =
        arrayOf(
            COLUMN_NAME,
            COLUMN_CODE,
        )

    const val DROP_TABLE_STATEMENT = "DROP TABLE IF EXISTS $TABLE_NAME"

    const val CREATE_TABLE_STATEMENT =
        "CREATE TABLE $TABLE_NAME (" +
            "$COLUMN_NAME STRING," +
            "$COLUMN_CODE STRING PRIMARY KEY" +
            ");"

    /**
     * This method creates a LanguagesTable in SupportSQLiteDatabase
     * @param db SupportSQLiteDatabase
     */
    @SuppressLint("SQLiteString")
    @JvmStatic
    fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL(CREATE_TABLE_STATEMENT)
    }

    /**
     * This method deletes LanguagesTable from SupportSQLiteDatabase
     * @param db SupportSQLiteDatabase
     */
    @JvmStatic
    fun onDelete(db: SupportSQLiteDatabase) {
        db.execSQL(DROP_TABLE_STATEMENT)
        onCreate(db)
    }

    /**
     * This method is called on migrating from a older version to a newer version
     * @param db SupportSQLiteDatabase
     * @param from Version from which we are migrating
     * @param to Version to which we are migrating
     */
    @JvmStatic
    fun onUpdate(
        db: SupportSQLiteDatabase,
        from: Int,
        to: Int,
    ) {
        if (from == to) {
            return
        }
        if (from < VERSION_BEFORE_TABLE_CREATION) {
            // doesn't exist yet
            onUpdate(db, from + 1, to)
            return
        }
        if (from == VERSION_BEFORE_TABLE_CREATION) {
            // table added in version 20
            onCreate(db)
            onUpdate(db, from + 1, to)
        }
    }
}
