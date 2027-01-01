package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * Converts a real video on the phone. The test video is 4 seconds of 640x360 H.264 stored
 * sideways (rotation flag -90), with mono AAC sound at 44.1 kHz, which Opus cannot take directly.
 */
@RunWith(AndroidJUnit4::class)
class WebmConverterTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var input: File
    private lateinit var output: File

    @Before
    fun setUp() {
        assumeTrue("This phone cannot convert to WebM", WebmConverter.isSupported())
        input = File(context.cacheDir, "webm-converter-test.mp4")
        output = File(context.cacheDir, "webm-converter-test.webm")
        InstrumentationRegistry.getInstrumentation().context.assets.open("sideways_44khz.mp4").use { asset ->
            input.outputStream().use { asset.copyTo(it) }
        }
    }

    @After
    fun tearDown() {
        input.delete()
        output.delete()
    }

    @Test
    fun sidewaysMp4BecomesUprightWebmWithSound() =
        runBlocking {
            val progress = mutableListOf<Float>()

            WebmConverter(context).convert(Uri.fromFile(input), output) { progress.add(it) }

            val formats = trackFormats(output)
            val video = formats.single { it.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
            assertEquals(MediaFormat.MIMETYPE_VIDEO_VP8, video.getString(MediaFormat.KEY_MIME))
            assertEquals(360, video.getInteger(MediaFormat.KEY_WIDTH))
            assertEquals(640, video.getInteger(MediaFormat.KEY_HEIGHT))
            assertTrue(formats.any { it.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_OPUS })
            assertEquals(1f, progress.last())
            assertEquals(progress.sorted(), progress)
        }

    @Test
    fun trimmedMp4KeepsOnlyTheChosenPartWithSound() =
        runBlocking {
            val progress = mutableListOf<Float>()

            WebmConverter(context).convert(Uri.fromFile(input), output, TrimRange(1_000_000L, 3_000_000L)) {
                progress.add(it)
            }

            val mimeTypes = trackFormats(output).map { it.getString(MediaFormat.KEY_MIME) }
            assertTrue(MediaFormat.MIMETYPE_VIDEO_VP8 in mimeTypes)
            assertTrue(MediaFormat.MIMETYPE_AUDIO_OPUS in mimeTypes)
            assertEquals(2_000.0, durationMs(output).toDouble(), 200.0)
            assertEquals(1f, progress.last())
        }

    @Test
    fun cancellingDeletesTheHalfWrittenFile() =
        runBlocking {
            val result =
                runCatching {
                    coroutineScope {
                        WebmConverter(context).convert(Uri.fromFile(input), output) { done ->
                            if (done > 0f) cancel()
                        }
                    }
                }

            assertTrue(result.exceptionOrNull() is CancellationException)
            assertFalse(output.exists())
        }

    private fun durationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        } finally {
            retriever.release()
        }
    }

    private fun trackFormats(file: File): List<MediaFormat> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            return (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
        } finally {
            extractor.release()
        }
    }
}
