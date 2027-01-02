package fr.free.nrw.commons.actions

import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.isNotNull
import com.nhaarman.mockitokotlin2.isNull
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.auth.csrf.CsrfTokenClient
import fr.free.nrw.commons.auth.csrf.InvalidLoginTokenException
import fr.free.nrw.commons.wikidata.GsonUtil
import fr.free.nrw.commons.wikidata.model.edit.Edit
import fr.free.nrw.commons.wikidata.mwapi.MwException
import fr.free.nrw.commons.wikidata.mwapi.MwPostResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResult
import fr.free.nrw.commons.wikidata.mwapi.MwServiceError
import io.reactivex.Observable
import io.reactivex.Single
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.MockitoAnnotations
import java.io.IOException

class PageEditClientTest {
    @Mock
    private lateinit var csrfTokenClient: CsrfTokenClient

    @Mock
    private lateinit var pageEditInterface: PageEditInterface

    private lateinit var pageEditClient: PageEditClient

    private var solvedCaptcha: String? = null

    private var askedSiteKey: String? = null

    @Mock
    lateinit var edit: Edit

    @Mock
    lateinit var editResult: Edit.Result

    @Mock
    lateinit var captionResponse: MwPostResponse

    @Mock
    lateinit var mwQueryResponse: MwQueryResponse

    @Mock
    lateinit var mwQueryResult: MwQueryResult

    @Mock
    lateinit var mwQueryPage: MwQueryPage

    @Mock
    lateinit var revision: MwQueryPage.Revision

