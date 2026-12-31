package fr.free.nrw.commons.filepicker

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.upload.FileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodecList
import java.io.ByteArrayInputStream

/**
 * Tests that files shared from other apps in a format Commons does not accept are skipped before
 * they are copied, see issue #6908.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class FilePickerSharedFilesTest {
    private lateinit var activity: Activity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        Robolectric.setupContentProvider(FakeSharedFilesProvider::class.java, FakeSharedFilesProvider.AUTHORITY)
        FakeSharedFilesProvider.sizes.clear()
    }

    @Test
    fun filesLargerThan5GiBAreSkippedBeforeBeingCopied() {
        val small = FakeSharedFilesProvider.uriFor("small.jpg")
        val big = FakeSharedFilesProvider.uriFor("big.jpg")
        FakeSharedFilesProvider.sizes["small.jpg"] = 1024
        FakeSharedFilesProvider.sizes["big.jpg"] = FileSize.MAX_UPLOAD_SIZE_BYTES + 1
        val smallContent = share(small)
        val bigContent = share(big)

        val result = FilePicker.handleExternalImagesPicked(sendMultipleIntent(listOf(small, big)), activity)

        assertEquals(listOf(small), result.files.map { it.contentUri })
        assertEquals(1, result.tooLargeCount)
        assertEquals(0, result.skippedCount)
        assertTrue(smallContent.wasRead)
        assertFalse(bigContent.wasRead)
    }

    @Test
    fun fileOfExactly5GiBIsKept() {
        val uri = FakeSharedFilesProvider.uriFor("PXL_1.jpg")
        FakeSharedFilesProvider.sizes["PXL_1.jpg"] = FileSize.MAX_UPLOAD_SIZE_BYTES
        share(uri)

        val result = FilePicker.handleExternalImagesPicked(sendMultipleIntent(listOf(uri)), activity)

        assertEquals(listOf(uri), result.files.map { it.contentUri })
        assertEquals(0, result.tooLargeCount)
    }

    @Test
    fun fileOfUnknownSizeIsKept() {
        val uri = FakeSharedFilesProvider.uriFor("PXL_1.jpg")
        share(uri)

        val result = FilePicker.handleExternalImagesPicked(sendMultipleIntent(listOf(uri)), activity)

        assertEquals(listOf(uri), result.files.map { it.contentUri })
        assertEquals(0, result.tooLargeCount)
    }

    @Test
    fun rawFilesSharedWithTheirJpegsAreSkippedBeforeBeingCopied() {
        val jpegs = listOf(FakeSharedFilesProvider.uriFor("PXL_1.jpg"), FakeSharedFilesProvider.uriFor("PXL_2.jpg"))
        val raws = listOf(FakeSharedFilesProvider.uriFor("PXL_1.dng"), FakeSharedFilesProvider.uriFor("PXL_2.dng"))
        val jpegContents = jpegs.map { share(it) }
        val rawContents = raws.map { share(it) }

        val result =
            FilePicker.handleExternalImagesPicked(
                sendMultipleIntent(listOf(jpegs[0], raws[0], jpegs[1], raws[1])),
                activity,
            )

        assertEquals(jpegs, result.files.map { it.contentUri })
        assertEquals(2, result.skippedCount)
        assertTrue(jpegContents.all { it.wasRead })
        assertFalse(rawContents.any { it.wasRead })
    }

    @Test
    fun sharingOnlyRawFilesSkipsAllOfThem() {
        val raw = FakeSharedFilesProvider.uriFor("PXL_1.dng")
        val rawContent = share(raw)

        val result = FilePicker.handleExternalImagesPicked(sendMultipleIntent(listOf(raw)), activity)

        assertTrue(result.files.isEmpty())
        assertEquals(1, result.skippedCount)
        assertFalse(rawContent.wasRead)
    }

    @Test
    fun mp4AndM4aFilesAreCountedApartAndNotCopied() {
        val jpeg = FakeSharedFilesProvider.uriFor("PXL_1.jpg")
        val raw = FakeSharedFilesProvider.uriFor("PXL_1.dng")
        val mp4 = FakeSharedFilesProvider.uriFor("video.mp4")
        val m4a = FakeSharedFilesProvider.uriFor("sound.m4a")
        share(jpeg)
        share(raw)
        val mp4Content = share(mp4)
        val m4aContent = share(m4a)

        val result =
            FilePicker.handleExternalImagesPicked(sendMultipleIntent(listOf(jpeg, raw, mp4, m4a)), activity)

        assertEquals(listOf(jpeg), result.files.map { it.contentUri })
        assertEquals(1, result.skippedCount)
        assertEquals(2, result.mp4Count)
        assertFalse(mp4Content.wasRead)
        assertFalse(m4aContent.wasRead)
    }

    @Test
    @Config(sdk = [33], application = TestCommonsApplication::class)
    fun mp4VideosAreConvertedWhenThePhoneCanAndM4aFilesAreStillCounted() {
        addEncoders()
        val mp4 = FakeSharedFilesProvider.uriFor("VID_20261221_135716.mp4")
        val m4a = FakeSharedFilesProvider.uriFor("sound.m4a")
        val mp4Content = share(mp4)
        share(m4a)

        val result = FilePicker.handleExternalImagesPicked(sendMultipleIntent(listOf(mp4, m4a)), activity)

        val video = result.files.single()
        assertEquals(mp4, video.contentUri)
        assertTrue(video.convertsFromVideo)
        assertEquals("webm", video.file.extension)
        // The video is read by the conversion, not copied, so the WebM doesn't exist yet
        assertFalse(video.file.exists())
        assertFalse(mp4Content.wasRead)
        assertEquals(1, result.mp4Count)
    }

    /** Gives the phone the VP8 and Opus encoders that the conversion needs. */
    private fun addEncoders() {
        ShadowMediaCodecList.addCodec(
            MediaCodecInfoBuilder
                .newBuilder()
                .setName("c2.android.vp8.encoder")
                .setIsEncoder(true)
                .setCapabilities(
                    MediaCodecInfoBuilder.CodecCapabilitiesBuilder
                        .newBuilder()
                        .setMediaFormat(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_VP8, 1920, 1080))
                        .setIsEncoder(true)
                        .setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface))
                        .build(),
                ).build(),
        )
        ShadowMediaCodecList.addCodec(
            MediaCodecInfoBuilder
                .newBuilder()
                .setName("c2.android.opus.encoder")
                .setIsEncoder(true)
                .setCapabilities(
                    MediaCodecInfoBuilder.CodecCapabilitiesBuilder
                        .newBuilder()
                        .setMediaFormat(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, 48000, 2))
                        .setIsEncoder(true)
                        .build(),
                ).build(),
        )
    }

    private fun share(uri: Uri): TrackedContent =
        TrackedContent().also { shadowOf(activity.contentResolver).registerInputStream(uri, it) }

    private fun sendMultipleIntent(uris: List<Uri>): Intent {
        val clipData = ClipData.newRawUri(null, uris.first())
        uris.drop(1).forEach { clipData.addItem(ClipData.Item(it)) }
        return Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            this.clipData = clipData
        }
    }

    /**
     * The content of a shared file, which records whether it was read, that is, copied.
     */
    private class TrackedContent : ByteArrayInputStream(ByteArray(16)) {
        var wasRead = false
            private set

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int {
            wasRead = true
            return super.read(b, off, len)
        }
    }
}
