package fr.free.nrw.commons.review

import android.content.Context
import android.os.Looper.getMainLooper
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ImageRequest
import com.nhaarman.mockitokotlin2.doNothing
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.ActivityReviewBinding
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.fakes.RoboMenu
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.shadows.ShadowAlertDialog
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ReviewActivityTest {
    private lateinit var activity: ReviewActivity

    private lateinit var menuItem: MenuItem

    private lateinit var menu: Menu

    private lateinit var context: Context

    @Mock
    private lateinit var reviewPagerAdapter: ReviewPagerAdapter

    @Mock
    var reviewPager: ReviewViewPager? = null

    var hasNonHiddenCategories: Boolean = false

    @Mock
    var reviewHelper: ReviewHelper? = null

    @Mock
    private lateinit var reviewImageFragment: ReviewImageFragment

    private lateinit var binding: ActivityReviewBinding

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)

        context = ApplicationProvider.getApplicationContext()

        OkHttpConnectionFactory.CLIENT = createTestClient()

        activity = Robolectric.buildActivity(ReviewActivity::class.java).create().get()
        binding = ActivityReviewBinding.inflate(activity.layoutInflater)

        menuItem = RoboMenuItem(null)

        menu = RoboMenu(context)
        Whitebox.setInternalState(binding, "viewPagerReview", reviewPager)
        Whitebox.setInternalState(activity, "hasNonHiddenCategories", hasNonHiddenCategories)
        Whitebox.setInternalState(activity, "reviewHelper", reviewHelper)
        Whitebox.setInternalState(activity, "reviewImageFragment", reviewImageFragment)
        Whitebox.setInternalState(activity, "reviewPagerAdapter", reviewPagerAdapter)
    }

    @Test
    @Throws(Exception::class)
    fun checkActivityNotNull() {
        Assert.assertNotNull(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testOnSupportNavigateUp() {
        activity.onSupportNavigateUp()
    }

    @Test
    @Throws(Exception::class)
    fun testSwipeToNext() {
        shadowOf(getMainLooper()).idle()
        doReturn(1, 2).`when`(reviewPager)?.currentItem
        activity.swipeToNext()
    }

    @Test
    @Throws(Exception::class)
    fun testSwipeToLastFragment() {
        shadowOf(getMainLooper()).idle()
        doReturn(3).`when`(reviewPager)?.currentItem
        val media = mock(Media::class.java)

        doReturn(mapOf<String, Boolean>("test" to false)).`when`(media).categoriesHiddenStatus
        doReturn(Single.just(media)).`when`(reviewHelper)?.getRandomMedia()
        Assert.assertNotNull(reviewHelper?.getRandomMedia())
        reviewHelper
            ?.getRandomMedia()
            ?.test()
            ?.assertValue(media)
        activity.swipeToNext()
    }

    /**
     * The category question is skipped in both directions when the image has no visible category
     */
    @Test
    fun testCategoryQuestionIsSkippedWithoutVisibleCategories() {
        val pager = activity.findViewById<ReviewViewPager>(R.id.view_pager_review)

        pager.currentItem = 1
        pager.currentItem = ReviewImageFragment.CATEGORY
        Assert.assertEquals(3, pager.currentItem)

        pager.currentItem = ReviewImageFragment.CATEGORY
        Assert.assertEquals(1, pager.currentItem)
    }

    @Test
    fun testCategoryQuestionIsShownWithVisibleCategories() {
        Whitebox.setInternalState(activity, "hasNonHiddenCategories", true)
        val pager = activity.findViewById<ReviewViewPager>(R.id.view_pager_review)

        pager.currentItem = 1
        pager.currentItem = ReviewImageFragment.CATEGORY

        Assert.assertEquals(ReviewImageFragment.CATEGORY, pager.currentItem)
    }

    /**
     * "Yes" goes over a skipped category question to the next one, not to the next image
     */
    @Test
    fun testSwipeToNextSkipsCategoryQuestion() {
        val pager = activity.findViewById<ReviewViewPager>(R.id.view_pager_review)
        pager.currentItem = 1

        activity.swipeToNext()

        Assert.assertEquals(3, pager.currentItem)
    }

    /**
     * Swiping works only while the questions are about the image which is shown
     */
    @Test
    fun testSwipingIsDisabledWhileImageLoads() {
        doReturn(Single.never<Media>()).`when`(reviewHelper)?.getRandomMedia()
        val pager = activity.findViewById<ReviewViewPager>(R.id.view_pager_review)

        activity.questionsEnabled = true
        Assert.assertTrue(pager.isSwipeEnabled)

        activity.runRandomizer()
        Assert.assertFalse(pager.isSwipeEnabled)
    }

    /**
     * The spinner goes away when the next file cannot be loaded
     */
    @Test
    fun testSpinnerStopsWhenNextFileFails() {
        doReturn(Single.error<Media>(Exception("HTTP 503"))).`when`(reviewHelper)?.getRandomMedia()
        val spinner = activity.findViewById<View>(R.id.pb_review_image)

        try {
            RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
            activity.runRandomizer()
            shadowOf(getMainLooper()).idle()
        } finally {
            RxJavaPlugins.reset()
        }

        Assert.assertEquals(View.GONE, spinner.visibility)
    }

    @Test
    @Throws(Exception::class)
    fun testFindNonHiddenCategories() {
        shadowOf(getMainLooper()).idle()
        val media = mock(Media::class.java)
        doReturn(mapOf<String, Boolean>("test" to false)).`when`(media).categoriesHiddenStatus
        doReturn(
            mock(ReviewImageFragment::class.java),
        ).`when`(reviewPagerAdapter).instantiateItem(ArgumentMatchers.any(), anyInt())
        doReturn("").`when`(media).filename
        doNothing().`when`(reviewImageFragment).disableButtons()

        var findNonHiddenCategory: Method =
            ReviewActivity::class.java.getDeclaredMethod("findNonHiddenCategories", Media::class.java)
        findNonHiddenCategory.isAccessible = true
        findNonHiddenCategory.invoke(activity, media)
    }

    /**
     * The image which is shown has the sorted categories
     */
    @Test
    fun testCategoriesAreSortedWhenImageIsShown() {
        val media = Media(filename = "File:Test.jpg", user = "Uploader")
        media.categoriesHiddenStatus = linkedMapOf("Category:Common" to false, "Category:Rare" to false)
        val sorted = linkedMapOf("Category:Rare" to false, "Category:Common" to false)
        doReturn(Observable.just(mock(MwQueryPage.Revision::class.java)))
            .`when`(reviewHelper)
            ?.getFirstRevisionOfFile("File:Test.jpg")
        doReturn(Observable.just(sorted)).`when`(reviewHelper)?.getCategoriesFromLeastUsed(media)

        val updateImage = ReviewActivity::class.java.getDeclaredMethod("updateImage", Media::class.java)
        updateImage.isAccessible = true
        try {
            RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
            updateImage.invoke(activity, media)
            shadowOf(getMainLooper()).idle()
        } finally {
            RxJavaPlugins.reset()
        }

        Assert.assertEquals(
            listOf("Category:Rare", "Category:Common"),
            media.categoriesHiddenStatus.keys.toList(),
        )
        Assert.assertTrue(activity.questionsEnabled)
    }

    @OptIn(DelicateCoilApi::class)
    @Test
    fun reviewLoadsNetworkThumbnailWithCoil() {
        val originalLoader = SingletonImageLoader.get(activity)
        val imageLoader = mock(ImageLoader::class.java)
        SingletonImageLoader.setUnsafe(imageLoader)
        try {
            val media =
                Media(filename = "File:Test.jpg", user = "Uploader", thumbUrl = "https://example.org/thumb.jpg")
            doReturn(Observable.never<MwQueryPage.Revision>())
                .`when`(reviewHelper)
                ?.getFirstRevisionOfFile("File:Test.jpg")
            doReturn(Observable.never<Map<String, Boolean>>())
                .`when`(reviewHelper)
                ?.getCategoriesFromLeastUsed(media)
            val updateImage = ReviewActivity::class.java.getDeclaredMethod("updateImage", Media::class.java)
            updateImage.isAccessible = true
            updateImage.invoke(activity, media)
            val request = ArgumentCaptor.forClass(ImageRequest::class.java)
            Mockito.verify(imageLoader).enqueue(request.capture())
            Assert.assertEquals(media.thumbUrl, request.value.data)
        } finally {
            SingletonImageLoader.setUnsafe(originalLoader)
        }
    }

    @Test
    @Throws(Exception::class)
    fun testOnDestroy() {
        Robolectric.buildActivity(ReviewActivity::class.java).create().destroy()
    }

    @Test
    @Throws(Exception::class)
    fun testShowSkipImageInfo() {
        ReviewScreenUi(activity, binding).showSkipImageInfo()
        Assert.assertEquals(
            activity.getString(R.string.skip_image_explanation),
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).message,
        )
    }

    @Test
    @Throws(Exception::class)
    fun testShowReviewImageInfo() {
        ReviewScreenUi(activity, binding).showReviewImageInfo()
        Assert.assertEquals(
            activity.getString(R.string.review_image_explanation),
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).message,
        )
    }

    @Test
    @Throws(Exception::class)
    fun testOnCreateOptionsMenu() {
        activity.onCreateOptionsMenu(menu)
    }

    @Test
    @Throws(Exception::class)
    fun testOnOptionsItemSelected() {
        activity.onOptionsItemSelected(menuItem)
    }

    @Test
    @Throws(Exception::class)
    fun testSetUpMediaDetailFragment() {
        binding.mediaDetailContainer.visibility = View.GONE
        ReviewScreenUi(activity, binding).setUpMediaDetailFragment(null)
        Assert.assertEquals(View.GONE, binding.mediaDetailContainer.visibility)
    }

    @Test
    @Throws(Exception::class)
    fun testSetUpMediaDetailOnOrientation() {
        ReviewScreenUi(activity, binding).setUpMediaDetailOnOrientation()
    }

    @Test
    @Throws(Exception::class)
    fun testOnBackPressed() {
        activity.onBackPressed()
    }

    @Test
    fun testCurrentReviewImageFragmentIsReturned() {
        doReturn(2).`when`(reviewPager)?.currentItem
        doReturn(reviewImageFragment).`when`(reviewPagerAdapter).instantiateItem(binding.viewPagerReview, 2)

        val fragment = ReviewScreenUi(activity, binding).getInstanceOfReviewImageFragment(reviewPagerAdapter)

        Assert.assertSame(reviewImageFragment, fragment)
    }
}
