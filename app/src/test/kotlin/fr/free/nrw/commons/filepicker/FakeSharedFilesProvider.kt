package fr.free.nrw.commons.filepicker

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns

/**
 * Reports MIME types the way a gallery app does when it shares a RAW+JPEG pair, based on the
 * file name at the end of the uri. Reports the size of a file only if it was set in [sizes].
 */
class FakeSharedFilesProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? =
        when (uri.lastPathSegment?.substringAfterLast('.')) {
            "jpg" -> "image/jpeg"
            "dng" -> "image/x-adobe-dng"
            "mp4" -> "video/mp4"
            "m4a" -> "audio/mp4"
            else -> null
        }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? =
        sizes[uri.lastPathSegment]?.let { size ->
            MatrixCursor(arrayOf(OpenableColumns.SIZE)).apply { addRow(arrayOf<Any>(size)) }
        }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val AUTHORITY = "fr.free.nrw.commons.test.sharedfiles"

        /** File sizes in bytes, by file name. Files not in here have an unknown size. */
        val sizes = mutableMapOf<String, Long>()

        /**
         * Returns a uri served by this provider for the given file name.
         */
        fun uriFor(fileName: String): Uri = Uri.parse("content://$AUTHORITY/$fileName")
    }
}
