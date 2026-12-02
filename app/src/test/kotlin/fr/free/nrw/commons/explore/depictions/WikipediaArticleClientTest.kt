package fr.free.nrw.commons.explore.depictions

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.atLeastOnce
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.wikidata.WikipediaArticleInterface
import fr.free.nrw.commons.wikidata.model.WikipediaArticleResponse
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import io.reactivex.schedulers.TestScheduler
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import java.net.URLEncoder
import java.util.Locale

class WikipediaArticleClientTest {
    @Mock
    private lateinit var wikipediaArticleInterface: WikipediaArticleInterface

    @Mock
    private lateinit var context: Context

    @Mock
    private lateinit var sharedPreferences: SharedPreferences

    private lateinit var client: WikipediaArticleClient

    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        whenever(context.getSharedPreferences(anyString(), anyInt())).thenReturn(sharedPreferences)
        whenever(sharedPreferences.getString(anyString(), anyString())).thenReturn("")
        client = WikipediaArticleClient(wikipediaArticleInterface, context, Schedulers.trampoline())
        whenever(wikipediaArticleInterface.getPageProps(anyString())).thenReturn(Single.error(Exception("not found")))
        stubSiteMatrix("en", "ja", "eo")
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `findUnlinkedArticle returns exact title without a Wikidata item`() {
        stubPage("en", "Test Article")

        client.findUnlinkedArticle("Test Article").test().assertValue(
            WikipediaArticleClient.Article("en", "Test Article", "enwiki"),
        )
    }

