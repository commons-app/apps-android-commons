package fr.free.nrw.commons.upload.mediaDetails

import fr.free.nrw.commons.R
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaDetailsTooltipTest {
    @Test
    fun picturesKeepThePictureText() {
        assertEquals(R.string.media_details_tooltip, mediaDetailsTooltip("image/jpeg"))
        assertEquals(R.string.media_details_tooltip, mediaDetailsTooltip(null))
    }

    @Test
    fun videoSaysVisibleOrNot() {
        assertEquals(R.string.media_details_tooltip_file, mediaDetailsTooltip("video/webm"))
    }

    @Test
    fun audioSaysAudibleOrNot() {
        assertEquals(R.string.media_details_tooltip_audio, mediaDetailsTooltip("audio/ogg"))
        assertEquals(R.string.media_details_tooltip_audio, mediaDetailsTooltip("application/ogg"))
    }
}
