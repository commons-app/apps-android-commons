package fr.free.nrw.commons.upload

import android.app.Activity
import android.net.Uri
import android.view.LayoutInflater
import android.webkit.MimeTypeMap
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.drawee.controller.AbstractDraweeController
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.Contribution
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class UploadListThumbnailTest {
    private lateinit var activity: Activity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        Fresco.initialize(activity)
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("wav", "audio/x-wav")
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("jpg", "image/jpeg")
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("mp4", "video/mp4")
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
