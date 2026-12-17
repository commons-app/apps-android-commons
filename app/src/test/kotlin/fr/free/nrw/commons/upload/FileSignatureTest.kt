package fr.free.nrw.commons.upload

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileSignatureTest {
    @Test
    fun matchesFilesThatStartLikeTheirType() {
        REAL_FILE_STARTS.forEach { (mimeType, start) ->
            assertTrue(mimeType, FileSignature.matches(mimeType, start))
        }
    }

    @Test
    fun doesNotMatchMp3RenamedToOgg() {
        assertFalse(FileSignature.matches("audio/ogg", MP3_START))
    }

    @Test
    fun validatesAudioWavByItsHeader() {
        assertTrue(FileSignature.matches("audio/wav", WAV_START))
        assertFalse(FileSignature.matches("audio/wav", "not a WAV".toByteArray()))
    }

    @Test
    fun doesNotMatchMp4RenamedToWebm() {
        assertFalse(FileSignature.matches("video/webm", MP4_START))
    }

    @Test
    fun doesNotMatchMatroskaRenamedToWebm() {
        assertFalse(FileSignature.matches("video/webm", MATROSKA_START))
    }

    @Test
    fun doesNotMatchEmptyFiles() {
        REAL_FILE_STARTS.keys.forEach { mimeType ->
            assertFalse(mimeType, FileSignature.matches(mimeType, ByteArray(0)))
        }
    }

    @Test
    fun matchesPicturesWithoutCheckingThem() {
        assertTrue(FileSignature.matches("image/jpeg", ByteArray(0)))
    }

    companion object {
        private fun bytes(text: String) = text.toByteArray(Charsets.ISO_8859_1)

        val OGG_START = bytes("OggS\u0000\u0002")
        val FLAC_START = bytes("fLaC\u0000\u0000\u0000\u0010")
        val WAV_START = bytes("RIFF\u0010\u0008\u0000\u0000WAVEfmt ")
        val MIDI_START = bytes("MThd\u0000\u0000\u0000\u0006")
        val WEBM_START = bytes("\u001A\u0045\u00DF\u00A3\u009F\u0042\u0086\u0081\u0001\u0042\u0082\u0084webm")
        val MPEG_START = bytes("\u0000\u0000\u0001\u00BA\u0044\u0000")
        val MP3_START = bytes("ID3\u0004\u0000\u0000")
        val MP4_START = bytes("\u0000\u0000\u0000\u0020ftypisom")
        val MATROSKA_START = bytes("\u001A\u0045\u00DF\u00A3\u00A3\u0042\u0082\u0088matroska")

        val REAL_FILE_STARTS =
            mapOf(
                "audio/ogg" to OGG_START,
                "application/ogg" to OGG_START,
                "video/ogg" to OGG_START,
                "audio/flac" to FLAC_START,
                "application/x-flac" to FLAC_START,
                "audio/x-wav" to WAV_START,
                "audio/wav" to WAV_START,
                "audio/midi" to MIDI_START,
                "video/webm" to WEBM_START,
                "video/mpeg" to MPEG_START,
            )
    }
}
