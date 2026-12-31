package fr.free.nrw.commons.wikidata

import com.google.gson.JsonParser
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.isNotNull
import com.nhaarman.mockitokotlin2.isNull
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.auth.csrf.CsrfTokenClient
import fr.free.nrw.commons.upload.WikiBaseInterface
import fr.free.nrw.commons.upload.depicts.Claims
import fr.free.nrw.commons.upload.depicts.EntityForEditResponse
import fr.free.nrw.commons.wikidata.mwapi.MwException
import fr.free.nrw.commons.wikidata.mwapi.MwPostResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResult
import io.reactivex.Observable
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertSame
import junit.framework.TestCase.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock

class WikiBaseClientUnitTest {
    private val csrfTokenClient: CsrfTokenClient = mock()
    private val wikiBaseInterface: WikiBaseInterface = mock()
    private var solvedCaptcha: String? = null
    private var askedSiteKey: String? = null
    private val wikiBaseClient =
        WikiBaseClient(wikiBaseInterface, csrfTokenClient) { siteKey ->
            askedSiteKey = siteKey
            solvedCaptcha
        }

    @Before
    @Throws(Exception::class)
    fun setUp() {
        whenever(csrfTokenClient.getTokenBlocking()).thenReturn("test")
    }

    @Test
    fun testPostEditEntity() {
        val response = mock<MwPostResponse>()
        whenever(response.successVal).thenReturn(1)
        whenever(wikiBaseInterface.postEditEntity("the-id", "test", "the-data", null))
            .thenReturn(Observable.just(response))

        val result = wikiBaseClient.postEditEntity("the-id", "the-data").blockingFirst()

        assertTrue(result)
    }

    @Test
    fun postEditEntity_solvesCaptchaAndSendsItAgain() {
        solvedCaptcha = "solved-token"
        whenever(wikiBaseInterface.postEditEntity("M123", "test", "the-data", null))
            .thenReturn(Observable.error(mwException(CAPTCHA_REFUSED)))
        whenever(wikiBaseInterface.postEditEntity("M123", "test", "the-data", "solved-token"))
            .thenReturn(Observable.just(saved()))

        val result = wikiBaseClient.postEditEntity("M123", "the-data").blockingFirst()

        assertTrue(result)
        assertEquals("test-site-key", askedSiteKey)
    }

    @Test
    fun postEditEntity_unsolvedCaptchaPassesTheErrorOnWithoutSendingAgain() {
        val refusal = mwException(CAPTCHA_REFUSED)
        whenever(wikiBaseInterface.postEditEntity("M123", "test", "the-data", null))
            .thenReturn(Observable.error(refusal))

        wikiBaseClient.postEditEntity("M123", "the-data").test().assertError(refusal)

        verify(wikiBaseInterface).postEditEntity("M123", "test", "the-data", null)
        verify(wikiBaseInterface, never()).postEditEntity(any(), any(), any(), isNotNull(), isNull())
    }

    @Test
    fun postEditEntity_otherErrorsAskForNoCaptcha() {
        val error = mwException(PARAM_INVALID)
        whenever(wikiBaseInterface.postEditEntity("M123", "test", "the-data", null))
            .thenReturn(Observable.error(error))

        wikiBaseClient.postEditEntity("M123", "the-data").test().assertError(error)

        assertNull(askedSiteKey)
    }

    @Test
    fun postEditEntity_preservesBaseRevisionWhenRetryingCaptcha() {
        solvedCaptcha = "solved-token"
        whenever(wikiBaseInterface.postEditEntity("M123", "test", "the-data", null, 42L))
            .thenReturn(Observable.error(mwException(CAPTCHA_REFUSED)))
        whenever(wikiBaseInterface.postEditEntity("M123", "test", "the-data", "solved-token", 42L))
            .thenReturn(Observable.just(saved()))

        wikiBaseClient.postEditEntity("M123", "the-data", 42L).test().assertResult(true)

        verify(wikiBaseInterface).postEditEntity("M123", "test", "the-data", "solved-token", 42L)
    }

