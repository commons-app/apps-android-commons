package fr.free.nrw.commons.wikidata.mwapi

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import fr.free.nrw.commons.wikidata.json.PostProcessingTypeAdapter.PostProcessable
import fr.free.nrw.commons.wikidata.model.BaseModel
import fr.free.nrw.commons.wikidata.model.notifications.Notification
import org.apache.commons.lang3.StringUtils

// Suppressed TooManyFunctions because the class is a MediaWiki query response holder whose
// methods only read response fields or post-process redirects and converted titles on pages.
@Suppress("TooManyFunctions")
class MwQueryResult :
    BaseModel(),
    PostProcessable {
    private val pages: List<MwQueryPage>? = null
    private val redirects: List<Redirect>? = null
    private val converted: List<ConvertedTitle>? = null

    @SerializedName("userinfo")
    private val userInfo: UserInfo? = null
    private val users: List<ListUserResponse>? = null
    private val tokens: Tokens? = null
    private val notifications: NotificationList? = null

    @SerializedName("allimages")
    private val allImages: List<ImageDetails>? = null

    @SerializedName("authmanagerinfo")
    private val authManagerInfo: AuthManagerInfo? = null

    fun pages(): List<MwQueryPage>? = pages

    fun firstPage(): MwQueryPage? = pages?.firstOrNull()

    fun allImages(): List<ImageDetails> = allImages ?: emptyList()

    fun userInfo(): UserInfo? = userInfo

    fun csrfToken(): String? = tokens?.csrf()

    fun loginToken(): String? = tokens?.login()

    /** Site key of the hCaptcha the wiki wants, from an authmanagerinfo query, or null if none. */
    fun hCaptchaSiteKey(): String? =
        authManagerInfo?.requests?.firstNotNullOfOrNull { request ->
            request.metadata
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?.takeIf { it.get("type")?.asStringOrNull() == "hcaptcha" }
                ?.get("key")
                ?.asStringOrNull()
                ?.takeIf { it.isNotEmpty() }
        }

    fun notifications(): NotificationList? = notifications

    fun getUserResponse(userName: String): ListUserResponse? =
        users?.find { StringUtils.capitalize(userName) == it.name() }

    fun images() =
        buildMap {
            pages?.forEach { page ->
                page.imageInfo()?.let {
                    put(page.title(), it)
                }
            }
        }

    override fun postProcess() {
        resolveConvertedTitles()
        resolveRedirectedTitles()
    }

    private fun resolveRedirectedTitles() {
        if (redirects == null || pages == null) {
            return
        }

        pages.forEach { page ->
            redirects.forEach { redirect ->
                // Note: Looks like result pages and redirects can also be matched on the "index"
                // property.  Confirm in the API docs and consider updating.
                if (page.title() == redirect.to()) {
                    applyRedirect(page, redirect)
                }
            }
        }
    }

    /**
     * Records that [page] was reached through [redirect]. A redirect to a section, like
     * "Target#Section", returns the page as "Target" with the section in `tofragment`, so the
     * section is added back to the title.
     */
    private fun applyRedirect(
        page: MwQueryPage,
        redirect: Redirect,
    ) {
        page.redirectFrom(redirect.from())
        val fragment = redirect.toFragment() ?: return
        page.appendTitleFragment(fragment)
    }

    private fun resolveConvertedTitles() {
        if (converted == null || pages == null) {
            return
        }

        converted.forEach { convertedTitle ->
            pages.forEach { page ->
                if (page.title() == convertedTitle.to()) {
                    page.convertedFrom(convertedTitle.from())
                    page.convertedTo(convertedTitle.to())
                }
            }
        }
    }

    @Suppress("UnusedPrivateProperty") // Fields deserialized by Gson via reflection
    private class Redirect {
        private val index = 0
        private val from: String? = null
        private val to: String? = null

        @SerializedName("tofragment")
        private val toFragment: String? = null

        fun to(): String? = to

        fun from(): String? = from

        fun toFragment(): String? = toFragment
    }

    class ConvertedTitle {
        private val from: String? = null
        private val to: String? = null

        fun to(): String? = to

        fun from(): String? = from
    }

    private class Tokens {
        @SerializedName("csrftoken")
        private val csrf: String? = null

        @SerializedName("createaccounttoken")
        private val createAccount: String? = null

        @SerializedName("logintoken")
        private val login: String? = null

        fun csrf(): String? = csrf

        fun createAccount(): String? = createAccount

        fun login(): String? = login
    }

    private class AuthManagerInfo {
        val requests: List<AuthRequest>? = null
    }

    private class AuthRequest {
        // An object for most requests, but PHP can send an empty one as []
        val metadata: JsonElement? = null
    }

    class NotificationList {
        private val list: List<Notification>? = null

        @SerializedName("rawcount")
        private val rawCount: Int? = null

        fun list(): List<Notification>? = list

        fun rawCount(): Int? = rawCount
    }
}

private fun JsonElement.asStringOrNull(): String? =
    takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
