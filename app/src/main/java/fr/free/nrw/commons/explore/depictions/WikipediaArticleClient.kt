package fr.free.nrw.commons.explore.depictions

import android.content.Context
import com.google.gson.JsonObject
import fr.free.nrw.commons.R
import fr.free.nrw.commons.di.CommonsApplicationModule.Companion.IO_THREAD
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.wikidata.WikipediaArticleInterface
import io.reactivex.Flowable
import io.reactivex.Maybe
import io.reactivex.Scheduler
import io.reactivex.Single
import timber.log.Timber
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

private const val PENDING_PREFIX = "pending-wikipedia:"
private const val PENDING_ID_PARTS = 3
private const val MAX_CONCURRENT_LOOKUPS = 4
private const val MAX_LOOKUP_LANGUAGES = 8
private const val LOOKUP_TIMEOUT_SECONDS = 5L
private const val SITE_MATRIX_URL =
    "https://www.wikidata.org/w/api.php?action=sitematrix&smtype=language&format=json"
private val NON_LANGUAGE_KEYS = setOf("count", "total", "closed", "private", "special")

/** MediaWiki replaces underscores with spaces and ignores surrounding whitespace in titles. */
fun normalizeWikipediaTitle(title: String): String = title.trim().replace('_', ' ')

/**
 * Looks up Wikipedia articles that do not have a Wikidata item yet.
 */
