package fr.free.nrw.commons.auth.login

import fr.free.nrw.commons.wikidata.WikidataConstants.MW_API_PREFIX
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import io.reactivex.Observable
import retrofit2.Call
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query

// Retrofit API interface methods require distinct @Field parameters mapped to MediaWiki API endpoints.
@Suppress("LongParameterList")
interface LoginInterface {
    @Headers("Cache-Control: no-cache")
    @GET(MW_API_PREFIX + "action=query&meta=tokens&type=login")
    fun getLoginToken(): Call<MwQueryResponse?>

    @Headers("Cache-Control: no-cache")
    @FormUrlEncoded
    @POST(MW_API_PREFIX + "action=clientlogin&rememberMe=")
    fun postLogIn(
        @Field("username") user: String?,
        @Field("password") pass: String?,
        @Field("logintoken") token: String?,
        @Field("uselang") userLanguage: String?,
        @Field("loginreturnurl") url: String?,
        @Field("captchaWord") captchaWord: String?,
    ): Call<LoginResponse?>

    @Headers("Cache-Control: no-cache")
    @FormUrlEncoded
    @POST(MW_API_PREFIX + "action=clientlogin&rememberMe=")
    fun postLogIn(
        @Field("username") user: String?,
        @Field("password") pass: String?,
        @Field("retype") retypedPass: String?,
        @Field("OATHToken") twoFactorCode: String?,
        @Field("token") emailAuthToken: String?,
        @Field("logintoken") loginToken: String?,
        @Field("uselang") userLanguage: String?,
        @Field("logincontinue") loginContinue: Boolean,
    ): Call<LoginResponse?>

    /** Lists what the next login needs, e.g. a CAPTCHA after failed attempts. */
    @Headers("Cache-Control: no-cache")
    @GET(MW_API_PREFIX + "action=query&meta=authmanagerinfo&amirequestsfor=login")
    fun getAuthManagerInfoForLogin(): Call<MwQueryResponse?>

    @GET(MW_API_PREFIX + "action=query&meta=userinfo&list=users&usprop=groups|cancreate")
    fun getUserInfo(
        @Query("ususers") userName: String,
    ): Observable<MwQueryResponse?>

    @GET("w/rest.php/oauth2/resource/profile")
    fun getOAuthProfile(
        @Header("Authorization") bearerToken: String,
    ): Call<OAuthProfileResponse>

    @FormUrlEncoded
    @POST("w/rest.php/oauth2/access_token")
    fun grantOAuthToken(
        @Field("grant_type") grantType: String = "authorization_code",
        @Field("code") code: String,
        @Field("client_id") clientId: String,
        @Field("code_verifier") codeVerifier: String,
        @Field("redirect_uri") redirectUri: String,
    ): Call<OAuthTokenResponse>
}
