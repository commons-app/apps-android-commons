package fr.free.nrw.commons.upload.mediaDetails

import android.graphics.Bitmap
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class VideoFrameTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun scaleDownKeepsASmallFrameAsItIs() {
        val frame = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)

        assertSame(frame, scaleDown(frame, 1080))
    }

    @Test
    fun scaleDownShrinksAWideFrameToTheMaxWidth() {
        val frame = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)

        val scaled = scaleDown(frame, 960)

        assertEquals(960, scaled.width)
        assertEquals(540, scaled.height)
    }

    @Test
    fun scaleDownShrinksATallFrameToTheMaxHeight() {
        val frame = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)

        val scaled = scaleDown(frame, 960)

        assertEquals(540, scaled.width)
        assertEquals(960, scaled.height)
    }

    @Test
    fun readVideoFrameReturnsNullWhenTheFileIsNotAVideo() {
        val notAVideo = folder.newFile("notes.webm").apply { writeText("not a video") }

        assertNull(readVideoFrame(notAVideo.path, 1080))
    }

    @Test
    fun readVideoFrameReturnsNullWhenTheFileIsMissing() {
        assertNull(readVideoFrame(folder.root.path + "/missing.webm", 1080))
    }
}
