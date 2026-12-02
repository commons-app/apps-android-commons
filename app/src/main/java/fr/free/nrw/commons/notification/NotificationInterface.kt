package fr.free.nrw.commons.notification

import fr.free.nrw.commons.wikidata.WikidataConstants.MW_API_PREFIX
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import io.reactivex.Observable
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query

interface NotificationInterface {
    @Headers("Cache-Control: no-cache")
    @GET(MW_API_PREFIX + "action=query&meta=notifications&notprop=count")
    fun getUnreadNotificationCount(
        @Query("notwikis") wikiList: String?,
    ): Observable<MwQueryResponse?>

    @Headers("Cache-Control: no-cache")
    @GET(MW_API_PREFIX + "action=query&meta=notifications&notformat=model&notlimit=max")
    fun getAllNotifications(
        @Query("notwikis") wikiList: String?,
        @Query("notfilter") filter: String?,
        @Query("notcontinue") continueStr: String?,
    ): Observable<MwQueryResponse?>

    /**
     * Fetches the given revisions, each with the page it belongs to and, for a file page, a thumbnail.
     *
     * @param revisionIds at most 50 revision ids, separated by "|"
     */
    @GET(MW_API_PREFIX + "action=query&prop=revisions|imageinfo&rvprop=ids&iiprop=url&iiurlwidth=250")
    fun getRevisions(
        @Query("revids") revisionIds: String,
    ): Observable<MwQueryResponse?>

    @FormUrlEncoded
    @Headers("Cache-Control: no-cache")
    @POST(MW_API_PREFIX + "action=echomarkread")
    fun markRead(
        @Field("token") token: String,
        @Field("list") readList: String?,
        @Field("unreadlist") unreadList: String?,
        @Field("wikis") wikis: String?,
    ): Observable<MwQueryResponse?>
}