    @Test
    fun `findUnlinkedArticle requires the exact title`() {
        stubPage("en", "Other Article")

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `findUnlinkedArticle accepts lowercase input and keeps MediaWiki capitalization`() {
        stubPageResponse(pagePropsUrl("en", "test article"), pageFor("Test Article"))

        client.findUnlinkedArticle("test article").test().assertValue(
            WikipediaArticleClient.Article("en", "Test Article", "enwiki"),
        )
    }

    @Test
    fun `findUnlinkedArticle normalizes underscores and surrounding whitespace`() {
        stubPage("en", "Test Article")

        client.findUnlinkedArticle("  Test_Article  ").test().assertValue(
            WikipediaArticleClient.Article("en", "Test Article", "enwiki"),
        )
    }

    @Test
    fun `findUnlinkedArticle ignores redirect targets with a different title`() {
        stubPage("en", "Target Article")

        client
            .findUnlinkedArticle("Source Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `findUnlinkedArticle prefers the device language`() {
        stubPage("en", "Test Article")
        stubPage("ja", "Test Article")

        client.findUnlinkedArticle("Test Article").test().assertValue(
            WikipediaArticleClient.Article("en", "Test Article", "enwiki"),
        )
    }

    @Test
    fun `findUnlinkedArticle searches the user's saved language`() {
        whenever(sharedPreferences.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("eo")
        stubPage("eo", "Test Article")

        client.findUnlinkedArticle("Test Article").test().assertValue(
            WikipediaArticleClient.Article("eo", "Test Article", "eowiki"),
        )
    }

    @Test
    fun `findUnlinkedArticle only checks likely editions for a Japanese title`() {
        Locale.setDefault(Locale.ENGLISH)
        stubSiteMatrix("en", "ja", "zh", "ko", "eo")
        stubPage("ja", "現代革命")

        client.findUnlinkedArticle("現代革命").test().assertValue(
            WikipediaArticleClient.Article("ja", "現代革命", "jawiki"),
        )

        val urls = argumentCaptor<String>()
        verify(wikipediaArticleInterface, atLeastOnce()).getPageProps(urls.capture())
        assert(urls.allValues.any { "ja.wikipedia.org" in it })
        assert(urls.allValues.none { "eo.wikipedia.org" in it })
    }

    @Test
    fun `findUnlinkedArticle uses the site matrix dbname for hyphenated editions`() {
        whenever(sharedPreferences.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("zh-min-nan")
        stubSiteMatrix(
            "en",
            "zh-min-nan",
            siteDbNames = mapOf("zh-min-nan" to "zh_min_nanwiki"),
        )
        stubPage("zh-min-nan", "Test Article")

        client.findUnlinkedArticle("Test Article").test().assertValue(
            WikipediaArticleClient.Article("zh-min-nan", "Test Article", "zh_min_nanwiki"),
        )
    }

    @Test
    fun `findUnlinkedArticle bounds edition lookups on the injected scheduler`() {
        val scheduler = TestScheduler()
        val scheduledClient = WikipediaArticleClient(wikipediaArticleInterface, context, scheduler)
        whenever(sharedPreferences.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("fr")
        whenever(sharedPreferences.getString(Prefs.APP_UI_LANGUAGE, "")).thenReturn("de")
        stubSiteMatrix("en", "fr", "de", "es", "it", "nl", "ru", "uk", "ja")
        var lookupCount = 0
        whenever(wikipediaArticleInterface.getPageProps(anyString())).thenAnswer {
            lookupCount++
            Single.never<WikipediaArticleResponse>()
        }

        scheduledClient.findUnlinkedArticle("Тест").test()
        scheduler.triggerActions()
        scheduler.triggerActions()

        assert(lookupCount == 4)
    }

    @Test
    fun `findUnlinkedArticle ignores closed wikis`() {
        whenever(sharedPreferences.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("xyz")
        stubSiteMatrix("en", "xyz", closedLanguage = "xyz")
        stubPage("xyz", "Test Article")

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `findUnlinkedArticle ignores articles that already have a Wikidata item`() {
        stubPage("en", "Test Article", PageFlags(wikidataId = "Q42"))

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `findUnlinkedArticle ignores disambiguation pages`() {
        stubPage("en", "Test Article", PageFlags(disambiguation = true))

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `findUnlinkedArticle ignores missing pages and other namespaces`() {
        stubPage("en", "Test Article", PageFlags(missing = ""))
        stubPage("ja", "Test Article", PageFlags(ns = 1))

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `pending depiction id round trip keeps language, site DB name and title`() {
        val article = WikipediaArticleClient.Article("ja", "現代革命勞衝者党: party", "jawiki")

        val id = client.pendingDepictionId(article)

        assert(client.isPendingDepictionId(id))
        assert(client.articleFromPendingDepictionId(id) == article)
        assert(client.articleFromPendingDepictionId("Q42") == null)
    }

    @Test
    fun `pending depiction id without a site DB name keeps the legacy format`() {
        val article = WikipediaArticleClient.Article("ja", "現代革命勞衝者党: party")

        assert(client.pendingDepictionId(article) == "pending-wikipedia:ja:現代革命勞衝者党: party")
        assert(client.articleFromPendingDepictionId(client.pendingDepictionId(article)) == article)
    }

    @Test
    fun `descriptionFor uses localized language name`() {
        whenever(context.getString(R.string.depicts_unlinked_article_description, "Japanese"))
            .thenReturn("description")

        assert(client.descriptionFor("ja") == "description")
    }

    private data class PageFlags(
        val ns: Int = 0,
        val missing: String? = null,
        val wikidataId: String? = null,
        val disambiguation: Boolean = false,
    )

    private fun stubPage(
        host: String,
        title: String,
        flags: PageFlags = PageFlags(),
    ) = stubPageResponse(
        pagePropsUrl(host, title),
        pageFor(title, flags.ns, flags.missing, flags.wikidataId, flags.disambiguation),
    )

    private fun pagePropsUrl(
        host: String,
        title: String,
    ): String {
        val encodedTitle = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        return "https://$host.wikipedia.org/w/api.php?action=query&format=json&prop=pageprops" +
            "&redirects=1&titles=$encodedTitle"
    }

    private fun pageFor(
        title: String,
        ns: Int = 0,
        missing: String? = null,
        wikidataId: String? = null,
        disambiguation: Boolean = false,
    ) = WikipediaArticleResponse.Page(
        title = title,
        ns = ns,
        missing = missing,
        pageprops =
            if (wikidataId != null || disambiguation) {
                WikipediaArticleResponse.PageProps(
                    wikidataId = wikidataId,
                    disambiguation = if (disambiguation) "" else null,
                )
            } else {
                null
            },
    )

    private fun stubPageResponse(
        url: String,
        page: WikipediaArticleResponse.Page,
    ) {
        val response = WikipediaArticleResponse(WikipediaArticleResponse.Query(mapOf("123" to page)))
        whenever(wikipediaArticleInterface.getPageProps(url)).thenReturn(Single.just(response))
    }

    private fun stubSiteMatrix(
        vararg languageCodes: String,
        closedLanguage: String? = null,
        siteDbNames: Map<String, String> = emptyMap(),
    ) {
        val siteMatrix = JsonObject()
        languageCodes.forEach { code ->
            addLanguage(
                siteMatrix,
                code,
                siteDbNames[code] ?: "${code}wiki",
                code,
                closed = code == closedLanguage,
            )
        }
        val response = JsonObject().apply { add("sitematrix", siteMatrix) }
        whenever(wikipediaArticleInterface.getSiteMatrix(anyString())).thenReturn(Single.just(response))
    }

    private fun addLanguage(
        siteMatrix: JsonObject,
        code: String,
        dbName: String,
        host: String,
        closed: Boolean = false,
    ) {
        val site =
            JsonObject().apply {
                addProperty("dbname", dbName)
                addProperty("url", "https://$host.wikipedia.org")
            }
        val language =
            JsonObject().apply {
                addProperty("code", code)
                add("site", JsonArray().apply { add(site) })
                if (closed) {
                    addProperty("closed", "no longer active")
                }
            }
        siteMatrix.add(code, language)
    }
}
