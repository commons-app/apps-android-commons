package fr.free.nrw.commons.actions

import fr.free.nrw.commons.wikidata.WikidataConstants.MW_API_PREFIX
import fr.free.nrw.commons.wikidata.model.edit.Edit
import fr.free.nrw.commons.wikidata.mwapi.MwPostResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import io.reactivex.Observable
import io.reactivex.Single
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * This interface facilitates wiki commons page editing services to the Networking module
 * which provides all network related services used by the app.
 *
 * This interface posts a form encoded request to the wikimedia API
 * with editing action as argument to edit a particular page
 */
@Suppress("LongParameterList")
interface PageEditInterface {
    /**
     * This method posts such that the Content which the page
     * has will be completely replaced by the value being passed to the
     * "text" field of the encoded form data
     * @param title    Title of the page to edit. Cannot be used together with pageid.
     * @param summary  Edit summary. Also section title when section=new and sectiontitle is not set
     * @param text     Holds the page content
     * @param baseRevision Revision the text is based on, so that MediaWiki merges the edits made since
     * then, or refuses this one. Without it, those edits are overwritten.
     * @param token    A "csrf" token
     */
    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=edit")
    fun postEdit(
        @Field("title") title: String,
        @Field("summary") summary: String,
        @Field("text") text: String,
        @Field("baserevid") baseRevision: Long?,
        @Field("captchaword") captchaWord: String?,
        // NOTE: This csrf shold always be sent as the last field of form data
        @Field("token") token: String,
    ): Observable<Edit>

    /** Creates a page only if it does not already exist. */
    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=edit&createonly=1")
    fun postCreateOnly(
        @Field("title") title: String,
        @Field("summary") summary: String,
        @Field("text") text: String,
        @Field("captchaword") captchaWord: String?,
        @Field("token") token: String,
    ): Observable<Edit>

    /**
     * This method creates or edits a page for nearby items.
     *
     * @param title           Title of the page to edit. Cannot be used together with pageid.
     * @param summary         Edit summary. Also used as the section title when section=new and sectiontitle is not set.
     * @param text            Text of the page.
     * @param contentformat   Format of the content (e.g., "text/x-wiki").
     * @param contentmodel    Model of the content (e.g., "wikitext").
     * @param minor           Whether the edit is a minor edit.
     * @param recreate        Whether to recreate the page if it does not exist.
     * @param token           A "csrf" token. This should always be sent as the last field of form data.
     */
    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=edit")
    fun postCreate(
        @Field("title") title: String,
        @Field("summary") summary: String,
        @Field("text") text: String,
        @Field("contentformat") contentformat: String,
        @Field("contentmodel") contentmodel: String,
        @Field("minor") minor: Boolean,
        @Field("recreate") recreate: Boolean,
        @Field("captchaword") captchaWord: String?,
        // NOTE: This csrf shold always be sent as the last field of form data
        @Field("token") token: String,
    ): Observable<Edit>

    /**
     * This method posts such that the Content which the page
     * has will be appended with the value being passed to the
     * "appendText" field of the encoded form data
     * @param title    Title of the page to edit. Cannot be used together with pageid.
     * @param summary  Edit summary. Also section title when section=new and sectiontitle is not set
     * @param appendText Text to add to the end of the page
     * @param token    A "csrf" token
     */
    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=edit")
    fun postAppendEdit(
        @Field("title") title: String,
        @Field("summary") summary: String,
        @Field("appendtext") appendText: String,
        @Field("captchaword") captchaWord: String?,
        @Field("token") token: String,
    ): Observable<Edit>

    /**
     * This method posts such that the Content which the page
     * has will be prepended with the value being passed to the
     * "prependText" field of the encoded form data
     * @param title    Title of the page to edit. Cannot be used together with pageid.
     * @param summary  Edit summary. Also section title when section=new and sectiontitle is not set
     * @param prependText Text to add to the beginning of the page
     * @param token    A "csrf" token
     */
    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=edit")
    fun postPrependEdit(
        @Field("title") title: String,
        @Field("summary") summary: String,
        @Field("prependtext") prependText: String,
        @Field("captchaword") captchaWord: String?,
        @Field("token") token: String,
    ): Observable<Edit>

    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=edit&section=new")
    fun postNewSection(
        @Field("title") title: String,
        @Field("summary") summary: String,
        @Field("sectiontitle") sectionTitle: String,
        @Field("text") sectionText: String,
        @Field("captchaword") captchaWord: String?,
        @Field("token") token: String,
    ): Observable<Edit>

    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=wbsetlabel&format=json&site=commonswiki&formatversion=2")
    fun postCaptions(
        @Field("summary") summary: String,
        @Field("title") title: String,
        @Field("language") language: String,
        @Field("value") value: String,
        @Field("captchaword") captchaWord: String?,
        @Field("token") token: String,
    ): Observable<MwPostResponse>

    /**
     * Sets a caption on the file's MediaInfo entity. Upload uses this id form;
     * site and title lookups from the edit screen were not stored.
     */
    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=wbsetlabel&format=json&formatversion=2")
    fun postCaptionsByEntityId(
        @Field("summary") summary: String,
        @Field("id") entityId: String,
        @Field("language") language: String,
        @Field("value") value: String,
        @Field("captchaword") captchaWord: String?,
        @Field("token") token: String,
    ): Observable<MwPostResponse>

    /**
     * Gets the wiki text for the provided file name.
     *
     * @param title The title (name) of the file to fetch wiki text for.
     * @return A Single emitting the wiki query response.
     */
    @GET(MW_API_PREFIX + "action=query&prop=revisions&rvprop=ids|content|timestamp&rvlimit=1&converttitles=")
    fun getWikiText(
        @Query("titles") title: String,
    ): Single<MwQueryResponse?>
}
