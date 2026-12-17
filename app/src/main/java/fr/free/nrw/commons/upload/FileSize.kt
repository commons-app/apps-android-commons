package fr.free.nrw.commons.upload

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * Checks file sizes against the largest file Commons accepts.
 */
object FileSize {
    /**
     * The largest file Commons accepts: 5 GiB, see
     * https://commons.wikimedia.org/wiki/Commons:Maximum_file_size
     */
    const val MAX_UPLOAD_SIZE_BYTES = 5L * 1024 * 1024 * 1024

    /**
     * Returns the size in bytes of the file at [uri], or null if it cannot be found out.
     */
    fun of(
        context: Context,
        uri: Uri,
    ): Long? =
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) {
                            cursor.getLong(column)
                        } else {
                            null
                        }
                    }
            }.getOrNull()
        } else {
            val file = uri.path?.let(::File)
            if (file?.isFile == true) file.length() else null
        }

    /**
     * Whether the file at [uri] is larger than Commons accepts. A file whose size cannot be
     * found out is not treated as too large.
     */
    fun isTooLargeToUpload(
        context: Context,
        uri: Uri,
    ): Boolean = (of(context, uri) ?: 0L) > MAX_UPLOAD_SIZE_BYTES
}
