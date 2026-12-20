package fr.free.nrw.commons.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.View
import android.widget.Toast
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.request.Disposable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.customselector.model.CallbackStatus
import fr.free.nrw.commons.customselector.model.Image
import fr.free.nrw.commons.customselector.model.Result
import io.reactivex.Single
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.runBlocking
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowToast
import java.lang.reflect.Field

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ZoomableActivityUnitTests {
    private lateinit var context: Context
    private lateinit var activity: ZoomableActivity
    private lateinit var viewModelField: Field
    private lateinit var image: Image

    @Mock
    private lateinit var uri: Uri

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        context = ApplicationProvider.getApplicationContext()
        val intent = Intent().setData(uri)
        activity = Robolectric.buildActivity(ZoomableActivity::class.java, intent).create().get()

        image = Image(1, "image", uri, "abc/abc", 1, "bucket1")

        Whitebox.setInternalState(activity, "images", arrayListOf(image))
        Whitebox.setInternalState(activity, "selectedImages", arrayListOf(image))

        viewModelField = activity.javaClass.getDeclaredField("viewModel")
        viewModelField.isAccessible = true
    }

    @Test
    @Throws(Exception::class)
    fun checkActivityNotNull() {
        Assert.assertNotNull(activity)
    }

    /**
     * Test handleResult.
     */
    @Test
    fun testHandleResult() {
        val func = activity.javaClass.getDeclaredMethod("handleResult", Result::class.java)
        func.isAccessible = true
        func.invoke(activity, Result(CallbackStatus.SUCCESS, arrayListOf()))
        Assert.assertTrue(activity.isFinishing)
    }

    /**
     * Test onLeftSwiped.
     */
    @Test
    fun testOnLeftSwiped() {
        val func = activity.javaClass.getDeclaredMethod("onLeftSwiped", Boolean::class.java)
        func.isAccessible = true
        func.invoke(activity, true)

        Whitebox.setInternalState(activity, "images", arrayListOf(image, image))
        Whitebox.setInternalState(activity, "position", 0)
        func.invoke(activity, true)

        func.invoke(activity, false)
    }

    /**
     * Test onRightSwiped.
     */
    @Test
    fun testOnRightSwiped() {
        val func = activity.javaClass.getDeclaredMethod("onRightSwiped", Boolean::class.java)
        func.isAccessible = true
        func.invoke(activity, true)

        Whitebox.setInternalState(activity, "images", arrayListOf(image, image))
        Whitebox.setInternalState(activity, "position", 1)
        func.invoke(activity, true)

        func.invoke(activity, false)
    }

    /**
     * Test onUpSwiped.
     */
    @Test
    fun testOnUpSwiped() {
        val func = activity.javaClass.getDeclaredMethod("onUpSwiped")
        func.isAccessible = true
        func.invoke(activity)
    }

    /**
     * Test onDownSwiped.
     */
    @Test
    fun testOnDownSwiped() {
        val func = activity.javaClass.getDeclaredMethod("onDownSwiped")
        func.isAccessible = true
        func.invoke(activity)
    }

    @Test
    fun testShowShortToastShowsTheGivenMessage() {
        val func = activity.javaClass.getDeclaredMethod("showShortToast", Int::class.java)
        func.isAccessible = true
        func.invoke(activity, R.string.image_selected)

        Assert.assertEquals(activity.getString(R.string.image_selected), ShadowToast.getTextOfLatestToast())
        Assert.assertEquals(Toast.LENGTH_SHORT, ShadowToast.getLatestToast().duration)
    }

    /**
     * Test onBackPressed.
     */
    @Test
    fun testOnBackPressed() {
        activity.onBackPressedDispatcher.onBackPressed()
    }

    @Test
    fun testFailedImageHidesLoadingCircle() {
        val originalLoader = SingletonImageLoader.get(activity)
        val loader = mock<ImageLoader>()
        val requests = mutableListOf<ImageRequest>()
        whenever(loader.enqueue(any())).thenAnswer {
            requests.add(it.getArgument(0))
            mock<Disposable>()
        }
        SingletonImageLoader.setUnsafe(loader)
        try {
            val func = activity.javaClass.getDeclaredMethod("init", Uri::class.java)
            func.isAccessible = true
            func.invoke(activity, Uri.parse("content://example/image.jpg"))
            val request = requests.single()
            val loadingCircle = activity.findViewById<View>(R.id.zoom_progress_bar)
            val metrics = activity.resources.displayMetrics
            val zoom = activity.findViewById<com.github.chrisbanes.photoview.PhotoView>(R.id.zoomable).maximumScale
            val size = (maxOf(metrics.widthPixels, metrics.heightPixels) * zoom).toInt().coerceIn(1, 4096)
            Assert.assertEquals(Size(size, size), runBlocking { request.sizeResolver.size() })

            request.listener!!.onStart(request)
            Assert.assertEquals(View.VISIBLE, loadingCircle.visibility)
            val result = mock<SuccessResult>()
            whenever(result.image).thenReturn(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).asImage())
            request.listener!!.onSuccess(request, result)
            Assert.assertEquals(View.GONE, loadingCircle.visibility)

            request.listener!!.onStart(request)
            request.listener!!.onError(request, mock<ErrorResult>())
            Assert.assertEquals(View.GONE, loadingCircle.visibility)
            Assert.assertEquals(
                activity.getString(R.string.error_loading_images),
                ShadowToast.getTextOfLatestToast(),
            )
        } finally {
            SingletonImageLoader.setUnsafe(originalLoader)
        }
    }

    @Test
    fun testInitWithMissingUriDoesNotCrash() {
        val func = activity.javaClass.getDeclaredMethod("init", Uri::class.java)
        func.isAccessible = true
        func.invoke(activity, null)
        Assert.assertEquals(
            View.GONE,
            activity.findViewById<View>(R.id.zoom_progress_bar).visibility,
        )
    }

    @Test
    fun testHandleResultCoercesDeletedImagePosition() {
        val func = activity.javaClass.getDeclaredMethod("handleResult", Result::class.java)
        func.isAccessible = true
        Whitebox.setInternalState(activity, "position", 99)
        Whitebox.setInternalState(activity, "bucketId", 1L)

        func.invoke(activity, Result(CallbackStatus.SUCCESS, arrayListOf(image)))

        val position = Whitebox.getInternalState<Int>(activity, "position")
        Assert.assertEquals(0, position)
    }

    @Test
    fun testHandleResultFinishesIfFolderHasBeenEmptied() {
        val func = activity.javaClass.getDeclaredMethod("handleResult", Result::class.java)
        func.isAccessible = true
        Whitebox.setInternalState(activity, "bucketId", 42L)

        func.invoke(activity, Result(CallbackStatus.SUCCESS, arrayListOf(image)))

        Assert.assertTrue(activity.isFinishing)
    }

    @Test
    fun testSvgPreviewRequestsSharperVersionAndKeepsSmallPreviewOnFailure() {
        val originalLoader = SingletonImageLoader.get(activity)
        val loader = mock<ImageLoader>()
        val requests = mutableListOf<ImageRequest>()
        whenever(loader.enqueue(any())).thenAnswer {
            requests.add(it.getArgument(0))
            mock<Disposable>()
        }
        val mediaClient = mock<MediaClient>()
        val sharpUrl = "https://example.org/sharp.png"
        val width =
            (
                activity.resources.displayMetrics.widthPixels *
                    activity.findViewById<com.github.chrisbanes.photoview.PhotoView>(R.id.zoomable).maximumScale
            ).toInt().coerceAtMost(4096)
        whenever(mediaClient.getPreviewUrl("File:map.svg", width)).thenReturn(Single.just(sharpUrl))
        activity.mediaClient = mediaClient
        activity.intent.data = Uri.parse("https://example.org/small.png")
        activity.intent.putExtra(ZoomableActivity.ZoomableActivityConstants.SVG_FILE_NAME, "File:map.svg")
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
        SingletonImageLoader.setUnsafe(loader)
        try {
            val func = activity.javaClass.getDeclaredMethod("init", Uri::class.java)
            func.isAccessible = true
            func.invoke(activity, activity.intent.data)
            val small = requests.single()
            val result = mock<SuccessResult>()
            val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            whenever(result.image).thenReturn(bitmap.asImage())
            small.listener!!.onSuccess(small, result)

            Assert.assertEquals(2, requests.size)
            val sharp = requests[1]
            Assert.assertEquals(sharpUrl, sharp.data)
            val photoView = activity.findViewById<com.github.chrisbanes.photoview.PhotoView>(R.id.zoomable)
            photoView.layout(0, 0, 400, 400)
            photoView.setImageDrawable(BitmapDrawable(activity.resources, bitmap))
            photoView.setScale(2f, false)
            photoView.attacher.onDrag(-25f, 0f)
            val before = Matrix()
            photoView.attacher.getSuppMatrix(before)
            sharp.target!!.onSuccess(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImage())
            val after = Matrix()
            photoView.attacher.getSuppMatrix(after)
            Assert.assertEquals(before, after)
        } finally {
            SingletonImageLoader.setUnsafe(originalLoader)
            RxJavaPlugins.reset()
            RxAndroidPlugins.reset()
        }
    }

    /**
     * Test onDestroy.
     */
    @Test
    fun testOnDestroy() {
        val func = activity.javaClass.getDeclaredMethod("onDestroy")
        func.isAccessible = true
        func.invoke(activity)
    }
}
