package fr.free.nrw.commons.media

import org.junit.Assert.assertEquals
import org.junit.Test

/** Reads category names out of a file page's wikitext. */
class MediaDetailCategoriesTest {
    @Test
    fun readsPlainCategories() {
        assertEquals(
            listOf("Albi cathedral (rood-screen)", "Featured pictures of Albi"),
            parseCategories("[[Category:Albi cathedral (rood-screen)]]\n[[Category:Featured pictures of Albi]]"),
        )
    }

    @Test
    fun leavesOutTheSortKey() {
        assertEquals(
            listOf("Objets monuments historiques in Tarn (choir stalls)"),
            parseCategories("[[Category:Objets monuments historiques in Tarn (choir stalls)|Albi cathedral]]"),
        )
    }

    @Test
    fun readsLowercaseCategoryLinks() {
        assertEquals(
            listOf("March 2013 in the City of Manchester"),
            parseCategories("[[category:March 2013 in the City of Manchester]]"),
        )
    }

    @Test
    fun ignoresLinksToCategoryPages() {
        assertEquals(
            listOf("Bridges"),
            parseCategories("See [[:Category:Rivers]] too.\n[[Category:Bridges]]"),
        )
    }

    @Test
    fun ignoresAnUnclosedCategoryLink() {
        assertEquals(
            listOf("Bridges"),
            parseCategories("[[Category:Bridges]]\n[[Category:Broken"),
        )
    }

    @Test
    fun returnsNothingWithoutCategories() {
        assertEquals(emptyList<String>(), parseCategories("{{Information|description=No categories}}"))
    }
}
