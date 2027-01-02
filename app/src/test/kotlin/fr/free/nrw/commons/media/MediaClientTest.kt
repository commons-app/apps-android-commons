package fr.free.nrw.commons.media

import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.explore.media.MediaConverter
import fr.free.nrw.commons.media.model.PageMediaListResponse
import fr.free.nrw.commons.wikidata.model.Entities
import fr.free.nrw.commons.wikidata.model.gallery.ImageInfo
import fr.free.nrw.commons.wikidata.mwapi.ImageDetails
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResult
import io.reactivex.Single
import media
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.MockitoAnnotations

class MediaClientTest {
    @Mock
    internal lateinit var mediaInterface: MediaInterface

    @Mock
    internal lateinit var mediaConverter: MediaConverter

    @Mock
    internal lateinit var mediaDetailInterface: MediaDetailInterface

    @Mock
    internal lateinit var pageMediaInterface: PageMediaInterface

    private lateinit var mediaClient: MediaClient

    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        mediaClient =
            MediaClient(
                mediaInterface,
                pageMediaInterface,
                mediaDetailInterface,
                MediaResponseMapper(mediaDetailInterface, mediaConverter),
            )
    }

    @Test
    fun `getMediaById maps response of interface`() {
        val (mwQueryResponse, media) = expectSuccessfulMapping()
        whenever(mediaInterface.getMediaById("id")).thenReturn(Single.just(mwQueryResponse))
        mediaClient.getMediaById("id").test().assertValue(media)
    }

    @Test
    fun `checkPageExistsUsingTitle returns true for greater than 0 id`() {
        val mwQueryResponse = expectResponseWithPageId(1)
        whenever(mediaInterface.checkPageExistsUsingTitle(""))
            .thenReturn(Single.just(mwQueryResponse))
        mediaClient.checkPageExistsUsingTitle("").test().assertValue(true)
    }

    @Test
    fun `checkPageExistsUsingTitle returns false for 0 id`() {
        val mwQueryResponse = expectResponseWithPageId(0)
        whenever(mediaInterface.checkPageExistsUsingTitle(""))
            .thenReturn(Single.just(mwQueryResponse))
        mediaClient.checkPageExistsUsingTitle("").test().assertValue(false)
    }

    @Test
    fun `checkFileExistsUsingSha returns false with no Images`() {
        val mwQueryResponse =
            mockQuery {
                whenever(allImages()).thenReturn(listOf())
            }
        whenever(mediaInterface.checkFileExistsUsingSha(""))
            .thenReturn(Single.just(mwQueryResponse))
        mediaClient.checkFileExistsUsingSha("").test().assertValue(false)
    }

    @Test
    fun `checkFileExistsUsingSha returns true with Images`() {
        val mwQueryResponse =
            mockQuery {
                whenever(allImages()).thenReturn(listOf(mock()))
            }
        whenever(mediaInterface.checkFileExistsUsingSha(""))
            .thenReturn(Single.just(mwQueryResponse))
        mediaClient.checkFileExistsUsingSha("").test().assertValue(true)
    }

    @Test
    fun `findFileUploadedBy returns the file this user uploaded`() {
        val someoneElses = imageBy("Someone", "Sunset.jpg")
        val mine = imageBy("Me", "Sunset_(12345).jpg")
        val response = mockQuery { whenever(allImages()).thenReturn(listOf(someoneElses, mine)) }
        whenever(mediaInterface.getFilesUsingSha("abc")).thenReturn(Single.just(response))

        mediaClient.findFileUploadedBy("abc", "Me").test().assertValue("Sunset_(12345).jpg")
    }

    @Test
    fun `findFileUploadedBy returns nothing when only someone else uploaded it`() {
        val someoneElses = imageBy("Someone", "Sunset.jpg")
        val response = mockQuery { whenever(allImages()).thenReturn(listOf(someoneElses)) }
        whenever(mediaInterface.getFilesUsingSha("abc")).thenReturn(Single.just(response))

        mediaClient.findFileUploadedBy("abc", "Me").test().assertNoValues().assertComplete()
    }

    @Test
    fun `getMedia returns mapped response`() {
        val (mwQueryResponse, media) = expectSuccessfulMapping()
        whenever(mediaInterface.getMedia("")).thenReturn(Single.just(mwQueryResponse))
        mediaClient.getMedia("").test().assertValues(media)
    }

    @Test
    fun `getPictureOfTheDay returns mapped response`() {
        val (mwQueryResponse, media) = expectSuccessfulMapping()
        whenever(mediaInterface.getMediaWithGenerator(ArgumentMatchers.startsWith("Template:Potd/")))
            .thenReturn(Single.just(mwQueryResponse))
        mediaClient.getPictureOfTheDay().test().assertValues(media)
    }

    @Test
    fun `getPageHtml with null parse result returns empty`() {
        val mwParseResponse = mock<MwParseResponse>()
        whenever(mediaInterface.getPageHtml("")).thenReturn(Single.just(mwParseResponse))
        whenever(mwParseResponse.parse()).thenReturn(null)
        mediaClient.getPageHtml("").test().assertValues("")
    }

    @Test
    fun `getPageHtml with parse result returns text`() {
        val mwParseResponse = mock<MwParseResponse>()
        whenever(mediaInterface.getPageHtml("")).thenReturn(Single.just(mwParseResponse))
        val mwParseResult = mock<MwParseResult>()
        whenever(mwParseResponse.parse()).thenReturn(mwParseResult)
        whenever(mwParseResult.text()).thenReturn("text")
        mediaClient.getPageHtml("").test().assertValues("text")
    }

    @Test
    fun `getEntities throws exception for empty ids`() {
        mediaClient.getEntities(emptyList()).test().assertErrorMessage("empty list passed for ids")
    }

    @Test
    fun `getEntities invokes interface with non empty ids`() {
        val entities = mock<Entities>()
        whenever(mediaDetailInterface.getEntity("1|2")).thenReturn(Single.just(entities))
        mediaClient.getEntities(listOf("1", "2")).test().assertValue(entities)
    }

    @Test
    fun `doesPageContainMedia returns false for empty items`() {
        val pageMediaListResponse = mock<PageMediaListResponse>()
        whenever(pageMediaInterface.getMediaList(""))
            .thenReturn(Single.just(pageMediaListResponse))
        whenever(pageMediaListResponse.items).thenReturn(emptyList())
        mediaClient.doesPageContainMedia("").test().assertValue(false)
    }

    @Test
    fun `doesPageContainMedia returns true for non empty items`() {
        val pageMediaListResponse = mock<PageMediaListResponse>()
        whenever(pageMediaInterface.getMediaList(""))
            .thenReturn(Single.just(pageMediaListResponse))
        whenever(pageMediaListResponse.items).thenReturn(listOf(mock()))
        mediaClient.doesPageContainMedia("").test().assertValue(true)
    }

    @Test
    fun getWikiText() {
        val wikiText = mock<MwQueryResponse>()
        whenever(mediaDetailInterface.getWikiText("File:Test.jpg")).thenReturn(Single.just(wikiText))
    }

    @Test
    fun `getPreviewUrl returns the preview link Commons sends`() {
        val previewUrl =
            "https://upload.wikimedia.org/wikipedia/commons/thumb/4/4d/BlankMap-World.svg/" +
                "1920px-BlankMap-World.svg.png"
        val mwQueryResponse = expectPreviewResponse(previewUrl)
        whenever(mediaInterface.getPreview("File:BlankMap-World.svg", 1440))
            .thenReturn(Single.just(mwQueryResponse))

        mediaClient.getPreviewUrl("File:BlankMap-World.svg", 1440).test().assertValue(previewUrl)
    }

    @Test
    fun `getPreviewUrl fails when Commons sends no preview`() {
        val mwQueryResponse = expectPreviewResponse("")
        whenever(mediaInterface.getPreview("File:BlankMap-World.svg", 1440))
            .thenReturn(Single.just(mwQueryResponse))

        mediaClient.getPreviewUrl("File:BlankMap-World.svg", 1440).test().assertError(IllegalStateException::class.java)
    }

    @Test
    fun `media params with category details requests all categories`() {
        org.junit.Assert.assertTrue(
            MediaInterface.MEDIA_PARAMS_WITH_CATEGORY_DETAILS.contains("cllimit=max"),
        )
    }

    private fun expectPreviewResponse(previewUrl: String): MwQueryResponse =
        mockQuery {
            val mwQueryPage = mock<MwQueryPage>()
            val imageInfo = mock<ImageInfo>()
            whenever(firstPage()).thenReturn(mwQueryPage)
            whenever(mwQueryPage.imageInfo()).thenReturn(imageInfo)
            whenever(imageInfo.getThumbUrl()).thenReturn(previewUrl)
        }

    private fun imageBy(
        user: String,
        name: String,
    ): ImageDetails =
        mock<ImageDetails>().also {
            whenever(it.user).thenReturn(user)
            whenever(it.name).thenReturn(name)
        }

    private fun mockQuery(queryReceiver: MwQueryResult.() -> Unit): MwQueryResponse {
        val mwQueryResponse = mock<MwQueryResponse>()
        val mwQueryResult = mock<MwQueryResult>()
        whenever(mwQueryResponse.query()).thenReturn(mwQueryResult)
        mwQueryResult.queryReceiver()
        return mwQueryResponse
    }

    private fun expectResponseWithPageId(expectedId: Int): MwQueryResponse =
        mockQuery {
            val mwQueryPage = mock<MwQueryPage>()
            whenever(firstPage()).thenReturn(mwQueryPage)
            whenever(mwQueryPage.pageId()).thenReturn(expectedId)
        }

    private fun expectSuccessfulMapping(
        continuationMap: Map<String, String>? = emptyMap(),
    ): Pair<MwQueryResponse, Media> {
        val media = media()
        val mwQueryPage = mock<MwQueryPage>()
        val mwQueryResponse =
            mockQuery {
                whenever(pages()).thenReturn(listOf(mwQueryPage, mwQueryPage))
                whenever(mwQueryPage.pageId()).thenReturn(1, 2)
            }
        whenever(mwQueryResponse.continuation()).thenReturn(continuationMap)
        val entities = mock<Entities>()
        whenever(mediaDetailInterface.getEntity("M1|M2")).thenReturn(Single.just(entities))
        val entity = mock<Entities.Entity>()
        whenever(entities.getEntityMap()).thenReturn(mapOf("a" to entity, "b" to entity))
        val imageInfo = mock<ImageInfo>()
        whenever(mwQueryPage.imageInfo()).thenReturn(imageInfo, null)
        whenever(mediaConverter.convert(mwQueryPage, entity, imageInfo)).thenReturn(media)
        return Pair(mwQueryResponse, media)
    }
}
