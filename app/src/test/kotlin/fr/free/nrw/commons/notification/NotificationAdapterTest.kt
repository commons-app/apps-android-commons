package fr.free.nrw.commons.notification

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ImageRequest
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.notification.models.Notification
import fr.free.nrw.commons.notification.models.NotificationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = TestCommonsApplication::class)
class NotificationAdapterTest {
    @Test
    fun networkThumbnailLoadsAndIsClearedWhenTheRowIsReused() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val originalLoader = SingletonImageLoader.get(activity)
        val imageLoader = Mockito.mock(ImageLoader::class.java)
        SingletonImageLoader.setUnsafe(imageLoader)
        try {
            val notification =
                Notification(
                    NotificationType.UNKNOWN,
                    "message",
                    "today",
                    "",
                    "https://example.org/icon.jpg",
                    "1",
                )
            val adapter = NotificationAdapter { }
            adapter.items = listOf(notification)
            val holder = adapter.onCreateViewHolder(FrameLayout(activity), adapter.getItemViewType(0))
            adapter.onBindViewHolder(holder, 0)
            val request = ArgumentCaptor.forClass(ImageRequest::class.java)
            Mockito.verify(imageLoader).enqueue(request.capture())
            assertEquals(notification.iconUrl, request.value.data)

            notification.iconUrl = ""
            adapter.onBindViewHolder(holder, 0)
            val thumbnail = holder.itemView.findViewById<ImageView>(R.id.thumbnail)
            assertEquals(View.GONE, thumbnail.visibility)
            assertNull(thumbnail.drawable)
        } finally {
            SingletonImageLoader.setUnsafe(originalLoader)
        }
    }
}
