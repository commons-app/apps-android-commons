package fr.free.nrw.commons.upload

import android.app.Activity
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import android.webkit.MimeTypeMap
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.drawee.controller.AbstractDraweeController
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.upload.mediaDetails.knownAudioFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import java.io.File
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class UploadListThumbnailTest {
    private lateinit var activity: Activity

    // File checks wait here until the test runs them, like a background thread that is not done yet
    private val fileChecks = mutableListOf<Runnable>()
    private val defaultFileChecks = uploadFileChecks

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        Fresco.initialize(activity)
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("wav", "audio/x-wav")
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("jpg", "image/jpeg")
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("mp4", "video/mp4")
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("webm", "video/webm")
        uploadFileChecks = Executor { fileChecks.add(it) }
    }

    @After
    fun tearDown() {
        uploadFileChecks = defaultFileChecks
    }

    @Test
    fun webmRowDoesNotOpenTheFileWhileTheListIsDrawn() {
        val path = soundOnlyWebm("drawn")
        val holder = pendingRow()

        holder.bind(upload("file:///data/CommonsContributions/drawn.webm"))

        assertNull(knownAudioFile("video/webm", path))
        assertTrue(holder.itemImage.hierarchy.hasPlaceholderImage())

        runFileChecks()

        assertEquals(true, knownAudioFile("video/webm", path))
    }

    @Test
    fun webmRowIsNotCheckedAgainOnceTheAnswerIsKnown() {
        soundOnlyWebm("known")
        val holder = pendingRow()
        holder.bind(upload("file:///data/CommonsContributions/known.webm"))
        runFileChecks()

        holder.bind(upload("file:///data/CommonsContributions/known.webm"))

        assertTrue(fileChecks.isEmpty())
    }

    @Test
    fun reusedRowIgnoresTheCheckOfItsPreviousFile() {
        val holder = pendingRow()
        soundOnlyWebm("reused")
        holder.bind(upload("file:///data/CommonsContributions/reused.webm"))

        holder.bind(upload("file:///data/CommonsContributions/photo.jpg"))
        runFileChecks()

        assertFalse(holder.itemImage.hierarchy.hasPlaceholderImage())
    }

    @Test
    fun pendingAudioUploadShowsAnIconInsteadOfABlankThumbnail() {
        val holder = pendingRow()

        holder.bind(upload("file:///data/CommonsContributions/recording.wav"))

        assertTrue(holder.itemImage.hierarchy.hasPlaceholderImage())
    }

    @Test
    fun pendingPhotoUploadShowsThePhotoWithoutAnIcon() {
        val holder = pendingRow()

        holder.bind(upload("file:///data/CommonsContributions/photo.jpg"))

        assertFalse(holder.itemImage.hierarchy.hasPlaceholderImage())
    }

    @Test
    fun pendingVideoUploadHasTheVideoIconWhileItsFrameLoads() {
        val holder = pendingRow()

        holder.bind(upload("file:///data/CommonsContributions/clip.mp4"))

        assertTrue(holder.itemImage.hierarchy.hasPlaceholderImage())
    }

    @Test
    fun failedAudioUploadShowsAnIconInsteadOfABlankThumbnail() {
        val row = LayoutInflater.from(activity).inflate(R.layout.item_failed_upload, null, false)
        val holder = FailedUploadsAdapter.ViewHolder(row)

        holder.itemImage.showUploadThumbnail(upload("file:///data/CommonsContributions/recording.wav"))

        assertTrue(holder.itemImage.hierarchy.hasPlaceholderImage())
    }

    @Test
    fun reusedRowDropsThePreviousPictureWhenTheUploadHasNoFile() {
        val holder = pendingRow()
        holder.bind(upload("file:///data/CommonsContributions/photo.jpg"))
        val photoRequest = requestId(holder)

        holder.bind(upload(null))

        assertNotEquals(photoRequest, requestId(holder))
    }

    // The path as the row gets it from the upload, which on Windows has backslashes
    private fun soundOnlyWebm(name: String): String {
        val path = File("/data/CommonsContributions/$name.webm").path
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO, "yes")
        return path
    }

    // Runs the waiting file checks, then what they post back to the UI thread
    private fun runFileChecks() {
        val checks = fileChecks.toList()
        fileChecks.clear()
        checks.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    // Fresco reuses the controller object, but gives it a new id for each new image
    private fun requestId(holder: PendingUploadsAdapter.ViewHolder): String =
        (holder.itemImage.controller as AbstractDraweeController<*, *>).id

    private fun pendingRow(): PendingUploadsAdapter.ViewHolder =
        PendingUploadsAdapter.ViewHolder(
            LayoutInflater.from(activity).inflate(R.layout.item_pending_upload, null, false),
        )

    // Like a new upload: the type is not saved, only the app copy of the file, which keeps its extension
    private fun upload(localUri: String?) =
        Contribution(
            media = Media(pageId = "list-test", filename = "List test"),
            pageId = "list-test",
            state = Contribution.STATE_IN_PROGRESS,
            localUri = localUri?.let { Uri.parse(it) },
        )
}
