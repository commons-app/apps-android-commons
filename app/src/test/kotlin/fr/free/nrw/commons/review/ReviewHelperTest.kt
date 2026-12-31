package fr.free.nrw.commons.review

import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.wikidata.GsonUtil
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResult
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.TestScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import java.util.concurrent.TimeUnit

/**
 * Test class for ReviewHelper
 */
class ReviewHelperTest {
    private val reviewInterface = mock<ReviewInterface>()
    private val mediaClient = mock<MediaClient>()
    private val reviewHelper = ReviewHelper(mediaClient, reviewInterface)

    private val mwQueryResult = mock<MwQueryResult>()
    private val mockResponse = mock<MwQueryResponse>()

    /**
     * Init mocks
     */
    @Before
    @Throws(Exception::class)
    fun setUp() {
        whenever(mockResponse.query()).thenReturn(mwQueryResult)
        whenever(reviewInterface.getRecentChanges()).thenReturn(Observable.just(mockResponse))
    }

    /**
     * Test for getting random media
     */
    @Test
    fun getRandomMedia() {
        whenever(mediaClient.checkPageExistsUsingTitle(any())).thenReturn(Single.just(false))

        val page1 = setupMedia("one.jpg")
        val page2 = setupMedia("two.jpeg")
        val page3 = setupMedia("three.png")
        val ignored = setupMedia("ignored.txt")
        whenever(mwQueryResult.pages()).thenReturn(listOf(page1, page2, page3, ignored))

        val random = reviewHelper.getRandomMedia().test()

        random.assertNoErrors()
        assertEquals(1, random.valueCount())
        assertTrue(setOf("one.jpg", "two.jpeg", "three.png").contains(random.values().first().filename))
    }

    /**
     * Test scenario when all media is already nominated for deletion
     */
    @Test(expected = RuntimeException::class)
    fun getRandomMediaWithWithAllMediaNominatedForDeletion() {
        whenever(mediaClient.checkPageExistsUsingTitle(any())).thenReturn(Single.just(true))

        val page1 = setupMedia("one.jpg")
        whenever(mwQueryResult.pages()).thenReturn(listOf(page1))

        val media = reviewHelper.getRandomMedia().blockingGet()
        assertNull(media)
        verify(reviewInterface, times(1))!!.getRecentChanges()
    }

    /**
     * Test scenario when first media is already nominated for deletion
     */
    @Test
    fun getRandomMediaWithWithOneMediaNominatedForDeletion() {
        whenever(
            mediaClient.checkPageExistsUsingTitle("Commons:Deletion_requests/one.jpg"),
        ).thenReturn(Single.just(true))

        val page1 = setupMedia("one.jpg")
        whenever(mwQueryResult.pages()).thenReturn(listOf(page1))

        val random = reviewHelper.getRandomMedia().test()

        random.assertError(NoSuchElementException::class.java)
    }

    @Test
    fun fileWithADeletionRequestIsSkippedForTheNextOne() {
        whenever(mediaClient.checkPageExistsUsingTitle(any())).thenReturn(Single.just(false))
        whenever(
            mediaClient.checkPageExistsUsingTitle("Commons:Deletion_requests/one.jpg"),
        ).thenReturn(Single.just(true))
        val page1 = setupMedia("one.jpg")
        val page2 = setupMedia("two.jpeg")
        whenever(mwQueryResult.pages()).thenReturn(listOf(page1, page2))

        // The recent changes are shuffled, so try enough times to get one.jpg first
        repeat(20) {
            val random = reviewHelper.getRandomMedia().test()

            random.assertNoErrors()
            assertEquals("two.jpeg", random.values().first().filename)
        }
    }

    /**
     * Test for getting first revision of file
     */
    @Test
    fun getFirstRevisionOfFile() {
        val rev1 = mock<MwQueryPage.Revision>()
        whenever(rev1.user()).thenReturn("TestUser")
        whenever(rev1.revisionId()).thenReturn(1L)
        val rev2 = mock<MwQueryPage.Revision>()
        whenever(rev2.user()).thenReturn("TestUser")
        whenever(rev2.revisionId()).thenReturn(2L)

        val page = setupMedia("Test.jpg", rev1, rev2)
        whenever(mwQueryResult.firstPage()).thenReturn(page)
        whenever(reviewInterface.getFirstRevisionOfFile(any())).thenReturn(Observable.just(mockResponse))

        val firstRevisionOfFile = reviewHelper.getFirstRevisionOfFile("Test.jpg").blockingFirst()

        assertEquals(1, firstRevisionOfFile.revisionId())
    }

