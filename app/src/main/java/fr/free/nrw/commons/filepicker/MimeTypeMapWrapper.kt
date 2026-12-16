package fr.free.nrw.commons.filepicker

import android.webkit.MimeTypeMap

object MimeTypeMapWrapper {
    private val sMimeTypeMap by lazy { MimeTypeMap.getSingleton() }

    /**
     * MP4 video and M4A sound. Commons does not accept them, so when these files are shared the
     * user is told to convert them instead of seeing the general "unsupported format" message.
     */
    val mp4MimeTypes = setOf("video/mp4", "audio/mp4")

    /**
     * Audio and video types we accept, and the extension to save each file with.
     * We set the extensions ourselves because Android gives wrong ones for some types,
     * e.g. ".ogx" for application/ogg, which Commons does not accept.
     */
    val audioVideoExtensions =
        mapOf(
            "audio/ogg" to "ogg",
            // Xiaomi File Manager shares .ogg and .oga files with this type
            "application/ogg" to "ogg",
            "audio/flac" to "flac",
            // Xiaomi File Manager shares .flac files with this type
            "application/x-flac" to "flac",
            "audio/x-wav" to "wav",
            "audio/wav" to "wav",
            "audio/midi" to "mid",
            "video/ogg" to "ogv",
            "video/webm" to "webm",
            "video/mpeg" to "mpg",
        )

    private val sMimeTypeToExtensionMap =
        mapOf(
            "image/heif" to "heif",
            "image/heic" to "heic",
        ) + audioVideoExtensions

    @JvmStatic
    fun getExtensionFromMimeType(mimeType: String?): String? {
        val result = sMimeTypeToExtensionMap[mimeType]
        if (result != null) {
            return result
        }
        return sMimeTypeMap.getExtensionFromMimeType(mimeType)
    }
}
