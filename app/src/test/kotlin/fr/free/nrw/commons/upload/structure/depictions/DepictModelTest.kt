package fr.free.nrw.commons.upload.structure.depictions

import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import depictedItem
import fr.free.nrw.commons.explore.depictions.DepictsClient
import fr.free.nrw.commons.repository.UploadRepository
import io.reactivex.Single
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.MockitoAnnotations

class DepictModelTest {
    @Mock
    private lateinit var depictsClient: DepictsClient

    private lateinit var model: DepictModel

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        model = DepictModel(depictsClient)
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
            .assertValue { it.contains(existing) && it.contains(pending) }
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
