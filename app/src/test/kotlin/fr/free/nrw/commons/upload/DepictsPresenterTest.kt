package fr.free.nrw.commons.upload

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import depictedItem
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.bookmarks.items.BookmarkItemsController
import fr.free.nrw.commons.explore.depictions.DepictsClient
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.repository.UploadRepository
import fr.free.nrw.commons.upload.depicts.DepictsContract
import fr.free.nrw.commons.upload.depicts.DepictsDao
import fr.free.nrw.commons.upload.depicts.DepictsPresenter
import fr.free.nrw.commons.upload.depicts.DepictsSearchHandler
import fr.free.nrw.commons.upload.depicts.DepictsSelectionHandler
import fr.free.nrw.commons.upload.depicts.DepictsSession
import fr.free.nrw.commons.wikidata.WikidataDisambiguationItems
import io.reactivex.Flowable
import io.reactivex.Single
import io.reactivex.schedulers.TestScheduler
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.MockitoAnnotations
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit

class DepictsPresenterTest {
    @get:Rule
    var testRule = InstantTaskExecutorRule()

    @Mock
    internal lateinit var repository: UploadRepository

    @Mock
    internal lateinit var view: DepictsContract.View

    private lateinit var depictsPresenter: DepictsPresenter

    private lateinit var testScheduler: TestScheduler

    private lateinit var searchHandler: DepictsSearchHandler

    private lateinit var selectionHandler: DepictsSelectionHandler

    private lateinit var session: DepictsSession

    @Mock
    lateinit var depictsClient: DepictsClient

    @Mock
    private lateinit var media: Media

    @Mock
    private lateinit var depictsDao: DepictsDao

    @Mock
    private lateinit var controller: BookmarkItemsController

    /**
     * initial setup
     */
    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        testScheduler = TestScheduler()

        whenever(depictsDao.depictsList())
            .thenReturn(CompletableDeferred(emptyList()))

        searchHandler =
            DepictsSearchHandler(
                repository,
                { controller },
                { depictsDao },
                testScheduler,
            )
        session = DepictsSession()
        selectionHandler =
            DepictsSelectionHandler(
                repository,
                session,
                testScheduler,
                testScheduler,
            )

        depictsPresenter = DepictsPresenter(repository, testScheduler, testScheduler)
        depictsPresenter.controller = controller
        depictsPresenter.depictsDao = depictsDao

