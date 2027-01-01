package fr.free.nrw.commons.wikidata.mwapi

import fr.free.nrw.commons.wikidata.GsonUtil
import org.junit.Assert.assertEquals
import org.junit.Test

class MwQueryResultTest {
    @Test
    fun appendsRedirectFragmentToTheRedirectTarget() {
        val result =
            parse(
                """
                {
                  "pages": [{"pageid": 1, "title": "Target"}, {"pageid": 2, "title": "Other"}],
                  "redirects": [{"from": "Source", "to": "Target", "tofragment": "Section"}]
                }
                """,
            )

        assertEquals(listOf("Target#Section", "Other"), result.pages()!!.map { it.title() })
    }

    @Test
    fun keepsTitleWhenRedirectHasNoFragment() {
        val result =
            parse(
                """
                {
                  "pages": [{"pageid": 1, "title": "Target"}],
                  "redirects": [{"from": "Source", "to": "Target"}]
                }
                """,
            )

        assertEquals("Target", result.firstPage()!!.title())
    }

    private fun parse(json: String): MwQueryResult = GsonUtil.defaultGson.fromJson(json, MwQueryResult::class.java)
}
