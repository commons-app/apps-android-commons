package fr.free.nrw.commons.upload.mediaDetails

import android.media.MediaMetadataRetriever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class AudioFileTest {
    @Test
    fun audioTypesAreAudio() {
        assertTrue(isAudioFile("audio/ogg", null))
        assertTrue(isAudioFile("application/ogg", null))
    }

    @Test
    fun picturesAreNotAudio() {
        assertFalse(isAudioFile("image/jpeg", null))
        assertFalse(isAudioFile(null, null))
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
    fun ogvIsVideoEvenWhenAndroidSeesNoVideoTrack() {
        val path = "/files/theora.ogv"
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO, "yes")

        assertFalse(isAudioFile("video/ogg", path))
    }

    @Test
    fun soundOnlyWebmGetsTheAudioHelpText() {
        val path = "/files/talk.webm"
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO, "yes")

        assertEquals(R.string.media_details_tooltip_audio, mediaDetailsTooltip("video/webm", path))
    }
}