@Singleton
class WikipediaArticleClient
    @Inject
    constructor(
        private val wikipediaArticleInterface: WikipediaArticleInterface,
        private val context: Context,
        @param:Named(IO_THREAD) private val ioScheduler: Scheduler,
    ) {
        @Volatile
        private var cachedSites: List<WikipediaSite>? = null

        /** A Wikipedia edition with the identifiers required for a Wikidata sitelink. */
        data class WikipediaSite(
            val languageCode: String,
            val dbName: String,
            val host: String,
        )

        /** A Wikipedia article identified by its language, sitelink database name and exact title. */
        data class Article(
            val languageCode: String,
            val title: String,
            val siteDbName: String = "",
        )

        /**
         * Finds an article with exactly this title that has no Wikidata item. Only a small set of
         * likely editions is checked: the device and user languages, languages suggested by the
         * title's script, and English.
         */
        fun findUnlinkedArticle(title: String): Maybe<Article> {
            val normalizedTitle = normalizeWikipediaTitle(title)
            if (normalizedTitle.isBlank()) {
                return Maybe.empty()
            }
            return wikipediaSites()
                .flatMapMaybe { sites ->
                    lookupArticle(normalizedTitle, sites, preferredLanguageCodes(context, normalizedTitle))
                        .firstElement()
                }.onErrorResumeNext { _: Throwable -> Maybe.empty() }
        }

        /** Builds the temporary depiction ID used before the Wikidata item is created. */
        fun pendingDepictionId(article: Article): String =
            if (article.siteDbName.isBlank()) {
                "$PENDING_PREFIX${article.languageCode}:${article.title}"
            } else {
                "$PENDING_PREFIX${article.languageCode}|${article.siteDbName}|${article.title}"
            }

        /** Returns true if this ID belongs to a Wikipedia article whose item is not created yet. */
        fun isPendingDepictionId(id: String): Boolean = id.startsWith(PENDING_PREFIX)

        /** Reads the language, sitelink database name and title back from a temporary depiction ID. */
        fun articleFromPendingDepictionId(id: String): Article? =
            if (!isPendingDepictionId(id)) {
                null
            } else {
                val value = id.removePrefix(PENDING_PREFIX)
                val parts = value.split('|', limit = PENDING_ID_PARTS)
                if (parts.size == PENDING_ID_PARTS) {
                    Article(parts[0], parts[2], parts[1])
                } else {
                    val separator = value.indexOf(':')
                    if (separator <= 0 || separator == value.lastIndex) {
                        null
                    } else {
                        Article(value.substring(0, separator), value.substring(separator + 1))
                    }
                }
            }

        /** Describes an unlinked article in the user's language. */
        fun descriptionFor(languageCode: String): String =
            context.getString(
                R.string.depicts_unlinked_article_description,
                Locale.forLanguageTag(languageCode).displayLanguage,
            )

        private fun wikipediaSites(): Single<List<WikipediaSite>> =
            cachedSites
                ?.let { Single.just(it) }
                ?: wikipediaArticleInterface
                    .getSiteMatrix(SITE_MATRIX_URL)
                    .subscribeOn(ioScheduler)
                    .map(::wikipediaSitesFromMatrix)
                    .doOnSuccess { cachedSites = it }
                    .onErrorReturnItem(emptyList())

        private fun lookupArticle(
            title: String,
            sites: List<WikipediaSite>,
            languages: List<String>,
        ): Flowable<Article> {
            val candidates =
                languages
                    .mapNotNull { language ->
                        sites
                            .firstOrNull {
                                it.languageCode.equals(language, ignoreCase = true) ||
                                    it.host.equals(language, ignoreCase = true)
                            }
                            ?: sites.firstOrNull {
                                it.languageCode.substringBefore('-').equals(language, ignoreCase = true)
                            }
                    }.distinctBy(WikipediaSite::dbName)
            return Flowable
                .fromIterable(candidates)
                .flatMap({ site -> findOnWikipedia(site, title).toFlowable() }, false, MAX_CONCURRENT_LOOKUPS)
        }

        private fun findOnWikipedia(
            site: WikipediaSite,
            title: String,
        ): Maybe<Article> =
            wikipediaArticleInterface
                .getPageProps(pagePropsUrl(site.host, title))
                .subscribeOn(ioScheduler)
                .flatMapMaybe { response ->
                    val page =
                        response.query
                            ?.pages
                            ?.values
                            ?.firstOrNull {
                                it.isExistingArticle() &&
                                    !it.isDisambiguation() &&
                                    it.wikidataId() == null &&
                                    it.title.equals(title, ignoreCase = true)
                            }
                    if (page == null) {
                        Maybe.empty()
                    } else {
                        Maybe.just(Article(site.languageCode, page.title!!, site.dbName))
                    }
                }.timeout(LOOKUP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .doOnError { error ->
                    Timber.v(error, "No Wikipedia page props for %s in %s", title, site.languageCode)
                }.onErrorResumeNext { _: Throwable -> Maybe.empty<Article>() }

        private fun pagePropsUrl(
            host: String,
            title: String,
        ): String {
            val encodedTitle = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
            return "https://$host.wikipedia.org/w/api.php?action=query&format=json" +
                "&prop=pageprops&redirects=1&titles=$encodedTitle"
        }
    }

private fun wikipediaSitesFromMatrix(matrix: JsonObject): List<WikipediaArticleClient.WikipediaSite> {
    val siteMatrix = matrix.getAsJsonObject("sitematrix") ?: return emptyList()
    val sites = mutableListOf<WikipediaArticleClient.WikipediaSite>()
    siteMatrix.entrySet().forEach { (key, value) ->
        if (key in NON_LANGUAGE_KEYS || !value.isJsonObject) {
            return@forEach
        }
        val language = value.asJsonObject
        if (language.has("closed")) {
            return@forEach
        }
        val languageCode =
            language
                .get("code")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?: return@forEach
        language.getAsJsonArray("site")?.forEach { element ->
            if (!element.isJsonObject) {
                return@forEach
            }
            val site = element.asJsonObject
            if (site.has("closed")) {
                return@forEach
            }
            val url =
                site
                    .get("url")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    .orEmpty()
            val dbName =
                site
                    .get("dbname")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    .orEmpty()
            val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
            val editionHost = host.removeSuffix(".wikipedia.org")
            if (editionHost.isBlank() || editionHost == host || dbName.isBlank()) {
                return@forEach
            }
            sites += WikipediaArticleClient.WikipediaSite(languageCode, dbName, editionHost)
        }
    }
    return sites
}

private fun preferredLanguageCodes(
    context: Context,
    title: String,
): List<String> {
    val preferences =
        runCatching {
            context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
        }.getOrNull()

    fun savedLanguage(key: String): String? =
        preferences
            ?.getString(key, "")
            ?.takeIf(String::isNotBlank)
            ?.lowercase(Locale.ROOT)

    val descriptionLanguage = savedLanguage(Prefs.DESCRIPTION_LANGUAGE)
    val interfaceLanguage = savedLanguage(Prefs.APP_UI_LANGUAGE)
    val codes =
        linkedSetOf(
            Locale.getDefault().language.lowercase(Locale.ROOT),
            descriptionLanguage,
            descriptionLanguage?.substringBefore('-'),
            interfaceLanguage,
            interfaceLanguage?.substringBefore('-'),
        )
    codes.addAll(scriptLanguageCodes(title))
    codes.add("en")
    return codes
        .filterNotNull()
        .filter(String::isNotBlank)
        .take(MAX_LOOKUP_LANGUAGES)
        .toList()
}

private fun scriptLanguageCodes(title: String): List<String> {
    val firstLetter = title.firstOrNull { !it.isWhitespace() } ?: return emptyList()
    return when (Character.UnicodeScript.of(firstLetter.code)) {
        Character.UnicodeScript.HAN -> listOf("ja", "zh", "ko")
        Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> listOf("ja")
        Character.UnicodeScript.HANGUL -> listOf("ko")
        Character.UnicodeScript.CYRILLIC -> listOf("ru", "uk")
        Character.UnicodeScript.ARABIC -> listOf("ar", "fa", "ur")
        Character.UnicodeScript.HEBREW -> listOf("he")
        Character.UnicodeScript.GREEK -> listOf("el")
        else -> emptyList()
    }
}
