package fr.free.nrw.commons.media

import android.graphics.Bitmap
import android.os.Bundle
import android.util.Size
import android.view.LayoutInflater
import android.view.View
import coil3.Image
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.request.Disposable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.MediaDataExtractor
import fr.free.nrw.commons.MediaType
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentMediaDetailBinding
import fr.free.nrw.commons.explore.SearchActivity
import io.reactivex.Single
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.util.Locale

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class MediaDetailLoadingTest {
    private lateinit var fragment: MediaDetailFragment
    private lateinit var mediaDataExtractor: MediaDataExtractor
    private val media: Media = mock()

    // Errors thrown while showing a loaded detail would otherwise be swallowed by RxJava
    private val rxErrors = mutableListOf<Throwable>()

    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxJavaPlugins.setErrorHandler { rxErrors.add(it) }

        val activity = Robolectric.buildActivity(SearchActivity::class.java).create().get()
        fragment = MediaDetailFragment()
        activity.supportFragmentManager
            .beginTransaction()
            .add(fragment, null)
            .commitNowAllowingStateLoss()
        // The real layout, so loaded details can really be shown
        val binding = FragmentMediaDetailBinding.inflate(LayoutInflater.from(activity))
        Whitebox.setInternalState(fragment, "_binding", binding)
        Whitebox.setInternalState(fragment, "media", media)

        whenever(media.filename).thenReturn("File:Example.jpg")
        whenever(media.mediaType).thenReturn(MediaType.IMAGE)
        whenever(media.descriptions).thenReturn(mapOf(Locale.getDefault().language to ""))
        mediaDataExtractor = mock()
        whenever(mediaDataExtractor.refresh(media)).thenReturn(Single.just(media))
        whenever(mediaDataExtractor.getCurrentWikiText("File:Example.jpg"))
            .thenReturn(Single.just("[[Category:Example]]"))
        whenever(mediaDataExtractor.checkDeletionRequestExists(media)).thenReturn(Single.just(false))
        whenever(mediaDataExtractor.fetchDiscussion(media)).thenReturn(Single.just("A discussion"))
        whenever(mediaDataExtractor.fetchDepictionIdsAndLabels(media)).thenReturn(Single.just(emptyList()))
        fragment.mediaDataExtractor = mediaDataExtractor
    }

    @After
    fun tearDown() {
        RxJavaPlugins.reset()
        RxAndroidPlugins.reset()
    }

    @Test
    fun detailsAreNotLoadedAgainRightAfterARecreate() {
        // Opening the file loads its details
        fragment.displayMediaDetails()
        // Right after a dark/light mode switch, the details loaded before are shown again
        fragment.showSavedDetailsOnce = true
        fragment.displayMediaDetails()
        verifyDetailsLoaded(times = 1)

        // Any later time the page shows its details, they are loaded fresh, like before
        fragment.displayMediaDetails()
        verifyDetailsLoaded(times = 2)
        assertEquals(emptyList<Throwable>(), rxErrors)
    }

    @Test
    fun detailsAreLoadedAgainAfterARecreateWhenAnEditWasStarted() {
        fragment.displayMediaDetails()

        // The user starts changing the depictions, then switches dark/light mode
        fragment.onDepictionsEditButtonClicked()
        fragment.showSavedDetailsOnce = true
        fragment.displayMediaDetails()

        // The details shown before the edit may be out of date, so they are loaded again
        verifyDetailsLoaded(times = 2)
        assertEquals(emptyList<Throwable>(), rxErrors)
    }

    @Test
    fun pictureSpaceIsKeptAfterARecreate() {
        // A 4:3 picture was shown before the dark/light mode switch
        val savedState = Bundle()
        fragment.cachedImageWidth = 400
        fragment.cachedImageHeight = 300
        fragment.savePictureSize(savedState)

        // After the switch the picture hasn't loaded yet
        fragment.cachedImageWidth = 0
        fragment.cachedImageHeight = 0
        fragment.restorePictureSize(savedState)
        layOutPage()
        fragment.keepPictureSpace(scrollWidth = 800)

        assertEquals(600, fragment.binding.mediaDetailImageViewSpacer.layoutParams.height)
        assertEquals(600, fragment.binding.mediaDetailMediaContainer.layoutParams.height)
    }

    @Test
    fun pictureSizeOfAnotherFileIsNotUsed() {
        fragment.restoredPictureSize = Size(400, 300)
        fragment.restoredPictureFilename = "File:Other.jpg"

        val heightBefore = fragment.binding.mediaDetailImageViewSpacer.layoutParams.height
        layOutPage()
        fragment.keepPictureSpace(scrollWidth = 800)

        assertEquals(heightBefore, fragment.binding.mediaDetailImageViewSpacer.layoutParams.height)
        assertNull(fragment.restoredPictureSize)
    }

    @Test
    fun missingImageUrlDoesNotLeaveLoadingProgressVisible() {
        whenever(media.mediaType).thenReturn(MediaType.IMAGE)
        whenever(media.imageUrl).thenReturn(null)
        whenever(media.thumbUrl).thenReturn(null)

        fragment.setupImageView(media)

        assertEquals(View.GONE, fragment.binding.mediaDetailImageProgressBar.visibility)
    }

    @Test
    fun thumbnailSuccessAndFullFailureKeepThumbnailAndItsSize() {
        layOutPage()
        withRequests { thumbnail, full ->
            val image = image(400, 300)
            thumbnail.succeed(image)

            assertEquals(View.GONE, fragment.binding.mediaDetailImageProgressBar.visibility)
            assertEquals(600, fragment.binding.mediaDetailMediaContainer.layoutParams.height)
            assertSame(image, full.placeholder())
            assertSame(image, full.error())

            full.fail()
            assertEquals(600, fragment.binding.mediaDetailImageViewSpacer.layoutParams.height)
            assertSame(image, full.error())
        }
    }

    @Test
    fun fullSuccessUsesResultDimensionsAndIgnoresLateThumbnail() {
        layOutPage()
        withRequests { thumbnail, full ->
            full.succeed(image(800, 600))
            thumbnail.succeed(image(400, 200))

            assertEquals(View.GONE, fragment.binding.mediaDetailImageProgressBar.visibility)
            assertEquals(800, fragment.cachedImageWidth)
            assertEquals(600, fragment.cachedImageHeight)
            assertEquals(600, fragment.binding.mediaDetailMediaContainer.layoutParams.height)
        }
    }

    @Test
    fun bothImageFailuresRevealFixedHeight() {
        fragment.requireActivity().setContentView(fragment.binding.root)
        layOutPage()
        withRequests { thumbnail, full ->
            full.fail()
            thumbnail.fail()

            assertEquals(View.GONE, fragment.binding.mediaDetailImageProgressBar.visibility)
            assertEquals(
                fragment.resources.getDimensionPixelSize(fr.free.nrw.commons.R.dimen.dimen_250),
                fragment.binding.mediaDetailMediaContainer.layoutParams.height,
            )
        }
    }

    @Test
    fun callbacksAfterViewDestructionDoNotTouchTheView() {
        withRequests { thumbnail, full ->
            val progress = fragment.binding.mediaDetailImageProgressBar
            fragment.javaClass.getDeclaredField("_binding").apply {
                isAccessible = true
                set(fragment, null)
            }
            thumbnail.succeed(image(400, 300))
            full.fail()
            assertEquals(View.VISIBLE, progress.visibility)
            assertEquals(0, fragment.cachedImageWidth)
        }
    }

    @Test
    fun obsoleteThumbnailCannotOverwriteNewRequest() {
        withRequests { thumbnail, _ ->
            whenever(media.thumbUrl).thenReturn(null)
            whenever(media.imageUrl).thenReturn(null)
            fragment.setupImageView(media)
            thumbnail.succeed(image(400, 300))
            assertEquals(0, fragment.cachedImageWidth)
        }
    }

    private fun withRequests(test: (ImageRequest, ImageRequest) -> Unit) {
        val loader = mock<ImageLoader>()
        val originalLoader = SingletonImageLoader.get(fragment.requireContext())
        val requests = mutableListOf<ImageRequest>()
        whenever(loader.enqueue(any())).thenAnswer {
            requests.add(it.getArgument(0))
            mock<Disposable>()
        }
        SingletonImageLoader.setUnsafe(loader)
        try {
            whenever(media.mediaType).thenReturn(MediaType.IMAGE)
            whenever(media.imageUrl).thenReturn("https://example.org/full.jpg")
            whenever(media.thumbUrl).thenReturn("https://example.org/thumb.jpg")
            fragment.setupImageView(media)
            assertEquals(2, requests.size)
            assertEquals("https://example.org/thumb.jpg", requests[0].data)
            assertEquals("https://example.org/full.jpg", requests[1].data)
            test(requests[0], requests[1])
        } finally {
            SingletonImageLoader.setUnsafe(originalLoader)
        }
    }

    private fun image(
        width: Int,
        height: Int,
    ): Image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).asImage()

    private fun ImageRequest.succeed(image: Image) {
        val result = mock<SuccessResult>()
        whenever(result.image).thenReturn(image)
        listener?.onSuccess(this, result)
    }

    private fun ImageRequest.fail() {
        listener?.onError(this, mock<ErrorResult>())
    }

    private fun layOutPage() {
        fragment.frameLayoutHeight = 2000
        // Compose views can only be measured when attached to a window
        fragment.binding.fileUsagesComposeView.visibility = View.GONE
        val root = fragment.binding.root
        root.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 800, 2000)
    }

    private fun verifyDetailsLoaded(times: Int) {
        verify(mediaDataExtractor, times(times)).refresh(media)
        verify(mediaDataExtractor, times(times)).getCurrentWikiText("File:Example.jpg")
        verify(mediaDataExtractor, times(times)).checkDeletionRequestExists(media)
        verify(mediaDataExtractor, times(times)).fetchDiscussion(media)
        verify(mediaDataExtractor, times(times)).fetchDepictionIdsAndLabels(media)
    }
}
