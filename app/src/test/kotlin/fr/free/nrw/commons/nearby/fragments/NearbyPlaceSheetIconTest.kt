package fr.free.nrw.commons.nearby.fragments

import android.app.Activity
import android.view.LayoutInflater
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.BottomSheetDetailsBinding
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.Place
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = TestCommonsApplication::class)
class NearbyPlaceSheetIconTest {
    private lateinit var binding: BottomSheetDetailsBinding
    private lateinit var sheet: NearbyPlaceSheet
    private lateinit var originalLoader: ImageLoader
    private lateinit var imageLoader: ImageLoader

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        binding = BottomSheetDetailsBinding.inflate(LayoutInflater.from(activity))
        sheet = NearbyPlaceSheet(binding, false, Mockito.mock(NearbyPlaceSheet.Callbacks::class.java))
        originalLoader = SingletonImageLoader.get(activity)
        imageLoader = Mockito.mock(ImageLoader::class.java)
        SingletonImageLoader.setUnsafe(imageLoader)
    }

    @After
    fun tearDown() {
        SingletonImageLoader.setUnsafe(originalLoader)
    }

    @Test
    fun synchronousCacheHitDoesNotLeaveImageSpinning() {
        Mockito.`when`(imageLoader.enqueue(any(ImageRequest::class.java))).thenAnswer {
            val request = it.getArgument<ImageRequest>(0)
            request.listener?.onSuccess(request, Mockito.mock(SuccessResult::class.java))
            null
        }

        sheet.bindPlaceIcon(place("photo.jpg"))

        assertNull(binding.icon.animation)
    }

    @Test
    fun missingImageClearsPreviousAnimationAndClickListener() {
        sheet.bindPlaceIcon(place("photo.jpg"))
        assertNotNull(binding.icon.animation)
        sheet.bindPlaceIcon(place(""))

        assertNull(binding.icon.animation)
        assertNotNull(binding.icon.drawable)
        assertFalse(binding.icon.hasOnClickListeners())
    }

    private fun place(image: String) =
        Place().apply {
            pic = image
            label = Label.BUILDING
        }
}
