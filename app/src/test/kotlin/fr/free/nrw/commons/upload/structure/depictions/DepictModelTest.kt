package fr.free.nrw.commons.upload.structure.depictions

import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import depictedItem
import fr.free.nrw.commons.explore.depictions.DepictsClient
import fr.free.nrw.commons.repository.UploadRepository
import io.reactivex.Single
import io.reactivex.schedulers.TestScheduler
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import java.util.concurrent.TimeUnit

class DepictModelTest {
    @Mock
    private lateinit var depictsClient: DepictsClient

    private lateinit var model: DepictModel

    private lateinit var testScheduler: TestScheduler

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        testScheduler = TestScheduler()
        model = DepictModel(depictsClient, testScheduler)
    }

    @Test
    fun `unlinked Wikipedia article is offered alongside other Wikidata results`() {
        val existing = depictedItem(name = "Other", id = "Q1")
        val pending = depictedItem(name = "Test Article", id = "pending-wikipedia:en:Test Article")
        whenever(depictsClient.searchForDepictions("Test Article", 25, 0))
            .thenReturn(Single.just(listOf(existing)))
        whenever(depictsClient.searchForUnlinkedWikipediaArticle("Test Article"))
            .thenReturn(Single.just(listOf(pending)))

        model
            .searchAllEntities("Test Article", mock<UploadRepository>())
            .test()
            .assertValueCount(2)
            .assertValueAt(0) { it == listOf(existing) }
            .assertValueAt(1) { it.contains(existing) && it.contains(pending) }
    }

    @Test
    fun `Wikidata results are emitted before the Wikipedia fallback completes`() {
        val existing = depictedItem(name = "Other", id = "Q1")
        whenever(depictsClient.searchForDepictions("Test Article", 25, 0))
            .thenReturn(Single.just(listOf(existing)))
        whenever(depictsClient.searchForUnlinkedWikipediaArticle("Test Article"))
            .thenReturn(Single.never())

        model
            .searchAllEntities("Test Article", mock<UploadRepository>())
            .test()
            .assertNoErrors()
            .assertValueCount(1)
            .assertValue { it == listOf(existing) }
    }

    @Test
    fun `Wikipedia fallback has an overall deadline`() {
        val existing = depictedItem(name = "Other", id = "Q1")
        whenever(depictsClient.searchForDepictions("Test Article", 25, 0))
            .thenReturn(Single.just(listOf(existing)))
        whenever(depictsClient.searchForUnlinkedWikipediaArticle("Test Article"))
            .thenReturn(Single.never())
        val observer =
            model
                .searchAllEntities("Test Article", mock<UploadRepository>())
                .test()
                .assertValueCount(1)

        testScheduler.advanceTimeBy(9, TimeUnit.SECONDS)

        observer.assertNoErrors().assertValueCount(1)
    }

    @Test
    fun `Wikipedia fallback error keeps the Wikidata results`() {
        val existing = depictedItem(name = "Other", id = "Q1")
        whenever(depictsClient.searchForDepictions("Test Article", 25, 0))
            .thenReturn(Single.just(listOf(existing)))
        whenever(depictsClient.searchForUnlinkedWikipediaArticle("Test Article"))
            .thenReturn(Single.error(Exception("lookup failed")))

        model
            .searchAllEntities("Test Article", mock<UploadRepository>())
            .test()
            .assertNoErrors()
            .assertValueCount(1)
            .assertValue { it == listOf(existing) }
    }

    @Test
    fun `exact Wikidata match skips the Wikipedia lookup`() {
        whenever(depictsClient.searchForDepictions("Test Article", 25, 0))
            .thenReturn(Single.just(listOf(depictedItem(name = "Test Article", id = "Q1"))))

        model
            .searchAllEntities("Test Article", mock<UploadRepository>())
            .test()
            .assertNoErrors()

        verify(depictsClient, never()).searchForUnlinkedWikipediaArticle(anyString())
    }
}
