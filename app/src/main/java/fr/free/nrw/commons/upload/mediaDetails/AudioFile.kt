package fr.free.nrw.commons.upload.mediaDetails

import android.media.MediaMetadataRetriever
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val audioOnlyByPath = ConcurrentHashMap<String, Boolean>()

// The tracks of .ogv and .mpg files are listed near the start, so this is enough to read
private const val BYTES_TO_READ = 65536

// In .ogv files, a video track starts with this byte and "theora"
private const val THEORA_MARK = 0x80

// In .mpg files, a video packet starts with 00 00 01 and an id from E0 to EF,
// and a video header starts with 00 00 01 B3
private const val MPEG_ID_OFFSET = 3
private const val MPEG_ID_KIND_MASK = 0xF0
private const val MPEG_VIDEO_PACKET = 0xE0
private const val MPEG_VIDEO_HEADER = 0xB3
private const val BYTE_MASK = 0xFF

/**
 * Whether a file is sound only. Android calls .webm, .ogv and .mpg files video even when they
 * only have sound, so these files are opened to look for a video track.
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
        // .ogg and .flac files are audio, some file managers share them with these types
        mimeType.startsWith("audio/") || mimeType == "application/ogg" || mimeType == "application/x-flac" -> true
        path == null -> false
        mimeType == "video/webm" -> audioOnlyByPath.getOrPut(path) { !hasVideoTrack(path) }
        mimeType == "video/ogg" || mimeType == "video/mpeg" ->
            audioOnlyByPath.getOrPut(path) { !startHasVideo(mimeType, path) }
        else -> false
    }

private val MIDI_TYPES = setOf("audio/midi", "audio/x-midi", "audio/mid", "audio/sp-midi")
private val MIDI_EXTENSIONS = setOf("mid", "midi")

/**
 * Whether a file is MIDI: notes for a synthesizer rather than recorded sound. Android can turn
 * MIDI into sound, but the player in the app cannot play it.
 *
 * @param mimeType The type Android gives the file
 * @param path The app copy of the file, which keeps its extension
 */
internal fun isMidiFile(
    mimeType: String?,
    path: String?,
): Boolean =
    mimeType in MIDI_TYPES ||
        path?.substringAfterLast('.', "")?.lowercase(Locale.ROOT) in MIDI_EXTENSIONS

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

/**
 * Android cannot read the tracks of .ogv and .mpg files, so the start of the file is read here.
 * If the file cannot be read, it is taken as video.
 */
private fun startHasVideo(
    mimeType: String,
    path: String,
): Boolean {
    val start = runCatching { readStart(path) }.getOrNull()
    return when {
        start == null || start.isEmpty() -> true
        mimeType == "video/ogg" -> hasTheoraTrack(start)
        else -> hasMpegVideoPacket(start)
    }
}

private fun readStart(path: String): ByteArray =
    File(path).inputStream().use { input ->
        val buffer = ByteArray(BYTES_TO_READ)
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read < 0) break
            total += read
        }
        buffer.copyOf(total)
    }

private fun hasTheoraTrack(start: ByteArray): Boolean {
    val theoraHeader = THEORA_MARK.toChar() + "theora"
    return String(start, Charsets.ISO_8859_1).contains(theoraHeader)
}

private fun hasMpegVideoPacket(start: ByteArray): Boolean =
    (0..start.size - MPEG_ID_OFFSET - 1).any { i ->
        start[i] == 0.toByte() &&
            start[i + 1] == 0.toByte() &&
            start[i + 2] == 1.toByte() &&
            isMpegVideoId(start[i + MPEG_ID_OFFSET].toInt() and BYTE_MASK)
    }

private fun isMpegVideoId(id: Int): Boolean = (id and MPEG_ID_KIND_MASK) == MPEG_VIDEO_PACKET || id == MPEG_VIDEO_HEADER
