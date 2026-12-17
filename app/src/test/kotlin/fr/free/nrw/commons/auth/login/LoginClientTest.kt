package fr.free.nrw.commons.auth.login

import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import fr.free.nrw.commons.actions.CaptchaSolver
import fr.free.nrw.commons.wikidata.WikidataConstants.WIKIPEDIA_URL
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.IOException

class LoginClientTest {
    @Mock
    private lateinit var loginInterface: LoginInterface

    @Mock
    private lateinit var mockCall: Call<MwQueryResponse?>

    @Mock
    private lateinit var callback: LoginCallback

    @Mock
    private lateinit var captchaSolver: CaptchaSolver

    private lateinit var loginClient: LoginClient

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
        `when`(loginInterface.getLoginToken()).thenReturn(mockCall)
        loginClient = LoginClient(loginInterface, captchaSolver)
    }

    @After
    fun tearDown() {
        RxJavaPlugins.reset()
        RxAndroidPlugins.reset()
    }

    @Test
    fun testLoginRequestDataClass() {
        val request =
            LoginRequest(
                username = "testUser",
                password = "testPassword",
                twoFactorCode = "123456",
                userLanguage = "en",
            )
        assertEquals("testUser", request.username)
        assertEquals("testPassword", request.password)
        assertEquals("123456", request.twoFactorCode)
        assertEquals("en", request.userLanguage)
    }

    @Test
    fun testRequestTriggersGetLoginToken() {
        loginClient.request("username", "password", callback)
        verify(loginInterface).getLoginToken()
    }

    @Test
    fun testCancelCancelsTokenCall() {
        loginClient.request("username", "password", callback)
        loginClient.cancel()
        verify(mockCall).cancel()
    }

    @Test
    fun testApiErrorResponseGivesLoginFailedException() {
        val loginCall = mock(Call::class.java) as Call<LoginResponse?>
        `when`(
            loginInterface.postLogIn("user", "pw", "token", "en", WIKIPEDIA_URL, null),
        ).thenReturn(loginCall)
        val body =
            Gson().fromJson(
                """{"errors":[{"code":"badtoken","text":"Invalid CSRF token."}]}""",
                LoginResponse::class.java,
            )

        loginClient.login(
            LoginRequest("user", "pw", loginToken = "token", userLanguage = "en"),
            callback,
        )

        val callbackCaptor = argumentCaptor<Callback<LoginResponse?>>()
        verify(loginCall).enqueue(callbackCaptor.capture())
        callbackCaptor.firstValue.onResponse(loginCall, Response.success(body))

        val errorCaptor = argumentCaptor<Throwable>()
        verify(callback).error(errorCaptor.capture())
        assertTrue(errorCaptor.firstValue is LoginFailedException)
        assertEquals("Invalid CSRF token.", errorCaptor.firstValue.message)
    }

    @Test
    fun captchaRefusalShowsCaptchaAndRetriesWithTheAnswer() {
        val firstCall = stubLogin(captchaWord = null)
        val retryCall = stubLogin(captchaWord = "captcha-token")
        stubLoginInfo(H_CAPTCHA_LOGIN_INFO)
        `when`(captchaSolver.solve("site-key")).thenReturn("captcha-token")

        login()
        answer(firstCall, CAPTCHA_REFUSAL)

        verify(captchaSolver).solve("site-key")
        verify(retryCall).enqueue(any())
        verify(callback, never()).error(any())
    }

    @Test
    fun closedCaptchaShowsTheWikiMessage() {
        val firstCall = stubLogin(captchaWord = null)
        stubLoginInfo(H_CAPTCHA_LOGIN_INFO)
        `when`(captchaSolver.solve("site-key")).thenReturn(null)

        login()
        answer(firstCall, CAPTCHA_REFUSAL)

        verify(loginInterface, times(1)).postLogIn(any(), any(), any(), any(), any(), anyOrNull())
        assertEquals(CAPTCHA_MESSAGE, capturedError().message)
    }

    @Test
    fun captchaTheAppCannotShowGivesTheWikiMessage() {
        val firstCall = stubLogin(captchaWord = null)
        stubLoginInfo("""{"query":{"authmanagerinfo":{"requests":[{"id":"Other","metadata":[]}]}}}""")

        login()
        answer(firstCall, CAPTCHA_REFUSAL)

        verifyNoInteractions(captchaSolver)
        assertEquals(CAPTCHA_MESSAGE, capturedError().message)
    }

    @Test
    fun failedCaptchaLookupGivesTheWikiMessage() {
        val firstCall = stubLogin(captchaWord = null)
        val infoCall = mock(Call::class.java) as Call<MwQueryResponse?>
        `when`(infoCall.execute()).thenThrow(IOException("offline"))
        `when`(loginInterface.getAuthManagerInfoForLogin()).thenReturn(infoCall)

        login()
        answer(firstCall, CAPTCHA_REFUSAL)

        verifyNoInteractions(captchaSolver)
        assertEquals(CAPTCHA_MESSAGE, capturedError().message)
    }

    @Test
    fun refusedAgainAfterTheCaptchaDoesNotAskTwice() {
        val firstCall = stubLogin(captchaWord = null)
        val retryCall = stubLogin(captchaWord = "captcha-token")
        stubLoginInfo(H_CAPTCHA_LOGIN_INFO)
        `when`(captchaSolver.solve("site-key")).thenReturn("captcha-token")

        login()
        answer(firstCall, CAPTCHA_REFUSAL)
        answer(retryCall, CAPTCHA_REFUSAL)

        verify(captchaSolver, times(1)).solve(any())
        assertEquals(CAPTCHA_MESSAGE, capturedError().message)
    }

    @Test
    fun wrongPasswordDoesNotAskForCaptcha() {
        val firstCall = stubLogin(captchaWord = null)

        login()
        answer(
            firstCall,
            """{"clientlogin":{"status":"FAIL","message":"Incorrect password.","messagecode":"wrongpassword"}}""",
        )

        verifyNoInteractions(captchaSolver)
        assertEquals("Incorrect password.", capturedError().message)
    }

    @Test
    fun hCaptchaSiteKeyIsReadFromLoginInfo() {
        val gson = Gson()
        assertEquals(
            "site-key",
            gson.fromJson(H_CAPTCHA_LOGIN_INFO, MwQueryResponse::class.java).query()?.hCaptchaSiteKey(),
        )
        assertNull(
            gson
                .fromJson("""{"query":{"authmanagerinfo":{"requests":[]}}}""", MwQueryResponse::class.java)
                .query()
                ?.hCaptchaSiteKey(),
        )
    }

    private fun login() =
        loginClient.login(
            LoginRequest("user", "pw", loginToken = "token", userLanguage = "en"),
            callback,
        )

    private fun stubLogin(captchaWord: String?): Call<LoginResponse?> {
        val call = mock(Call::class.java) as Call<LoginResponse?>
        `when`(loginInterface.postLogIn("user", "pw", "token", "en", WIKIPEDIA_URL, captchaWord))
            .thenReturn(call)
        return call
    }

    private fun stubLoginInfo(json: String) {
        val call = mock(Call::class.java) as Call<MwQueryResponse?>
        `when`(call.execute()).thenReturn(Response.success(Gson().fromJson(json, MwQueryResponse::class.java)))
        `when`(loginInterface.getAuthManagerInfoForLogin()).thenReturn(call)
    }

    private fun answer(
        call: Call<LoginResponse?>,
        json: String,
    ) {
        val callbackCaptor = argumentCaptor<Callback<LoginResponse?>>()
        verify(call).enqueue(callbackCaptor.capture())
        callbackCaptor.firstValue.onResponse(call, Response.success(Gson().fromJson(json, LoginResponse::class.java)))
    }

    private fun capturedError(): Throwable {
        val errorCaptor = argumentCaptor<Throwable>()
        verify(callback).error(errorCaptor.capture())
        return errorCaptor.firstValue
    }

    private companion object {
        const val CAPTCHA_MESSAGE = "An additional verification step is required. Please submit the form again."
        const val CAPTCHA_REFUSAL =
            """{"clientlogin":{"status":"FAIL","message":"$CAPTCHA_MESSAGE","messagecode":"captcha-login-required"}}"""
        const val H_CAPTCHA_LOGIN_INFO =
            """{"query":{"authmanagerinfo":{"requests":[
                {"id":"MediaWiki\\Auth\\PasswordAuthenticationRequest","metadata":{}},
                {"id":"MediaWiki\\Extension\\ConfirmEdit\\hCaptcha\\HCaptchaAuthenticationRequest",
                 "metadata":{"type":"hcaptcha","mime":"application/javascript","key":"site-key"}}
            ]}}}"""
    }
}
