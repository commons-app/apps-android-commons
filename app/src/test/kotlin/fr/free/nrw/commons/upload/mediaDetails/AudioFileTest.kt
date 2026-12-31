package fr.free.nrw.commons.upload.mediaDetails

import android.media.MediaMetadataRetriever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class AudioFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun audioTypesAreAudio() {
        assertTrue(isAudioFile("audio/ogg", null))
        assertTrue(isAudioFile("application/ogg", null))
        assertTrue(isAudioFile("application/x-flac", null))
    }

    @Test
    fun picturesAreNotAudio() {
        assertFalse(isAudioFile("image/jpeg", null))
        assertFalse(isAudioFile(null, null))
    }

    @Test
    fun knownAudioFileAnswersFromTheTypeWithoutOpeningTheFile() {
        assertEquals(true, knownAudioFile("audio/ogg", "/files/missing.ogg"))
        assertEquals(false, knownAudioFile("image/jpeg", "/files/missing.jpg"))
        assertEquals(false, knownAudioFile("video/mp4", "/files/missing.mp4"))
        assertEquals(false, knownAudioFile("video/webm", null))
    }

    @Test
    fun knownAudioFileDoesNotKnowAWebmUntilItIsOpened() {
        val path = File(folder.root, "not-opened-yet.webm").path
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO, "yes")

        assertNull(knownAudioFile("video/webm", path))
        assertTrue(isAudioFile("video/webm", path))
        assertEquals(true, knownAudioFile("video/webm", path))
    }

    @Test
    fun midiIsFoundByType() {
        assertTrue(isMidiFile("audio/midi", null))
        assertTrue(isMidiFile("audio/x-midi", "/files/song"))
    }

    @Test
    fun midiIsFoundByExtension() {
        assertTrue(isMidiFile("audio/mpeg", "/files/song.MID"))
        assertTrue(isMidiFile(null, "/files/song.midi"))
    }

    @Test
    fun recordedSoundIsNotMidi() {
        assertFalse(isMidiFile("audio/ogg", "/files/song.ogg"))
        assertFalse(isMidiFile(null, null))
    }

    @Test
    fun webmWithAVideoTrackIsVideo() {
        val path = "/files/video.webm"
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO, "yes")

        assertFalse(isAudioFile("video/webm", path))
    }

    @Test
    fun webmWithSoundOnlyIsAudio() {
        val path = "/files/sound.webm"
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO, "yes")

        assertTrue(isAudioFile("video/webm", path))
    }

    @Test
    fun unreadableWebmIsVideo() {
        val path = "/files/broken.webm"
        ShadowMediaMetadataRetriever.addException(DataSource.toDataSource(path), IllegalArgumentException())

        assertFalse(isAudioFile("video/webm", path))
    }

    @Test
    fun webmWithoutPathIsVideo() {
        assertFalse(isAudioFile("video/webm", null))
    }

    @Test
    fun ogvWithATheoraTrackIsVideo() {
        val path = fileWith("video.ogv", OGG_PAGE + THEORA_TRACK + OGG_PAGE + VORBIS_TRACK)

        assertFalse(isAudioFile("video/ogg", path))
    }

    @Test
    fun ogvWithSoundOnlyIsAudio() {
        val path = fileWith("sound.ogv", OGG_PAGE + VORBIS_TRACK)

        assertTrue(isAudioFile("video/ogg", path))
    }

    @Test
    fun mpgWithAVideoPacketIsVideo() {
        val path = fileWith("video.mpg", MPEG_PACK + MPEG_AUDIO_PACKET + MPEG_VIDEO_PACKET)

        assertFalse(isAudioFile("video/mpeg", path))
    }

    @Test
    fun mpgWithSoundOnlyIsAudio() {
        val path = fileWith("sound.mpg", MPEG_PACK + MPEG_AUDIO_PACKET + MPEG_AUDIO_PACKET)

        assertTrue(isAudioFile("video/mpeg", path))
    }

    @Test
    fun unreadableOgvAndMpgAreVideo() {
        assertFalse(isAudioFile("video/ogg", File(folder.root, "missing.ogv").path))
        assertFalse(isAudioFile("video/mpeg", File(folder.root, "missing.mpg").path))
    }

    @Test
    fun emptyOgvIsVideo() {
        assertFalse(isAudioFile("video/ogg", fileWith("empty.ogv", ByteArray(0))))
    }

    @Test
    fun soundOnlyWebmGetsTheAudioHelpText() {
        val path = "/files/talk.webm"
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO, "yes")

        assertEquals(R.string.media_details_tooltip_audio, mediaDetailsTooltip("video/webm", path))
    }

    private fun fileWith(
        name: String,
        bytes: ByteArray,
    ): String {
        val file = folder.newFile(name)
        file.writeBytes(bytes)
        return file.path
    }

    companion object {
        private val OGG_PAGE = "OggS".toByteArray() + ByteArray(23)
        private val THEORA_TRACK = byteArrayOf(0x80.toByte()) + "theora".toByteArray()
        private val VORBIS_TRACK = byteArrayOf(0x01) + "vorbis".toByteArray()
        private val MPEG_PACK = byteArrayOf(0x00, 0x00, 0x01, 0xBA.toByte()) + ByteArray(10)
        private val MPEG_AUDIO_PACKET = byteArrayOf(0x00, 0x00, 0x01, 0xC0.toByte()) + ByteArray(20)
        private val MPEG_VIDEO_PACKET = byteArrayOf(0x00, 0x00, 0x01, 0xE0.toByte()) + ByteArray(20)
    }
}