    @Test
    fun addLabelsToWikidata_solvesCaptchaAndSendsItAgain() {
        solvedCaptcha = "solved-token"
        val response = saved()
        whenever(wikiBaseInterface.addLabelstoWikidata("M123", "test", "en", "caption", null))
            .thenReturn(Observable.error(mwException(CAPTCHA_REFUSED)))
        whenever(wikiBaseInterface.addLabelstoWikidata("M123", "test", "en", "caption", "solved-token"))
            .thenReturn(Observable.just(response))

        assertSame(response, wikiBaseClient.addLabelsToWikidata(123L, "en", "caption").blockingFirst())
    }

    @Test
    fun testPostEditEntityByFilename() {
        val response = mock<MwPostResponse>()
        whenever(response.successVal).thenReturn(1)
        whenever(wikiBaseInterface.postEditEntityByFilename("File:Example.jpg", "test", "the-data"))
            .thenReturn(Observable.just(response))

        val result = wikiBaseClient.postEditEntityByFilename("File:Example.jpg", "the-data").blockingFirst()

        assertTrue(result)
    }

    @Test
    fun getClaimItemIdsByProperty_fileWithoutStructuredDataHasNoClaims() {
        whenever(wikiBaseInterface.getClaimsByProperty("M123", "P180"))
            .thenReturn(Observable.error(mwException(NO_SUCH_ENTITY)))

        val result = wikiBaseClient.getClaimItemIdsByProperty("M123", "P180").blockingFirst()

        assertEquals(emptyList<String>(), result)
    }

    @Test
    fun getClaimItemIdsByProperty_otherErrorsArePassedOn() {
        val error = mwException(PARAM_INVALID)
        whenever(wikiBaseInterface.getClaimsByProperty("M123", "P180"))
            .thenReturn(Observable.error(error))

        val result = wikiBaseClient.getClaimItemIdsByProperty("M123", "P180").test()

        result.assertError(error)
    }

    @Test
    fun getClaimItemIdsByProperty_readsTheDepictedItems() {
        whenever(wikiBaseInterface.getClaimsByProperty("M123", "P180"))
            .thenReturn(Observable.just(GsonUtil.defaultGson.fromJson(DEPICTS_CLAIMS, Claims::class.java)))

        val result = wikiBaseClient.getClaimItemIdsByProperty("M123", "P180").blockingFirst()

        // The "unknown value" claim has no item, so it is left out
        assertEquals(listOf("Q146"), result)
    }

    @Test
    fun getClaimsForEdit_readsTheClaimsAndTheirRevision() {
        val statements = JsonParser.parseString(DEPICTS_CLAIMS).asJsonObject.getAsJsonObject("claims")
        statements.add("P999", JsonParser.parseString("""[{"mainsnak":{"datavalue":{"value":"other data"}}}]"""))
        val entityJson = """{"entities":{"M123":{"lastrevid":42,"statements":$statements}}}"""
        val response = GsonUtil.defaultGson.fromJson(entityJson, EntityForEditResponse::class.java)
        whenever(wikiBaseInterface.getEntityForEdit("M123")).thenReturn(Observable.just(response))

        val result = wikiBaseClient.getClaimsForEdit("M123", "P180").blockingFirst()

        assertEquals(42L, result.revisionId)
        assertEquals(listOf("M123-a", "M123-b"), result.claims.map { it.id })
        assertEquals(listOf("Q146", null), result.claims.map { it.itemId })
    }

    @Test
    fun getClaimsForEdit_fileWithoutStructuredDataHasNoClaimsOrRevision() {
        whenever(wikiBaseInterface.getEntityForEdit("M123"))
            .thenReturn(Observable.error(mwException(NO_SUCH_ENTITY)))

        val result = wikiBaseClient.getClaimsForEdit("M123", "P180").blockingFirst()

        assertTrue(result.claims.isEmpty())
        assertNull(result.revisionId)
    }

