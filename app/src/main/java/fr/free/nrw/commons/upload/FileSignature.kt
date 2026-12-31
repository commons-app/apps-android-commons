package fr.free.nrw.commons.upload

import android.content.Context
import android.net.Uri
import timber.log.Timber
import java.io.IOException
import java.io.InputStream

/**
 * Checks that an audio or video file really is in the format its type says, by looking at the
 * bytes it starts with. For example, an MP3 file renamed to .ogg still starts like an MP3, and
 * Commons would only reject it after the whole file has been uploaded.
 */
object FileSignature {
    /** How many bytes from the start of a file are needed to tell its format */
    private const val BYTES_TO_READ = 64

    private const val OGG = "OggS"
    private const val FLAC = "fLaC"
    private const val RIFF = "RIFF"
    private const val WAVE = "WAVE"
    private const val WAVE_OFFSET = 8
    private const val MIDI = "MThd"

    // WebM and Matroska files both start with this header, then name their type ("webm" or "matroska")
    private const val EBML = "\u001A\u0045\u00DF\u00A3"
    private const val WEBM = "webm"

    // MPEG files start with a program stream or a video stream header
    private const val MPEG_PROGRAM_STREAM = "\u0000\u0000\u0001\u00BA"
    private const val MPEG_VIDEO_STREAM = "\u0000\u0000\u0001\u00B3"

    /**
     * @param mimeType The type of the file, in lower case
     * @param firstBytes The first bytes of the file, up to [BYTES_TO_READ]
     * @return false if the file is an audio or video file that does not start like its type,
     * true otherwise
     */
    fun matches(
        mimeType: String,
        firstBytes: ByteArray,
    ): Boolean {
        // Each byte becomes one character, so the bytes can be compared as text
        val start = String(firstBytes, Charsets.ISO_8859_1)
        return when (mimeType) {
            "audio/ogg", "application/ogg", "video/ogg" -> start.startsWith(OGG)
            "audio/flac", "application/x-flac" -> start.startsWith(FLAC)
            "audio/x-wav", "audio/wav" -> start.startsWith(RIFF) && start.startsWith(WAVE, WAVE_OFFSET)
            "audio/midi" -> start.startsWith(MIDI)
            "video/webm" -> start.startsWith(EBML) && start.contains(WEBM)
            "video/mpeg" -> start.startsWith(MPEG_PROGRAM_STREAM) || start.startsWith(MPEG_VIDEO_STREAM)
            else -> true
        }
    }

    /**
     * @return The first bytes of the file, or no bytes if it cannot be read
     */
    fun readFirstBytes(
        context: Context,
        uri: Uri,
    ): ByteArray =
        try {
            context.contentResolver.openInputStream(uri)?.use(::readStart) ?: ByteArray(0)
        } catch (e: IOException) {
            Timber.d(e, "Could not read the start of %s", uri)
            ByteArray(0)
        } catch (e: SecurityException) {
            Timber.d(e, "No permission to read the start of %s", uri)
            ByteArray(0)
        }

    /** A single read can return fewer bytes than asked for, so it reads until it has enough */
    private fun readStart(stream: InputStream): ByteArray {
        val buffer = ByteArray(BYTES_TO_READ)
        var count = 0
        var read = 0
        while (count < buffer.size && read != -1) {
            read = stream.read(buffer, count, buffer.size - count)
            if (read > 0) count += read
        }
        return buffer.copyOf(count)
    }
}
