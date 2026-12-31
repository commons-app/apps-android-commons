package fr.free.nrw.commons.media

import android.os.Bundle
import android.util.Size
import android.view.LayoutInflater
import android.view.View
import androidx.core.os.BundleCompat
import androidx.test.core.app.ApplicationProvider
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.imagepipeline.image.ImageInfo
import com.facebook.soloader.SoLoader
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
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
import org.junit.Assert.assertFalse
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
        SoLoader.setInTestMode()
        Fresco.initialize(ApplicationProvider.getApplicationContext())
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
        fragment.imageInfoCache = mock<ImageInfo>()
        whenever(fragment.imageInfoCache!!.width).thenReturn(400)
        whenever(fragment.imageInfoCache!!.height).thenReturn(300)
        fragment.savePictureSize(savedState)

        // After the switch the picture hasn't loaded yet
        fragment.imageInfoCache = null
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
    fun updateAspectRatioSkipsZeroScrollWidthAndUnmeasuredFrameLayout() {
        fragment.restoredPictureSize = Size(400, 300)
        fragment.frameLayoutHeight = 0
        val heightBefore = fragment.binding.mediaDetailImageViewSpacer.layoutParams.height

        fragment.updateAspectRatio(scrollWidth = 0)

        assertEquals(heightBefore, fragment.binding.mediaDetailImageViewSpacer.layoutParams.height)

        fragment.updateAspectRatio(scrollWidth = 800)

        assertEquals(600, fragment.binding.mediaDetailImageViewSpacer.layoutParams.height)
        assertEquals(600, fragment.binding.mediaDetailMediaContainer.layoutParams.height)
    }

    @Test
    fun onSaveInstanceStateSavesMediaAndOnResumeFallsBackToRestoredMedia() {
        val originalMedia =
            Media(
                filename = "File:Restored.jpg",
                thumbUrl = "https://example.org/thumb.jpg",
            )
        fragment.media = originalMedia
        val savedState = Bundle()

        fragment.onSaveInstanceState(savedState)

        val parceled = BundleCompat.getParcelable(savedState, "media", Media::class.java)
        assertEquals("File:Restored.jpg", parceled?.filename)

        val emptyProvider = mock<MediaDetailProvider>()
        whenever(emptyProvider.getMediaAtPosition(0)).thenReturn(null)
        fragment.media = null
        fragment.restoredMedia = parceled
        fragment.detailProvider = emptyProvider
        fragment.applicationKvStore = mock()

        fragment.onResume()

        assertEquals("File:Restored.jpg", fragment.media?.filename)
    }

    @Test
    fun refreshMediaFromProviderIfNeededBindsMediaOnceProviderLoads() {
        val loadedMedia = Media(filename = "File:LoadedLater.jpg")
        val provider = mock<MediaDetailProvider>()
        whenever(provider.getMediaAtPosition(0)).thenReturn(loadedMedia)
        fragment.media = null
        fragment.restoredMedia = null
        fragment.detailProvider = provider
        fragment.applicationKvStore = mock()

        fragment.refreshMediaFromProviderIfNeeded()

        assertEquals("File:LoadedLater.jpg", fragment.media?.filename)
    }

    @Test
    fun refreshMediaFromProviderIfNeededRebindsWhenProviderReturnsDifferentItem() {
        val oldMedia = Media(filename = "File:Example.jpg")
        val newMedia =
            Media(
                filename = "File:Replaced.jpg",
                categories = emptyList(),
                captions = mapOf("en" to "New caption"),
                descriptions = mapOf(Locale.getDefault().language to ""),
                mediaType = MediaType.IMAGE,
            )
        val provider = mock<MediaDetailProvider>()
        whenever(provider.getMediaAtPosition(0)).thenReturn(newMedia)
        whenever(mediaDataExtractor.refresh(newMedia)).thenReturn(Single.just(newMedia))
        whenever(mediaDataExtractor.getCurrentWikiText("File:Replaced.jpg"))
            .thenReturn(Single.just("[[Category:Replaced]]"))
        whenever(mediaDataExtractor.checkDeletionRequestExists(newMedia))
            .thenReturn(Single.just(false))
        whenever(mediaDataExtractor.fetchDiscussion(newMedia))
            .thenReturn(Single.just("New discussion"))
        whenever(mediaDataExtractor.fetchDepictionIdsAndLabels(newMedia))
            .thenReturn(Single.just(emptyList()))

        fragment.media = oldMedia
        fragment.restoredMedia = oldMedia
        fragment.restoredPictureSize = Size(400, 300)
        fragment.fileWasDeletedFromCommons = true
        fragment.binding.captionLayout.visibility = View.GONE
        fragment.detailProvider = provider
        fragment.applicationKvStore = mock()
        layOutPage()

        fragment.refreshMediaFromProviderIfNeeded()

        assertEquals("File:Replaced.jpg", fragment.media?.filename)
        assertNull(fragment.restoredMedia)
        assertFalse(fragment.fileWasDeletedFromCommons)
        assertNull(fragment.restoredPictureSize)
        assertEquals(View.VISIBLE, fragment.binding.captionLayout.visibility)
        assertEquals(
            newMedia.displayTitle,
            fragment.binding.mediaDetailTitle.text
                .toString(),
        )
        verify(mediaDataExtractor).refresh(newMedia)
        assertEquals(emptyList<Throwable>(), rxErrors)
    }

    @Test
    fun refreshMediaFromProviderIfNeededConfirmsWithoutRebindingWhenFilenameMatches() {
        val restoredItem = Media(filename = "File:Example.jpg")
        val providerItem = Media(filename = "File:Example.jpg")
        val provider = mock<MediaDetailProvider>()
        whenever(provider.getMediaAtPosition(0)).thenReturn(providerItem)

        fragment.media = restoredItem
        fragment.restoredMedia = restoredItem
        fragment.detailProvider = provider
        fragment.applicationKvStore = mock()
        layOutPage()

        fragment.refreshMediaFromProviderIfNeeded()

        assertNull(fragment.restoredMedia)
        assertSame(restoredItem, fragment.media)
        verify(mediaDataExtractor, never()).refresh(any())
    }

    private fun layOutPage() {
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
