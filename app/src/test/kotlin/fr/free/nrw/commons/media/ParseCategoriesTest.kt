package fr.free.nrw.commons.media

import org.junit.Assert.assertEquals
import org.junit.Test

/** Reads the category links out of a file page's wikitext. */
class ParseCategoriesTest {
    @Test
    fun readsPlainCategories() {
        assertEquals(
            listOf("Albi cathedral (rood-screen)", "Featured pictures of Albi"),
            parseCategories("[[Category:Albi cathedral (rood-screen)]]\n[[Category:Featured pictures of Albi]]"),
        )
    }

    @Test
    fun keepsTheSortKey() {
        assertEquals(
            listOf("Objets monuments historiques in Tarn (rood screens)|Albi", "Bridges| "),
            parseCategories(
                "[[Category:Objets monuments historiques in Tarn (rood screens)|Albi]]\n[[Category:Bridges| ]]",
            ),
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

    @Test
    fun ignoresUnclosedCategoryWithoutValidCategories() {
        assertEquals(emptyList<String>(), parseCategories("[[Category:Unclosed"))
    }

    @Test
    fun ignoresUnclosedCategoryInsideNowiki() {
        assertEquals(
            emptyList<String>(),
            parseCategories("add <nowiki>[[Category:</nowiki> to categorize"),
        )
    }
}
