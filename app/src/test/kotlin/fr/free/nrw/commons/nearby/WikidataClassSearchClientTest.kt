package fr.free.nrw.commons.nearby

import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.upload.depicts.DepictsInterface
import fr.free.nrw.commons.wikidata.model.DepictSearchResponse
import fr.free.nrw.commons.wikidata.model.Entities
import io.reactivex.Single
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests ensuring the wizard's type search only returns Wikidata classes (with P279). */
class WikidataClassSearchClientTest {
    private val gson = Gson()
    private val depictsInterface: DepictsInterface = mock()
    private val client = WikidataClassSearchClient(depictsInterface)

    @Test
    fun `filters out non-class items and preserves search relevance order`() {
        val searchResponse =
            gson.fromJson(
                """
                {
                  "search": [
                    { "id": "Q27686" },
                    { "id": "Q260153" },
                    { "id": "Q16917" }
                  ]
                }
                """.trimIndent(),
                DepictSearchResponse::class.java,
            )
        val entities =
            gson.fromJson(
                """
                {
                  "entities": {
                    "Q16917": {
                      "id": "Q16917",
                      "labels": { "en": { "value": "hospital" } },
                      "descriptions": { "en": { "value": "health care institution" } },
                      "claims": { "P279": [{ "mainsnak": { "snaktype": "value" } }] }
                    },
                    "Q260153": {
                      "id": "Q260153",
                      "labels": { "en": { "value": "Hotel" } },
                      "descriptions": { "en": { "value": "American 1980s drama television series" } },
                      "claims": { "P31": [{ "mainsnak": { "snaktype": "value" } }] }
                    },
                    "Q27686": {
                      "id": "Q27686",
                      "labels": { "en": { "value": "hotel" } },
                      "descriptions": { "en": { "value": "establishment providing paid lodging" } },
                      "claims": { "P279": [{ "mainsnak": { "snaktype": "value" } }] }
                    }
                  }
                }
                """.trimIndent(),
                Entities::class.java,
            )
        whenever(depictsInterface.searchForDepicts(eq("hotel"), eq("30"), any(), any(), eq("0")))
            .thenReturn(Single.just(searchResponse))
        whenever(depictsInterface.getEntities("Q27686|Q260153|Q16917"))
            .thenReturn(Single.just(entities))

        val results = client.searchForClasses("hotel").blockingGet()

        assertEquals(listOf("Q27686", "Q16917"), results.map { it.id })
    }

    @Test
    fun `filters out individual footbridges lacking subclass of claim`() {
        val searchResponse =
            gson.fromJson(
                """{ "search": [ { "id": "Q337478" }, { "id": "Q999999" } ] }""",
                DepictSearchResponse::class.java,
            )
        val entities =
            gson.fromJson(
                """
                {
                  "entities": {
                    "Q337478": {
                      "id": "Q337478",
                      "labels": { "en": { "value": "footbridge" } },
                      "descriptions": { "en": { "value": "bridge designed for pedestrians" } },
                      "claims": { "P279": [{ "mainsnak": { "snaktype": "value" } }] }
                    },
                    "Q999999": {
                      "id": "Q999999",
                      "labels": { "en": { "value": "Some Footbridge" } },
                      "descriptions": { "en": { "value": "footbridge in Germany" } },
                      "claims": { "P31": [{ "mainsnak": { "snaktype": "value" } }] }
                    }
                  }
                }
                """.trimIndent(),
                Entities::class.java,
            )
        whenever(depictsInterface.searchForDepicts(eq("footbridge"), eq("30"), any(), any(), eq("0")))
            .thenReturn(Single.just(searchResponse))
        whenever(depictsInterface.getEntities("Q337478|Q999999"))
            .thenReturn(Single.just(entities))

        val results = client.searchForClasses("footbridge").blockingGet()

        assertEquals(listOf("Q337478"), results.map { it.id })
    }

    @Test
    fun `returns empty list without calling getEntities when search has no matches`() {
        val emptySearch = gson.fromJson("""{ "search": [] }""", DepictSearchResponse::class.java)
        whenever(depictsInterface.searchForDepicts(eq("zzzz"), eq("30"), any(), any(), eq("0")))
            .thenReturn(Single.just(emptySearch))

        val results = client.searchForClasses("zzzz").blockingGet()

        assertEquals(emptyList<String>(), results.map { it.id })
        verify(depictsInterface, never()).getEntities(any())
    }
}
