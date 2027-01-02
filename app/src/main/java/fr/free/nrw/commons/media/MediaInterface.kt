package fr.free.nrw.commons.media

import fr.free.nrw.commons.SUPPRESS_ERROR_LOG_HEADER
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import io.reactivex.Single
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query
import retrofit2.http.QueryMap

// Suppressed TooManyFunctions because each function is one Retrofit endpoint for
// Commons media queries, and splitting them would only move endpoints between interfaces.

/**
 * Interface for interacting with Commons media related APIs
 */
@Suppress("TooManyFunctions")
interface MediaInterface {
    /**
     * Checks if a page exists or not.
     *
     * @param title the title of the page to be checked
     * @return
     */
    @GET("w/api.php?action=query&format=json&formatversion=2")
    fun checkPageExistsUsingTitle(
        @Query("titles") title: String?,
    ): Single<MwQueryResponse>

    /**
     * Check if file exists
     *
     * @param aisha1 the SHA of the media file to be checked
     * @return
     */
    @GET("w/api.php?action=query&format=json&formatversion=2&list=allimages")
    fun checkFileExistsUsingSha(
        @Query("aisha1") aisha1: String?,
    ): Single<MwQueryResponse>

    /**
     * Lists the files that have this SHA-1, with who uploaded each one
     *
     * @param aisha1 the SHA-1 of the file, in hex
     */
    @GET("w/api.php?action=query&format=json&formatversion=2&list=allimages&aiprop=user")
    fun getFilesUsingSha(
        @Query("aisha1") aisha1: String,
    ): Single<MwQueryResponse>

    /**
     * This method retrieves a list of Media objects filtered using image generator query
     *
     * @param category     the category name. Must start with "Category:"
     * @param itemLimit    how many images are returned
     * @param continuation the continuation string from the previous query or empty map
     * @return
     */
    @GET(
        "w/api.php?action=query&format=json&formatversion=2" + // Basic parameters
            "&generator=categorymembers&gcmtype=file&gcmsort=timestamp&gcmdir=desc$MEDIA_PARAMS", // Category parameters
    )
    fun getMediaListFromCategory(
        @Query("gcmtitle") category: String?,
        @Query("gcmlimit") itemLimit: Int,
        @QueryMap continuation: Map<String, String>,
    ): Single<MwQueryResponse>

    /**
     * This method retrieves a list of Media objects for a given user name
     *
     * @param username     user's Wikimedia Commons username.
     * @param itemLimit    how many images are returned
     * @param continuation the continuation string from the previous query or empty map
     * @return
     */
    @GET(
        "w/api.php?action=query&format=json&formatversion=2" + // Basic parameters
            "&generator=allimages&gaisort=timestamp&gaidir=older$MEDIA_PARAMS",
    )
    @Headers("Cache-Control: no-cache")
    fun getMediaListForUser(
        @Query("gaiuser") username: String?,
        @Query("gailimit") itemLimit: Int,
        @QueryMap(encoded = true) continuation: Map<String, String>,
    ): Single<MwQueryResponse>

    /**
     * Fetches only the page metadata (without imageinfo or thumbnails) for the user's most recent
     * upload, used as a lightweight check before triggering a full refresh.
     *
     * @param username user's Wikimedia Commons username.
     */
    @GET(
        "w/api.php?action=query&format=json&formatversion=2" +
            "&generator=allimages&gaisort=timestamp&gaidir=older&gailimit=1",
    )
    @Headers(SUPPRESS_ERROR_LOG_HEADER, "Cache-Control: no-cache")
    fun getLatestMediaForUser(
        @Query("gaiuser") username: String?,
    ): Single<MwQueryResponse>

    /**
     * This method retrieves a list of Media objects filtered using image generator query
     *
     * @param keyword      the searched keyword
     * @param itemLimit    how many images are returned
     * @param offset       the offset in the result set
     * @return
     */
    @GET(
        "w/api.php?action=query&format=json&formatversion=2" + // Basic parameters
            "&generator=search&gsrwhat=text&gsrnamespace=6$MEDIA_PARAMS", // Search parameters
    )
    fun getMediaListFromSearch(
        @Query("gsrsearch") keyword: String?,
        @Query("gsrlimit") itemLimit: Int,
        @Query("gsroffset") offset: Int,
    ): Single<MwQueryResponse>

    /**
     * This method retrieves a list of Media objects filtered using list geosearch query. Example:
     * Keep the example API URL intact for copy/paste.
     * https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&generator=geosearch&ggsnamespace=6&prop=imageinfo|coordinates&iiprop=url|extmetadata|user|mime|mediatype&&iiurlwidth=640&iiextmetadatafilter=DateTime|Categories|GPSLatitude|GPSLongitude|ImageDescription|DateTimeOriginal|Artist|LicenseShortName|LicenseUrl&ggscoord=37.45579%7C-122.31369&ggslimit=30&ggsradius=10000
     *
     * @param location     the search location
     * @param itemLimit    how many images are returned
     * @return
     */
    @Suppress("MaxLineLength")
    @GET(
        "w/api.php?action=query&format=json&formatversion=2" + // Basic parameters
            "&generator=geosearch&ggsnamespace=6$MEDIA_PARAMS", // Search parameters
    )
    fun getMediaListFromGeoSearch(
        @Query("ggscoord") location: String?,
        @Query("ggslimit") itemLimit: Int,
        @Query("ggsradius") radius: Int,
    ): Single<MwQueryResponse>

