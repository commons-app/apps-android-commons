package fr.free.nrw.commons.auth

import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class OAuthTokenAuthenticatorTest {
    private lateinit var mockWebServer: MockWebServer
    private val sessionManager: SessionManager = mock()

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun refreshesTokenAndRetriesRequestOn401() {
        whenever(sessionManager.userName).thenReturn("TestUser")
        whenever(sessionManager.getAccessToken()).thenReturn("expired_token")
        whenever(sessionManager.refreshToken).thenReturn("valid_refresh_token")

        // 1st response: 401 from protected API
        mockWebServer.enqueue(MockResponse().setResponseCode(401))
        // 2nd response: token refresh endpoint returns new tokens
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"access_token":"fresh_token","refresh_token":"rotated_refresh_token","expires_in":14400}""",
                ),
        )
        // 3rd response: retried API call succeeds
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody("""{"result":"ok"}"""))

        val authenticator =
            OAuthTokenAuthenticator(
                sessionManagerProvider = { sessionManager },
                tokenRefreshClient = OkHttpClient(),
                tokenEndpointUrl = mockWebServer.url("/w/rest.php/oauth2/access_token").toString(),
                clientId = "test_client_id",
            )

        val client =
            OkHttpClient
                .Builder()
                .authenticator(authenticator)
                .build()

        val response =
            client
                .newCall(
                    Request
                        .Builder()
                        .url(mockWebServer.url("/w/api.php"))
                        .header("Authorization", "Bearer expired_token")
                        .build(),
                ).execute()

        assertEquals(200, response.code)
        verify(sessionManager).updateOAuthAccount("TestUser", "fresh_token", "rotated_refresh_token")

        val initialApiReq = mockWebServer.takeRequest()
        assertEquals("Bearer expired_token", initialApiReq.getHeader("Authorization"))

        val refreshReq = mockWebServer.takeRequest()
        assertEquals("/w/rest.php/oauth2/access_token", refreshReq.path)
        val refreshBody = refreshReq.body.readUtf8()
        assert(refreshBody.contains("grant_type=refresh_token"))
        assert(refreshBody.contains("refresh_token=valid_refresh_token"))

        val retriedApiReq = mockWebServer.takeRequest()
        assertEquals("Bearer fresh_token", retriedApiReq.getHeader("Authorization"))
    }

    @Test
    fun returnsNullWhenRefreshFailsToPreventInfiniteLoop() {
        whenever(sessionManager.getAccessToken()).thenReturn("expired_token")
        whenever(sessionManager.refreshToken).thenReturn("revoked_refresh_token")

        mockWebServer.enqueue(MockResponse().setResponseCode(401))
        mockWebServer.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"invalid_grant"}"""))

        val authenticator =
            OAuthTokenAuthenticator(
                sessionManagerProvider = { sessionManager },
                tokenRefreshClient = OkHttpClient(),
                tokenEndpointUrl = mockWebServer.url("/w/rest.php/oauth2/access_token").toString(),
                clientId = "test_client_id",
            )

        val client =
            OkHttpClient
                .Builder()
                .authenticator(authenticator)
                .build()

        val response =
            client
                .newCall(
                    Request
                        .Builder()
                        .url(mockWebServer.url("/w/api.php"))
                        .header("Authorization", "Bearer expired_token")
                        .build(),
                ).execute()

        assertEquals(401, response.code)
        assertNotNull(response)
    }

    @Test
    fun ignores401WithoutBearerAuthorizationHeader() {
        val authenticator =
            OAuthTokenAuthenticator(
                sessionManagerProvider = { sessionManager },
                tokenRefreshClient = OkHttpClient(),
                tokenEndpointUrl = mockWebServer.url("/w/rest.php/oauth2/access_token").toString(),
                clientId = "test_client_id",
            )

        mockWebServer.enqueue(MockResponse().setResponseCode(401))
        val client =
            OkHttpClient
                .Builder()
                .authenticator(authenticator)
                .build()

        val response =
            client
                .newCall(
                    Request
                        .Builder()
                        .url(mockWebServer.url("/w/api.php"))
                        .build(),
                ).execute()

        assertEquals(401, response.code)
        assertNull(response.priorResponse)
    }
}
