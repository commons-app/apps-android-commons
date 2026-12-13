package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.text.format.Formatter
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class FileCardInfoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun detailsShowTypeLengthAndSize() {
        val details = formatFileCardDetails(context, FileCardInfo("talk.ogg", 192_000L, 4_400_000L))

        assertEquals("OGG · 03:12 · " + Formatter.formatFileSize(context, 4_400_000L), details)
    }

    @Test
    fun detailsLeaveOutUnknownLength() {
        val details = formatFileCardDetails(context, FileCardInfo("talk.opus", null, 2048L))

        assertEquals("OPUS · " + Formatter.formatFileSize(context, 2048L), details)
    }

    @Test
    fun detailsAreEmptyWhenNothingIsKnown() {
        assertEquals("", formatFileCardDetails(context, FileCardInfo("talk", null, 0L)))
    }

    @Test
    fun readUsesTheFileNameAndSizeWithoutContentUri() {
        val file = File.createTempFile("recording", ".ogg")
        file.deleteOnExit()
        file.writeBytes(ByteArray(10))

        val info = readFileCardInfo(context, file.path, null)

        assertEquals(file.name, info.name)
        assertEquals(10L, info.sizeBytes)
        assertNull(info.durationMs)
    }
}