    @Test
    fun checkFileUsage() {
        whenever(reviewInterface.getGlobalUsageInfo(any())).thenReturn(Observable.just(mockResponse))
        val page = setupMedia("Test.jpg")
        whenever(mwQueryResult.firstPage()).thenReturn(page)
        whenever(page.checkWhetherFileIsUsedInWikis()).thenReturn(true)

        val result = reviewHelper.checkFileUsage("Test.jpg").test()

        assertTrue(result.values().first())
    }

    @Test
    fun getCategoriesFromLeastUsed() {
        val response =
            GsonUtil.defaultGson.fromJson(
                """{"query":{"pages":[
                    {"title":"Category:Big","categoryinfo":{"size":9003,"pages":0,"files":3,"subcats":9000}},
                    {"title":"Category:Small","categoryinfo":{"size":5001,"pages":0,"files":5000,"subcats":1}}
                ]}}""",
                MwQueryResponse::class.java,
            )
        whenever(reviewInterface.getCategoryInfoOfFile("Test.jpg")).thenReturn(Observable.just(response))
        val media =
            setupMediaWithCategories(
                "Category:Unknown" to false,
                "Category:Big" to false,
                "Category:Hidden" to true,
                "Category:Small" to false,
            )

        val categories = reviewHelper.getCategoriesFromLeastUsed(media).blockingFirst()

        assertEquals(
            listOf("Category:Small", "Category:Big", "Category:Unknown"),
            categories.filterValues { isHidden -> !isHidden }.keys.toList(),
        )
        assertEquals(media.categoriesHiddenStatus, categories)
    }

    @Test
    fun getCategoriesFromLeastUsedKeepsOrderOnError() {
        whenever(reviewInterface.getCategoryInfoOfFile("Test.jpg")).thenReturn(Observable.error(Exception()))
        val media = setupMediaWithCategories("Category:Common" to false, "Category:Rare" to false)

        val categories = reviewHelper.getCategoriesFromLeastUsed(media).blockingFirst()

        assertEquals(listOf("Category:Common", "Category:Rare"), categories.keys.toList())
    }

    @Test
    fun getCategoriesFromLeastUsedKeepsOrderWhenSlow() {
        val scheduler = TestScheduler()
        val media = setupMediaWithCategories("Category:Common" to false, "Category:Rare" to false)
        whenever(reviewInterface.getCategoryInfoOfFile("Test.jpg")).thenReturn(Observable.never())

        try {
            RxJavaPlugins.setComputationSchedulerHandler { scheduler }
            val categories = reviewHelper.getCategoriesFromLeastUsed(media).test()
            categories.assertNoValues()

            scheduler.advanceTimeBy(5, TimeUnit.SECONDS)

            categories.assertValue(media.categoriesHiddenStatus)
        } finally {
            RxJavaPlugins.reset()
        }
    }

    @Test
    fun getCategoriesFromLeastUsedDoesNotFetchForOneVisibleCategory() {
        val media = setupMediaWithCategories("Category:Hidden" to true, "Category:Rare" to false)

        val categories = reviewHelper.getCategoriesFromLeastUsed(media).blockingFirst()

        assertEquals(media.categoriesHiddenStatus, categories)
        verify(reviewInterface, never()).getCategoryInfoOfFile(any())
    }

    @Test
    fun testReviewStatus() {
        val reviewDao = mock<ReviewDao>()
        whenever(reviewDao.isReviewedAlready("Test.jpg")).thenReturn(true)

        reviewHelper.dao = reviewDao
        val result = reviewHelper.getReviewStatus("Test.jpg")

        assertTrue(result)
    }

    private fun setupMediaWithCategories(vararg categories: Pair<String, Boolean>): Media =
        mock<Media>().apply {
            whenever(filename).thenReturn("Test.jpg")
            whenever(categoriesHiddenStatus).thenReturn(linkedMapOf(*categories))
        }

    private fun setupMedia(
        file: String,
        vararg revision: MwQueryPage.Revision,
    ): MwQueryPage =
        mock<MwQueryPage>().apply {
            whenever(title()).thenReturn(file)
            if (revision.isNotEmpty()) {
                whenever(revisions()).thenReturn(revision.toMutableList())
            }

            val media =
                mock<Media>().apply {
                    whenever(filename).thenReturn(file)
                    whenever(pageId).thenReturn(file.split(".").first())
                }
            whenever(mediaClient.getMedia(file)).thenReturn(Single.just(media))
        }
}
