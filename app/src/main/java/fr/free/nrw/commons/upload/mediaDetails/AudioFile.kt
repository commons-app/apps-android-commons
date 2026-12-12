package fr.free.nrw.commons.upload.mediaDetails

import android.media.MediaMetadataRetriever
import java.util.concurrent.ConcurrentHashMap

private val audioOnlyByPath = ConcurrentHashMap<String, Boolean>()

/**
 * Whether a file is sound only. A .webm file is called video by Android even when it only has
 * sound, so it is opened to look for a video track. Other video types are not opened, because
 * Android cannot see the video track of some of them.
 *
 * @param mimeType The type Android gives the file
 * @param path The app copy of the file, or null to go by the type only
 */
internal fun isAudioFile(
    mimeType: String?,
    path: String?,
): Boolean =
    when {
        mimeType == null -> false
        // .ogg files are audio, some file managers share them with this type
        mimeType.startsWith("audio/") || mimeType == "application/ogg" -> true
        mimeType == "video/webm" && path != null -> audioOnlyByPath.getOrPut(path) { !hasVideoTrack(path) }
        else -> false
    }

/** If the file cannot be read, it is taken as video, like before */
private fun hasVideoTrack(path: String): Boolean {
    val retriever = MediaMetadataRetriever()
    val hasVideo =
        runCatching {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != null
        }.getOrDefault(true)
    runCatching { retriever.release() }
    return hasVideo
}
