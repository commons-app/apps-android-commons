package fr.free.nrw.commons.auth

import com.google.gson.Gson
import fr.free.nrw.commons.BuildConfig
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.auth.login.OAuthTokenResponse
import okhttp3.Authenticator
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import timber.log.Timber
import java.io.IOException

class OAuthTokenAuthenticator(
    private val sessionManagerProvider: () -> SessionManager? = {
        CommonsApplication.instance?.sessionManager
    },
    private val tokenRefreshClient: OkHttpClient = OkHttpClient(),
    private val tokenEndpointUrl: String = defaultTokenEndpointUrl(),
    private val clientId: String = BuildConfig.OAUTH_CLIENT_ID,
) : Authenticator {
    constructor(sessionManager: SessionManager) : this({ sessionManager })

    @Throws(IOException::class)
    override fun authenticate(
        route: Route?,
        response: Response,
    ): Request? {
        val request = response.request
        val sentAuthHeader = request.header("Authorization")
        val sessionManager = sessionManagerProvider()
        val storedRefreshToken = sessionManager?.refreshToken

        val canRefresh =
            responseCount(response) < MAX_AUTH_RETRIES &&
                sentAuthHeader != null &&
                sentAuthHeader.startsWith("Bearer ") &&
                sessionManager != null &&
                !storedRefreshToken.isNullOrEmpty() &&
                clientId.isNotBlank()

        return if (canRefresh) {
            synchronized(this) {
                refreshAndBuildRequest(request, sentAuthHeader!!, sessionManager!!, storedRefreshToken!!)
            }
        } else {
            null
        }
    }

    private fun refreshAndBuildRequest(
        request: Request,
        sentAuthHeader: String,
        sessionManager: SessionManager,
        storedRefreshToken: String,
    ): Request? {
        val latestAccessToken = sessionManager.getAccessToken()
        val newToken =
            if (!latestAccessToken.isNullOrEmpty() && "Bearer $latestAccessToken" != sentAuthHeader) {
                latestAccessToken
            } else {
                executeRefreshRequest(storedRefreshToken)?.accessToken?.takeIf { it.isNotEmpty() }?.also { fresh ->
                    // Note: refresh_token rotation handled inside executeRefreshRequest
                }
            }

        return newToken?.let {
            request
                .newBuilder()
                .header("Authorization", "Bearer $it")
                .build()
        }
    }

    private fun executeRefreshRequest(refreshToken: String): OAuthTokenResponse? {
        val formBody =
            FormBody
                .Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("client_id", clientId)
                .build()

        val refreshRequest =
            Request
                .Builder()
                .url(tokenEndpointUrl)
                .post(formBody)
                .build()

        return try {
            tokenRefreshClient.newCall(refreshRequest).execute().use { refreshResponse ->
                if (refreshResponse.isSuccessful) {
                    refreshResponse.body?.string()?.let(::parseAndPersistTokenResponse)
                } else {
                    Timber.w("OAuth token refresh failed with HTTP %d", refreshResponse.code)
                    null
                }
            }
        } catch (e: IOException) {
            Timber.e(e, "Network error while refreshing OAuth token")
            null
        }
    }

    private fun parseAndPersistTokenResponse(bodyString: String): OAuthTokenResponse? {
        val tokenResponse = Gson().fromJson(bodyString, OAuthTokenResponse::class.java)
        val freshAccessToken = tokenResponse?.accessToken
        val sessionManager = sessionManagerProvider()
        val username = sessionManager?.userName
        if (!freshAccessToken.isNullOrEmpty() && !username.isNullOrEmpty()) {
            sessionManager.updateOAuthAccount(
                username = username,
                accessToken = freshAccessToken,
                refreshToken = tokenResponse.refreshToken.orEmpty(),
            )
        }
        return tokenResponse
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    companion object {
        private const val MAX_AUTH_RETRIES = 2

        fun defaultTokenEndpointUrl(): String {
            val baseUrl = BuildConfig.COMMONS_URL.toHttpUrlOrNull()
            return if (baseUrl != null) {
                "${baseUrl.scheme}://${baseUrl.host}/w/rest.php/oauth2/access_token"
            } else {
                "https://commons.wikimedia.org/w/rest.php/oauth2/access_token"
            }
        }
    }
}
