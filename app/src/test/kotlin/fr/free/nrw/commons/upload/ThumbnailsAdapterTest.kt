package fr.free.nrw.commons.upload

import android.app.Activity
import android.net.Uri
import android.view.View
import android.webkit.MimeTypeMap
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ImageRequest
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.filepicker.UploadableFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class ThumbnailsAdapterTest {
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: ThumbnailsAdapter
    private val uploadableFiles =
        mutableListOf(
            UploadableFile(File("first.jpg")),
            UploadableFile(File("second.jpg")),
            UploadableFile(File("third.jpg")),
        )

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        adapter = ThumbnailsAdapter { 0 }
        adapter.uploadableFiles = uploadableFiles

        recyclerView = RecyclerView(activity)
        recyclerView.layoutManager =
            LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false)
        recyclerView.itemAnimator = null
        recyclerView.adapter = adapter
        activity.setContentView(recyclerView)
        layoutRecyclerView()
    }

    @Test
    fun testDeleteThumbnailAfterEarlierThumbnailRemoved() {
        var deletedPosition = -1
        adapter.onThumbnailDeletedListener =
            ThumbnailsAdapter.OnThumbnailDeletedListener { deletedPosition = it }

        // Remove the first file the same way UploadActivity.onUploadMediaDeleted does
        uploadableFiles.removeAt(0)
        adapter.notifyItemRemoved(0)
        layoutRecyclerView()

        // The last thumbnail was at position 2 before the removal, and is at 1 now
        val viewHolder =
            recyclerView.findViewHolderForAdapterPosition(1) as ThumbnailsAdapter.ViewHolder
        viewHolder.binding.icCross.performClick()

        assertEquals(1, deletedPosition)
    }

    @Test
    fun testAudioThumbnailShowsIconAndPictureDoesNot() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("ogg", "audio/ogg")
        uploadableFiles.add(UploadableFile(File("recording.ogg")))
        adapter.notifyItemInserted(3)
        layoutRecyclerView()

        val picture = recyclerView.findViewHolderForAdapterPosition(0) as ThumbnailsAdapter.ViewHolder
        val audio = recyclerView.findViewHolderForAdapterPosition(3) as ThumbnailsAdapter.ViewHolder
        val pictureThumbnail = picture.binding.ivThumbnail
        val audioThumbnail = audio.binding.ivThumbnail
        assertTrue(pictureThumbnail.drawable == null)
        assertTrue(audioThumbnail.drawable != null)
    }

    @OptIn(DelicateCoilApi::class)
    @Test
    fun videoThumbnailRequestsAFrameFromTheVideoFile() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("mp4", "video/mp4")
        val originalLoader = SingletonImageLoader.get(recyclerView.context)
        val imageLoader = Mockito.mock(ImageLoader::class.java)
        SingletonImageLoader.setUnsafe(imageLoader)
        try {
            uploadableFiles.add(UploadableFile(File("clip.mp4")))
            val holder = recyclerView.findViewHolderForAdapterPosition(0) as ThumbnailsAdapter.ViewHolder
            holder.bind(3)

            val request = ArgumentCaptor.forClass(ImageRequest::class.java)
            Mockito.verify(imageLoader).enqueue(request.capture())
            assertEquals(Uri.fromFile(File("clip.mp4")), request.value.data)
        } finally {
            SingletonImageLoader.setUnsafe(originalLoader)
        }
    }

    @Test
    fun testVisitedThumbnailsAreClickableAndLockedThumbnailsStayDisabled() {
        var clickedPosition = -1
        adapter.onThumbnailClickedListener =
            ThumbnailsAdapter.OnThumbnailClickedListener { clickedPosition = it }
        adapter.furthestReachedPosition = 1
        adapter.notifyDataSetChanged()
        layoutRecyclerView()

        val firstHolder = recyclerView.findViewHolderForAdapterPosition(0) as ThumbnailsAdapter.ViewHolder
        val secondHolder = recyclerView.findViewHolderForAdapterPosition(1) as ThumbnailsAdapter.ViewHolder
        val thirdHolder = recyclerView.findViewHolderForAdapterPosition(2) as ThumbnailsAdapter.ViewHolder

        assertTrue(firstHolder.binding.rlContainer.isEnabled)
        assertTrue(secondHolder.binding.rlContainer.isEnabled)
        assertFalse(thirdHolder.binding.rlContainer.isEnabled)

        // Clicking current position (0) or locked position (2) must not trigger navigation
        firstHolder.binding.rlContainer.performClick()
        assertEquals(-1, clickedPosition)
        thirdHolder.binding.rlContainer.performClick()
        assertEquals(-1, clickedPosition)

        // Clicking visited position (1) triggers the click callback
        secondHolder.binding.rlContainer.performClick()
        assertEquals(1, clickedPosition)
    }

    private fun layoutRecyclerView() {
        val spec = View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY)
        recyclerView.measure(spec, spec)
        recyclerView.layout(0, 0, 1000, 1000)
    }
}
