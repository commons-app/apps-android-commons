package fr.free.nrw.commons.explore.depictions

import android.content.Context
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.wikidata.WikipediaArticleInterface
import fr.free.nrw.commons.wikidata.model.WikipediaArticleResponse
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import io.reactivex.schedulers.TestScheduler
import org.junit.After
import org.junit.Before
import org.junit.Test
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

    private lateinit var client: WikipediaArticleClient

    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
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
        stubPage("en", "Test Article", wikidataId = null)

        client.findUnlinkedArticle("Test Article").test().assertValue(
            WikipediaArticleClient.Article("en", "Test Article"),
        )
    }

    @Test
    fun `findUnlinkedArticle requires the exact title`() {
        stubPage("en", "test article")

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `findUnlinkedArticle normalizes underscores and surrounding whitespace`() {
        stubPage("en", "Test Article")

        client.findUnlinkedArticle("  Test_Article  ").test().assertValue(
            WikipediaArticleClient.Article("en", "Test Article"),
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
            WikipediaArticleClient.Article("en", "Test Article"),
        )
    }

    @Test
    fun `findUnlinkedArticle searches any language from the site matrix`() {
        stubPage("eo", "Test Article")

        client.findUnlinkedArticle("Test Article").test().assertValue(
            WikipediaArticleClient.Article("eo", "Test Article"),
        )
    }

    @Test
    fun `findUnlinkedArticle bounds edition lookups on the injected scheduler`() {
        val scheduler = TestScheduler()
        val scheduledClient = WikipediaArticleClient(wikipediaArticleInterface, context, scheduler)
        var lookupCount = 0
        whenever(wikipediaArticleInterface.getPageProps(anyString())).thenAnswer {
            lookupCount++
            Single.never<WikipediaArticleResponse>()
        }
        stubSiteMatrix("fr", "de", "es", "it", "nl", "sv", "no", "fi")

        scheduledClient.findUnlinkedArticle("Test Article").test()
        scheduler.triggerActions()
        scheduler.triggerActions()

        assert(lookupCount == 4)
    }

    @Test
    fun `findUnlinkedArticle ignores articles that already have a Wikidata item`() {
        stubPage("en", "Test Article", wikidataId = "Q42")

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `findUnlinkedArticle ignores missing pages and other namespaces`() {
        stubPage("en", "Test Article", missing = "")
        stubPage("ja", "Test Article", ns = 1)

        client
            .findUnlinkedArticle("Test Article")
            .test()
            .assertComplete()
            .assertNoValues()
    }

    @Test
    fun `pending depiction id round trip keeps language and title`() {
        val article = WikipediaArticleClient.Article("ja", "現代革命勞衝者党: party")

        val id = client.pendingDepictionId(article)

        assert(client.isPendingDepictionId(id))
        assert(client.articleFromPendingDepictionId(id) == article)
        assert(client.articleFromPendingDepictionId("Q42") == null)
    }

    @Test
    fun `descriptionFor uses localized language name`() {
        whenever(context.getString(R.string.depicts_unlinked_article_description, "Japanese"))
            .thenReturn("description")

        assert(client.descriptionFor("ja") == "description")
    }

    private fun stubPage(
        languageCode: String,
        title: String,
        ns: Int = 0,
        missing: String? = null,
        wikidataId: String? = null,
    ) {
        val encodedTitle = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        val url =
            "https://$languageCode.wikipedia.org/w/api.php?action=query&format=json&prop=pageprops" +
                "&redirects=1&titles=$encodedTitle"
        val page =
            WikipediaArticleResponse.Page(
                title = title,
                ns = ns,
                missing = missing,
                pageprops = wikidataId?.let { WikipediaArticleResponse.PageProps(it) },
            )
        val response = WikipediaArticleResponse(WikipediaArticleResponse.Query(mapOf("123" to page)))
        whenever(wikipediaArticleInterface.getPageProps(url)).thenReturn(Single.just(response))
    }

    private fun stubSiteMatrix(vararg languageCodes: String) {
        val siteMatrix = JsonObject()
        languageCodes.forEach { code ->
            val site = JsonObject().apply { addProperty("url", "https://$code.wikipedia.org") }
            val language =
                JsonObject().apply {
                    addProperty("code", code)
                    add("site", JsonArray().apply { add(site) })
                }
            siteMatrix.add(code, language)
        }
        val response = JsonObject().apply { add("sitematrix", siteMatrix) }
        whenever(wikipediaArticleInterface.getSiteMatrix(anyString())).thenReturn(Single.just(response))
    }
}
