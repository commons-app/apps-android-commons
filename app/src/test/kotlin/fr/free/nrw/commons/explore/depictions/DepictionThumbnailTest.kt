package fr.free.nrw.commons.explore.depictions

import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = TestCommonsApplication::class)
class DepictionThumbnailTest {
    private lateinit var imageView: ImageView
    private lateinit var originalLoader: ImageLoader
    private lateinit var imageLoader: ImageLoader

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<TestCommonsApplication>()
        imageView = ImageView(context)
        originalLoader = SingletonImageLoader.get(context)
        imageLoader = Mockito.mock(ImageLoader::class.java)
        SingletonImageLoader.setUnsafe(imageLoader)
    }

    @After
    fun tearDown() {
        SingletonImageLoader.setUnsafe(originalLoader)
    }

    @Test
    fun missingThumbnailReplacesRecycledImageWithCenteredIcon() {
        imageView.loadSquareThumbnail("https://example.org/photo.jpg", R.drawable.commons)
        imageView.loadSquareThumbnail(null, R.drawable.commons)

        assertNotNull(imageView.drawable)
        assertEquals(ImageView.ScaleType.CENTER_INSIDE, imageView.scaleType)
        imageView.loadSquareThumbnail("null", R.drawable.commons)
        assertNotNull(imageView.drawable)
        Mockito.verify(imageLoader, Mockito.times(1)).enqueue(Mockito.any(ImageRequest::class.java))
    }

    @Test
    fun successfulThumbnailIsCroppedButErrorsKeepTheIconCentered() {
        imageView.loadSquareThumbnail("https://example.org/photo.jpg", R.drawable.ic_wikidata_logo_24dp)
        val request = ArgumentCaptor.forClass(ImageRequest::class.java)
        Mockito.verify(imageLoader).enqueue(request.capture())
        assertEquals("https://example.org/photo.jpg", request.value.data)
        assertEquals(ImageView.ScaleType.CENTER_INSIDE, imageView.scaleType)

        assertNotNull(request.value.listener)
        request.value.listener?.onSuccess(request.value, Mockito.mock(SuccessResult::class.java))
        assertEquals(ImageView.ScaleType.CENTER_CROP, imageView.scaleType)
        request.value.listener?.onError(request.value, Mockito.mock(ErrorResult::class.java))
        assertEquals(ImageView.ScaleType.CENTER_INSIDE, imageView.scaleType)
    }
}