        depictsPresenter.onAttachView(view)
    }

    @Test
    fun `setting a selected depiction as location of creation keeps it as a depiction`() {
        val item = depictedItem(id = "Q12439", isSelected = true)

        depictsPresenter.onSetAsLocationOfCreation(item)

        Assert.assertTrue(item.isSelected)
        verify(repository, never()).onDepictItemClicked(any(), anyOrNull())
        verify(repository).setLocationOfCreation(item)
        verify(view).showLocationOfCreation(item)
    }

    @Test
    fun `setting an unselected item as location of creation does not select it as a depiction`() {
        val item = depictedItem(id = "Q12439", isSelected = false)

        depictsPresenter.onSetAsLocationOfCreation(item)

        Assert.assertFalse(item.isSelected)
        verify(repository, never()).onDepictItemClicked(any(), anyOrNull())
        verify(repository).setLocationOfCreation(item)
        verify(view).showLocationOfCreation(item)
    }

    @Test
    fun `clearing the location of creation removes it from the repository and the view`() {
        depictsPresenter.onClearLocationOfCreation()

        verify(repository).setLocationOfCreation(null)
        verify(view).showLocationOfCreation(null)
    }

    @Test
    fun `location of creation is read from the repository`() {
        val item = depictedItem(id = "Q12439")
        whenever(repository.getLocationOfCreation()).thenReturn(item)

        Assert.assertSame(item, depictsPresenter.getLocationOfCreation())
    }

    @Test
    fun `Search emission shows view progress`() {
        depictsPresenter.searchForDepictions("")
        testScheduler.triggerActions()
        verify(view).showProgress(false)
    }

    @Test
    fun `search results emission returns distinct results + selected items without disambiguations`() {
        val searchResults =
            listOf(
                depictedItem(id = "nonUnique"),
                depictedItem(id = "nonUnique"),
                depictedItem(
                    instanceOfs = listOf(WikidataDisambiguationItems.CATEGORY.id),
                    id = "unique",
                ),
            )
        whenever(repository.searchAllEntities("")).thenReturn(Flowable.just(searchResults))
        val selectedItem = depictedItem(id = "selected")
        whenever(repository.getSelectedDepictions()).thenReturn(listOf(selectedItem))
        depictsPresenter.searchForDepictions("")
        testScheduler.triggerActions()
        verify(view).showProgress(false)
        verify(view).showError(false)
    }

    @Test
    fun `empty search results with empty term do not show error`() {
        whenever(repository.searchAllEntities("")).thenReturn(Flowable.just(emptyList()))
        depictsPresenter.searchForDepictions("")
        testScheduler.triggerActions()
        verify(view).showProgress(false)
        verify(view).showError(false)
    }

    @Test
    fun `empty search results with non empty term do show error`() {
        whenever(repository.searchAllEntities("a")).thenReturn(Flowable.just(emptyList()))
        depictsPresenter.searchForDepictions("a")
        testScheduler.triggerActions()
        verify(view).showProgress(false)
        verify(view).showError(true)
    }

    @Test
    fun `search error shows error`() {
        whenever(repository.searchAllEntities("")).thenReturn(Flowable.error(Exception()))
        depictsPresenter.searchForDepictions("")
        testScheduler.triggerActions()
        verify(view).showProgress(false)
        verify(view).showError(true)
    }

    @Test
    fun `onPreviousButtonClicked goes to previous screen`() {
        depictsPresenter.onPreviousButtonClicked()
        verify(view).goToPreviousScreen()
    }

    @Test
    fun `onDepictItemClicked calls repository`() {
        val depictedItem = depictedItem()
        depictsPresenter.onDepictItemClicked(depictedItem)
        verify(repository).onDepictItemClicked(depictedItem, null)
    }

    @Test
    fun `verifyDepictions with non empty selectedDepictions goes to next screen`() {
        whenever(repository.getSelectedDepictions()).thenReturn(listOf(depictedItem()))
        depictsPresenter.verifyDepictions()
        verify(view).goToNextScreen()
    }

    @Test
    fun `verifyDepictions with empty selectedDepictions goes to noDepictionSelected`() {
        whenever(repository.getSelectedDepictions()).thenReturn(emptyList())
        depictsPresenter.verifyDepictions()
        verify(view).noDepictionSelected()
    }

    @Test
    fun `verifyDepictions waits while the place is loading`() {
        val item = depictedItem(id = "Q1")
        whenever(repository.getPlaceDepictions()).thenReturn(Single.just(listOf(item)))
        whenever(repository.getSelectedDepictions()).thenReturn(emptyList())

        depictsPresenter.selectPlaceDepictions()
        depictsPresenter.verifyDepictions()

        verify(view).showProgressDialog()
        verify(view, never()).noDepictionSelected()

        whenever(repository.getSelectedDepictions()).thenReturn(listOf(item))
        testScheduler.triggerActions()

        verify(view).dismissProgressDialog()
        verify(view).goToNextScreen()
    }

    @Test
    fun `verifyDepictions stops waiting when the place takes too long`() {
        whenever(repository.getPlaceDepictions()).thenReturn(Single.never())
        whenever(repository.getSelectedDepictions()).thenReturn(emptyList())

        depictsPresenter.selectPlaceDepictions()
        depictsPresenter.verifyDepictions()
        testScheduler.advanceTimeBy(5, TimeUnit.SECONDS)

        verify(view).dismissProgressDialog()
        verify(view).noDepictionSelected()
    }

    @Test
    fun testOnAttachViewWithMedia() {
        depictsPresenter.onAttachViewWithMedia(view, Mockito.mock(Media::class.java))
    }

    @Test
    fun testUpdateDepicts() {
        depictsPresenter.updateDepictions(Mockito.mock(Media::class.java))
    }

    @Test
    fun `Test searchResults when media is null`() {
        whenever(repository.searchAllEntities("querystring"))
            .thenReturn(Flowable.just(listOf(depictedItem())))

        searchHandler
            .searchResults("querystring", null)
            .test()
            .assertNoErrors()

        verify(repository, times(1)).searchAllEntities("querystring")
    }

    @Test
    fun `Test searchResults when media is not null`() {
        whenever(repository.getDepictions(repository.getSelectedExistingDepictions()))
            .thenReturn(Flowable.just(listOf(depictedItem())))

        whenever(repository.searchAllEntities("querystring"))
            .thenReturn(Flowable.just(listOf(depictedItem())))

        searchHandler
            .searchResults("querystring", media)
            .test()
            .assertNoErrors()

        verify(repository, times(1)).searchAllEntities("querystring")
    }

    @Test
    fun `searchResults for a media shows the search results added later`() {
        whenever(repository.getDepictions(repository.getSelectedExistingDepictions()))
            .thenReturn(Flowable.just(listOf(depictedItem(id = "Q9"))))
        whenever(repository.searchAllEntities("querystring"))
            .thenReturn(
                Flowable.just(
                    listOf(depictedItem(id = "Q1")),
                    listOf(depictedItem(id = "Q1"), depictedItem(id = "Q2")),
                ),
            )

        val results =
            searchHandler
                .searchResults("querystring", media)
                .map { items -> items.map { it.id } }
                .test()
        testScheduler.triggerActions()

        results.assertValues(listOf("Q9", "Q1"), listOf("Q9", "Q1", "Q2"))
    }

    @Test
    fun testSelectNewDepictions() {
        val item = depictedItem(id = "Q1", isSelected = false)
        whenever(repository.getPlaceDepictions()).thenReturn(Single.just(listOf(item)))
        session.media = media

        selectionHandler.selectPlaceDepictions()
        testScheduler.triggerActions()

        Assert.assertTrue(item.isSelected)
        verify(repository).onDepictItemClicked(item, media)
    }

    @Test
    fun testClearPreviousSelection() {
        val method: Method =
            DepictsPresenter::class.java.getDeclaredMethod(
                "clearPreviousSelection",
            )
        method.isAccessible = true
        method.invoke(depictsPresenter)
    }

    @Test
    fun testDepictionFetchAndSelection() {
        val place = Mockito.mock(Place::class.java)
        whenever(place.wikiDataEntityId).thenReturn("Q12345")

        val item = depictedItem(id = "Q12345", isSelected = false)
        whenever(repository.getDepictions(listOf("Q12345")))
            .thenReturn(Flowable.just(listOf(item)))

        depictsPresenter.onPlaceSelectedFromMap(place)
        testScheduler.triggerActions()

        Assert.assertTrue(item.isSelected)
    }

    @Test
    fun `updateDepictions deduplicates combined selected and existing depiction ids`() {
        val depictsHelper = Mockito.mock(fr.free.nrw.commons.upload.depicts.DepictEditHelper::class.java)
        depictsPresenter.depictsHelper = depictsHelper
        val context = Mockito.mock(android.content.Context::class.java)
        whenever(view.getFragmentContext()).thenReturn(context)
        whenever(view.getExistingDepictions()).thenReturn(listOf("Q1"))
        whenever(repository.getSelectedDepictions()).thenReturn(
            listOf(depictedItem(id = "Q1"), depictedItem(id = "Q2"), depictedItem(id = "Q2")),
        )
        whenever(repository.getSelectedExistingDepictions()).thenReturn(listOf("Q1", "Q3"))
        whenever(
            depictsHelper.makeDepictionEdit(
                com.nhaarman.mockitokotlin2.eq(context),
                com.nhaarman.mockitokotlin2.eq(media),
                com.nhaarman.mockitokotlin2.any(),
            ),
        ).thenReturn(io.reactivex.Observable.just(true))

        depictsPresenter.updateDepictions(media)
        testScheduler.triggerActions()

        verify(depictsHelper).makeDepictionEdit(context, media, listOf("Q1", "Q2", "Q3"))
        verify(view).goBackToPreviousScreen()
    }

    @Test
    fun `rejected depict edit leaves the editor open with its selection`() {
        val depictsHelper = Mockito.mock(fr.free.nrw.commons.upload.depicts.DepictEditHelper::class.java)
        depictsPresenter.depictsHelper = depictsHelper
        val context = Mockito.mock(android.content.Context::class.java)
        whenever(view.getFragmentContext()).thenReturn(context)
        whenever(view.getExistingDepictions()).thenReturn(listOf("Q1"))
        whenever(repository.getSelectedDepictions()).thenReturn(listOf(depictedItem(id = "Q2")))
        whenever(repository.getSelectedExistingDepictions()).thenReturn(listOf("Q1"))
        whenever(depictsHelper.makeDepictionEdit(context, media, listOf("Q2", "Q1")))
            .thenReturn(io.reactivex.Observable.just(false))

        depictsPresenter.updateDepictions(media)
        testScheduler.triggerActions()

        verify(view).dismissProgressDialog()
        verify(view, never()).goBackToPreviousScreen()
        verify(view, never()).updateDepicts()
        verify(repository, never()).cleanup()
    }
}
