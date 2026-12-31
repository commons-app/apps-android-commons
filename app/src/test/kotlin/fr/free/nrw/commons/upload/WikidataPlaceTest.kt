package fr.free.nrw.commons.upload

import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestCommonsApplication::class)
class WikidataPlaceTest {
    private fun placeWithArticle(article: String?) = WikidataPlace("Q1", "Place", null, article)

    @Test
    fun `title is everything after wiki`() {
        val place = placeWithArticle("https://en.wikipedia.org/wiki/Eiffel_Tower")

        assertEquals("Eiffel_Tower", place.getWikipediaPageTitle())
    }

    @Test
    fun `title keeps a slash`() {
        val place = placeWithArticle("https://en.wikipedia.org/wiki/Gary/Chicago_International_Airport")

        assertEquals("Gary/Chicago_International_Airport", place.getWikipediaPageTitle())
    }

    @Test
    fun `title is decoded`() {
        val accented = placeWithArticle("https://en.wikipedia.org/wiki/S%C3%A3o_Paulo")
        val plus = placeWithArticle("https://en.wikipedia.org/wiki/C%2B%2B")

        assertEquals("São_Paulo", accented.getWikipediaPageTitle())
        assertEquals("C++", plus.getWikipediaPageTitle())
    }

    @Test
    fun `no article gives no title`() {
        assertNull(placeWithArticle(null).getWikipediaPageTitle())
        assertEquals("", placeWithArticle("").getWikipediaPageTitle())
    }
}