    /**
     * Fetches Media object from the imageInfo API
     *
     * @param title       the tiles to be searched for. Can be filename or template name
     * @return
     */
    @GET("w/api.php?action=query&format=json&formatversion=2$MEDIA_PARAMS_WITH_CATEGORY_DETAILS")
    fun getMedia(
        @Query("titles") title: String?,
    ): Single<MwQueryResponse>

    /**
     * Fetches Media object from the imageInfo API but suppress (known) errors
     *
     * @param title       the tiles to be searched for. Can be filename or template name
     * @return
     */
    @GET("w/api.php?action=query&format=json&formatversion=2$MEDIA_PARAMS_WITH_CATEGORY_DETAILS")
    @Headers(SUPPRESS_ERROR_LOG_HEADER, "Cache-Control: no-cache")
    fun getMediaSuppressingErrors(
        @Query("titles") title: String?,
    ): Single<MwQueryResponse>

    /**
     * Fetches Media object from the imageInfo API
     *
     * @param pageIds       the ids to be searched for
     * @return
     */
    @GET("w/api.php?action=query&format=json&formatversion=2$MEDIA_PARAMS")
    @Headers(SUPPRESS_ERROR_LOG_HEADER, "Cache-Control: no-cache")
    fun getMediaById(
        @Query("pageids") pageIds: String?,
    ): Single<MwQueryResponse>

    /**
     * Retrieves playback sources and timed text tracks for a media file.
     *
     * The original file's URL, MIME type, size, and stream metadata are
     * included so it can be offered as a playback source too.
     *
     * @param title the title of the requested media file
     * @return a single that emits the MediaWiki query response
     */
    @GET(
        "w/api.php?action=query&format=json&formatversion=2" +
            "&prop=videoinfo&viprop=derivatives|timedtext|url|mime|size|metadata",
    )
    fun getMediaInfo(
        @Query("titles") title: String,
    ): Single<MwQueryResponse>

    /**
     * Asks Commons for a preview of a file that is at least this wide, for example a PNG of an SVG.
     * Commons picks one of the widths it serves and returns that preview's link as the thumburl.
     *
     * @param title the title of the file, for example "File:Map.svg"
     * @param width the smallest width wanted, in pixels
     * @return a single that emits the MediaWiki query response
     */
    @GET("w/api.php?action=query&format=json&formatversion=2&prop=imageinfo&iiprop=url")
    fun getPreview(
        @Query("titles") title: String,
        @Query("iiurlwidth") width: Int,
    ): Single<MwQueryResponse>

    /**
     * Fetches Media object from the imageInfo API
     * Passes an image generator parameter
     *
     * @param title       the tiles to be searched for. Can be filename or template name
     * @return
     */
    @GET("w/api.php?action=query&format=json&formatversion=2&generator=images$MEDIA_PARAMS")
    fun getMediaWithGenerator(
        @Query("titles") title: String?,
    ): Single<MwQueryResponse>

    @GET("w/api.php?format=json&action=parse&prop=text")
    @Headers(SUPPRESS_ERROR_LOG_HEADER)
    fun getPageHtml(
        @Query("page") title: String?,
    ): Single<MwParseResponse>

    /**
     * Fetches caption using file name
     *
     * @param filename name of the file to be used for fetching captions
     */
    @GET("w/api.php?action=wbgetentities&props=labels&format=json&languagefallback=1")
    fun fetchCaptionByFilename(
        @Query("language") language: String?,
        @Query("titles") filename: String?,
    ): Single<MwQueryResponse>

    /**
     * Fetches list of images from a depiction entity
     * @param query depictionEntityId
     * @param srlimit the number of items to fetch
     * @param sroffset number od depictions already fetched, this is useful in implementing pagination
     */
    @GET(
        "w/api.php?action=query&format=json&formatversion=2" + // Basic parameters
            "&generator=search&gsrnamespace=6$MEDIA_PARAMS", // Search parameters
    )
    fun fetchImagesForDepictedItem(
        @Query("gsrsearch") query: String?,
        @Query("gsrlimit") srlimit: String?,
        @Query("gsroffset") sroffset: String?,
    ): Single<MwQueryResponse>

    companion object {
        /**
         * Retrieved thumbnail height will be about this tall, but must be at least this height.
         * A larger number means higher thumbnail resolution but more network usage.
         */
        const val THUMB_HEIGHT_PX = 450

        const val MEDIA_PARAMS =
            "&prop=imageinfo|coordinates&iiprop=url|extmetadata|user|mime|mediatype&&iiurlheight=" +
                THUMB_HEIGHT_PX +
                "&iiextmetadatafilter=DateTime|Categories|GPSLatitude|GPSLongitude|" +
                "ImageDescription|DateTimeOriginal|Artist|LicenseShortName|LicenseUrl"

        /**
         * fetches category detail(title, hidden) for each category along with File information
         */
        const val MEDIA_PARAMS_WITH_CATEGORY_DETAILS =
            "&cllimit=max&clprop=hidden&prop=categories|imageinfo&iiprop=url|extmetadata|user|" +
                "mime|mediatype&&iiurlheight=" +
                THUMB_HEIGHT_PX +
                "&iiextmetadatafilter=DateTime|GPSLatitude|GPSLongitude|ImageDescription|" +
                "DateTimeOriginal|Artist|LicenseShortName|LicenseUrl"
    }
}