    /**
     * initial setup, test environment
     */
    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        pageEditClient =
            PageEditClient(csrfTokenClient, pageEditInterface) { siteKey ->
                askedSiteKey = siteKey
                solvedCaptcha
            }
    }

    /**
     * Test page edit
     */
    @Test
    fun testEdit() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        Mockito
            .`when`(
                pageEditInterface.postEdit(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.isNull(),
                    ArgumentMatchers.isNull(),
                    ArgumentMatchers.anyString(),
                ),
            ).thenReturn(Observable.just(edit))
        pageEditClient.edit("test", "test", "test")
        verify(pageEditInterface).postEdit(eq("test"), eq("test"), eq("test"), isNull(), isNull(), eq("test"))
    }

    @Test
    fun editFromRevisionSendsTheRevisionAgainWithTheCaptcha() {
        whenever(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        solvedCaptcha = "solved-token"
        whenever(edit.getEditResult()).thenReturn(editResult)
        whenever(editResult.hCaptchaSiteKey()).thenReturn("site-key")
        val saved = mock<Edit>()
        val savedResult = mock<Edit.Result>()
        whenever(saved.getEditResult()).thenReturn(savedResult)
        whenever(savedResult.editSucceeded()).thenReturn(true)
        whenever(pageEditInterface.postEdit("title", "summary", "text", 42L, null, "test"))
            .thenReturn(Observable.just(edit))
        whenever(pageEditInterface.postEdit("title", "summary", "text", 42L, "solved-token", "test"))
            .thenReturn(Observable.just(saved))

        pageEditClient.editFromRevision("title", "text", "summary", 42L).test().assertValue(true)
    }

    @Test
    fun editFromRevisionReportsAnEditConflict() {
        whenever(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        val conflict = mwException("editconflict")
        whenever(pageEditInterface.postEdit("title", "summary", "text", 42L, null, "test"))
            .thenReturn(Observable.error(conflict))

        pageEditClient.editFromRevision("title", "text", "summary", 42L).test().assertError(conflict)

        assertTrue(conflict.isEditConflict())
        assertFalse(mwException("badtoken").isEditConflict())
        assertFalse(IOException().isEditConflict())
    }

    private fun mwException(code: String) =
        MwException(GsonUtil.defaultGson.fromJson("{\"code\":\"$code\"}", MwServiceError::class.java), null)

    @Test
    fun createOnlyUsesGuardedEndpoint() {
        whenever(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        whenever(pageEditInterface.postCreateOnly("title", "summary", "text", null, "test"))
            .thenReturn(Observable.just(edit))
        whenever(edit.getEditResult()).thenReturn(editResult)
        whenever(editResult.editSucceeded()).thenReturn(true)

        pageEditClient.createOnly("title", "text", "summary").test().assertValue(true)
        verify(pageEditInterface).postCreateOnly("title", "summary", "text", null, "test")
    }

    /**
     * Test appendEdit
     */
    @Test
    fun testAppendEdit() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        Mockito
            .`when`(
                pageEditInterface.postAppendEdit(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.isNull(),
                    ArgumentMatchers.anyString(),
                ),
            ).thenReturn(
                Observable.just(edit),
            )
        Mockito.`when`(edit.getEditResult()).thenReturn(editResult)
        Mockito.`when`(editResult.editSucceeded()).thenReturn(true)
        pageEditClient.appendEdit("test", "test", "test").test()
        verify(csrfTokenClient).getTokenBlocking()
        verify(pageEditInterface).postAppendEdit(eq("test"), eq("test"), eq("test"), isNull(), eq("test"))
        // Read once to check for a CAPTCHA and once for the result
        verify(edit, times(2)).getEditResult()
        verify(editResult).editSucceeded()
    }

    /**
     * Test prependEdit
     */
    @Test
    fun testPrependEdit() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        Mockito
            .`when`(
                pageEditInterface.postPrependEdit(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.isNull(),
                    ArgumentMatchers.anyString(),
                ),
            ).thenReturn(Observable.just(edit))
        pageEditClient.prependEdit("test", "test", "test")
        verify(pageEditInterface).postPrependEdit(eq("test"), eq("test"), eq("test"), isNull(), eq("test"))
    }

    /**
     * Test setCaptions
     */
    @Test
    fun testSetCaptions() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        Mockito
            .`when`(
                pageEditInterface.postCaptions(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    isNull(),
                    ArgumentMatchers.anyString(),
                ),
            ).thenReturn(Observable.just(captionResponse))
        pageEditClient.setCaptions("test", "test", "en", "test")
        verify(pageEditInterface).postCaptions(
            eq("test"),
            eq("test"),
            eq("en"),
            eq("test"),
            isNull(),
            eq("test"),
        )
    }

    /**
     * test getCurrentWikiText when revisions are null or empty
     */
    @Test
    fun testGetCurrentWikiText_whenRevisionsNull_returnsEmptyString() {
        whenever(pageEditInterface.getWikiText("test")).thenReturn(Single.just(mwQueryResponse))
        whenever(mwQueryResponse.query()).thenReturn(mwQueryResult)
        whenever(mwQueryResult.pages()).thenReturn(listOf(mwQueryPage))
        whenever(mwQueryPage.revisions()).thenReturn(null)

        pageEditClient
            .getCurrentWikiText("test")
            .test()
            .assertValue("")
    }

    /**
     * test getCurrentWikiText when revisions are present
     */
    @Test
    fun testGetCurrentWikiText_whenRevisionsPresent_returnsContent() {
        whenever(pageEditInterface.getWikiText("test")).thenReturn(Single.just(mwQueryResponse))
        whenever(mwQueryResponse.query()).thenReturn(mwQueryResult)
        whenever(mwQueryResult.pages()).thenReturn(listOf(mwQueryPage))
        whenever(mwQueryPage.revisions()).thenReturn(listOf(revision))
        whenever(revision.content()).thenReturn("sample content")

        pageEditClient
            .getCurrentWikiText("test")
            .test()
            .assertValue("sample content")

        whenever(revision.revisionId()).thenReturn(42L)
        pageEditClient.getCurrentPage("test").test().assertValue(PageWikiText("sample content", 42L))
    }

    /**
     * Test that an invalid login token is propagated to the caller
     */
    @Test(expected = InvalidLoginTokenException::class)
    fun testEditRethrowsInvalidLoginToken() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenThrow(InvalidLoginTokenException("invalid"))
        pageEditClient.edit("test", "test", "test")
    }

    /**
     * Test that any other failure is reported as an unsuccessful edit
     */
    @Test
    fun testEditReturnsFalseOnOtherFailure() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenThrow(IllegalStateException("failure"))
        pageEditClient.edit("test", "test", "test").test().assertValue(false)
    }

    /**
     * Test that an invalid login token is propagated to the caller
     */
    @Test(expected = InvalidLoginTokenException::class)
    fun testSetCaptionsRethrowsInvalidLoginToken() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenThrow(InvalidLoginTokenException("invalid"))
        pageEditClient.setCaptions("test", "test", "en", "test")
    }

    /**
     * Test that any other failure is reported as zero updated captions
     */
    @Test
    fun testSetCaptionsReturnsZeroOnOtherFailure() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenThrow(IllegalStateException("failure"))
        pageEditClient.setCaptions("test", "test", "en", "test").test().assertValue(0)
    }

    /**
     * Test that an edit refused until an hCaptcha is solved is sent again with the token
     */
    @Test
    fun testEditSolvesCaptchaAndSendsItAgain() {
        solvedCaptcha = "solved-token"
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        whenever(pageEditInterface.postEdit("title", "summary", "text", null, null, "test"))
            .thenReturn(Observable.just(editResponse(CAPTCHA_REFUSED)))
        whenever(pageEditInterface.postEdit("title", "summary", "text", null, "solved-token", "test"))
            .thenReturn(Observable.just(editResponse(SAVED)))

        pageEditClient.edit("title", "text", "summary").test().assertValue(true)

        assertEquals("test-site-key", askedSiteKey)
        verify(pageEditInterface).postEdit("title", "summary", "text", null, "solved-token", "test")
    }

    /**
     * Test that closing the hCaptcha reports the edit as failed without sending it again
     */
    @Test
    fun testAppendEditFailsWhenCaptchaIsNotSolved() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        whenever(pageEditInterface.postAppendEdit("title", "summary", "text", null, "test"))
            .thenReturn(Observable.just(editResponse(CAPTCHA_REFUSED)))

        pageEditClient.appendEdit("title", "text", "summary").test().assertValue(false)

        verify(pageEditInterface).postAppendEdit("title", "summary", "text", null, "test")
        verify(pageEditInterface, never()).postAppendEdit(any(), any(), any(), isNotNull(), any())
    }

    /**
     * Test that a refused edit is only sent again once, even if the wiki asks a second time
     */
    @Test
    fun testNewSectionIsSentAgainOnlyOnce() {
        solvedCaptcha = "solved-token"
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        whenever(pageEditInterface.postNewSection("title", "summary", "section", "text", null, "test"))
            .thenReturn(Observable.just(editResponse(CAPTCHA_REFUSED)))
        whenever(pageEditInterface.postNewSection("title", "summary", "section", "text", "solved-token", "test"))
            .thenReturn(Observable.just(editResponse(CAPTCHA_REFUSED)))

        pageEditClient.createNewSection("title", "section", "text", "summary").test().assertValue(false)

        verify(pageEditInterface).postNewSection("title", "summary", "section", "text", "solved-token", "test")
    }

    /**
     * Test that other CAPTCHA types are not shown as hCaptcha
     */
    @Test
    fun testOnlyHCaptchaGivesASiteKey() {
        assert(editResponse(CAPTCHA_REFUSED).getEditResult()!!.hCaptchaSiteKey() == "test-site-key")
        assert(editResponse(FANCY_CAPTCHA_REFUSED).getEditResult()!!.hCaptchaSiteKey() == null)
        assert(editResponse(SAVED).getEditResult()!!.hCaptchaSiteKey() == null)
    }

    /**
     * Test that a caption refused until an hCaptcha is solved is sent again with the token
     */
    @Test
    fun testSetCaptionsSolvesCaptchaAndSendsItAgain() {
        solvedCaptcha = "solved-token"
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        whenever(pageEditInterface.postCaptionsByEntityId("summary", "M1", "en", "caption", null, "test"))
            .thenReturn(Observable.error(wikibaseCaptchaRefusal()))
        whenever(pageEditInterface.postCaptionsByEntityId("summary", "M1", "en", "caption", "solved-token", "test"))
            .thenReturn(Observable.just(captionResponse(WIKIBASE_SAVED)))

        pageEditClient.setCaptions("summary", "title", "en", "caption", "M1").test().assertValue(1)

        assertEquals("test-site-key", askedSiteKey)
    }

    /**
     * Test that a caption whose hCaptcha was closed fails like before, without a second request
     */
    @Test
    fun testSetCaptionsFailsWhenCaptchaIsNotSolved() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        whenever(pageEditInterface.postCaptions("summary", "title", "en", "caption", null, "test"))
            .thenReturn(Observable.error(wikibaseCaptchaRefusal()))

        pageEditClient.setCaptions("summary", "title", "en", "caption").test().assertValue(0)

        verify(pageEditInterface, never()).postCaptions(any(), any(), any(), any(), isNotNull(), any())
    }

    /**
     * Test that the site key is read from a Wikibase error, the way Retrofit reads the reply
     */
    @Test
    fun testWikibaseRefusalGivesTheSiteKey() {
        assertEquals("test-site-key", wikibaseCaptchaRefusal().hCaptchaSiteKey())
    }

    private fun editResponse(json: String): Edit = Gson().fromJson(json, Edit::class.java)

    private fun captionResponse(json: String): MwPostResponse =
        GsonUtil.defaultGson.fromJson(json, MwPostResponse::class.java)

    private fun wikibaseCaptchaRefusal(): MwException =
        org.junit.Assert.assertThrows(MwException::class.java) { captionResponse(WIKIBASE_CAPTCHA_REFUSED) }

    private companion object {
        // Shape of the reply to action=edit when a new account has to solve hCaptcha first
        const val CAPTCHA_REFUSED =
            """{"edit":{"captcha":{"type":"hcaptcha","mime":"application/javascript",""" +
                """"key":"test-site-key","error":"missing-token"},"result":"Failure"}}"""
        const val FANCY_CAPTCHA_REFUSED =
            """{"edit":{"captcha":{"type":"image","mime":"image/png","id":"123"},"result":"Failure"}}"""
        const val SAVED = """{"edit":{"result":"Success","pageid":1,"title":"title"}}"""

        // Shape of a Wikibase reply (errorformat=plaintext) when a new account has to solve hCaptcha first
        const val WIKIBASE_CAPTCHA_REFUSED =
            """{"errors":[{"code":"failed-save","text":"The save has failed.","data":{"messages":[""" +
                """{"name":"captcha-edit-fail","parameters":[]}],"captcha":{"type":"hcaptcha",""" +
                """"mime":"application/javascript","key":"test-site-key","error":"missing-token"}},""" +
                """"module":"main"}]}"""
        const val WIKIBASE_SAVED = """{"entity":{"id":"M1"},"success":1}"""
    }
}