    @Test
    fun getClaimsForEdit_missingMediaInfoHasNoClaimsOrRevision() {
        val response =
            GsonUtil.defaultGson.fromJson(
                """{"entities":{"M123":{"id":"M123","missing":""}},"success":1}""",
                EntityForEditResponse::class.java,
            )
        whenever(wikiBaseInterface.getEntityForEdit("M123")).thenReturn(Observable.just(response))

        val result = wikiBaseClient.getClaimsForEdit("M123", "P180").blockingFirst()

        assertTrue(result.claims.isEmpty())
        assertNull(result.revisionId)
    }

    @Test
    fun getClaimsForEdit_otherErrorsArePassedOn() {
        val error = mwException(PARAM_INVALID)
        whenever(wikiBaseInterface.getEntityForEdit("M123")).thenReturn(Observable.error(error))

        wikiBaseClient.getClaimsForEdit("M123", "P180").test().assertError(error)
    }

    @Test
    fun getFileEntityId() {
        val response = mock<MwQueryResponse>()
        val query = mock<MwQueryResult>()
        val page = mock<MwQueryPage>()
        whenever(response.query()).thenReturn(query)
        whenever(query.pages()).thenReturn(mutableListOf(page))
        whenever(page.pageId()).thenReturn(123)
        whenever(wikiBaseInterface.getFileEntityId("File:Example.jpg"))
            .thenReturn(Observable.just(response))

        val result = wikiBaseClient.getFileEntityId("Example.jpg").blockingFirst()

        assertEquals(123L, result)
    }

    @Test
    fun addLabelstoWikidata() {
        val mwPostResponse = mock<MwPostResponse>()
        whenever(
            wikiBaseInterface.addLabelstoWikidata(
                "M123",
                "test",
                "en",
                "caption",
                null,
            ),
        ).thenReturn(Observable.just(mwPostResponse))

        val result = wikiBaseClient.addLabelsToWikidata(123L, "en", "caption").blockingFirst()

        assertSame(mwPostResponse, result)
    }

    /**
     * Reads an "errors" answer from Commons, the same way Retrofit does, and returns the exception
     */
    private fun saved(): MwPostResponse = GsonUtil.defaultGson.fromJson(SAVED, MwPostResponse::class.java)

    private fun mwException(json: String): MwException =
        assertThrows(MwException::class.java) {
            GsonUtil.defaultGson.fromJson(json, Claims::class.java)
        }

    private companion object {
        // Answer from Commons to action=wbgetclaims for a file depicting a cat and an unknown value
        const val DEPICTS_CLAIMS =
            """{"claims":{"P180":[""" +
                """{"mainsnak":{"snaktype":"value","property":"P180","datavalue":{"value":""" +
                """{"entity-type":"item","numeric-id":146,"id":"Q146"},"type":"wikibase-entityid"},""" +
                """"datatype":"wikibase-item"},"type":"statement","id":"M123-a","rank":"normal"},""" +
                """{"mainsnak":{"snaktype":"somevalue","property":"P180","datatype":"wikibase-item"},""" +
                """"type":"statement","id":"M123-b","rank":"normal"}]}}"""

        // Answers from Commons to action=wbgetclaims with errorformat=plaintext
        const val NO_SUCH_ENTITY =
            """{"errors":[{"code":"no-such-entity","text":"⧼no-such-entity⧽","module":"main"}]}"""
        const val PARAM_INVALID =
            """{"errors":[{"code":"param-invalid","text":"The serialization \"M0\" is not recognized""" +
                """ by the configured id builders","module":"wbgetclaims"}]}"""

        // Wikibase answer (errorformat=plaintext) when a new account has to solve hCaptcha first
        const val CAPTCHA_REFUSED =
            """{"errors":[{"code":"failed-save","text":"The save has failed.","data":{"messages":[""" +
                """{"name":"captcha-edit-fail","parameters":[]}],"captcha":{"type":"hcaptcha",""" +
                """"mime":"application/javascript","key":"test-site-key","error":"missing-token"}},""" +
                """"module":"main"}]}"""
        const val SAVED = """{"entity":{"id":"M123"},"success":1}"""
    }
}
