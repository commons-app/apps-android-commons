package fr.free.nrw.commons.nearby.fragments

import android.content.res.Resources
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.nearby.Place
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [NearbyPlaceSheet.buildBottomSheetItems] and
 * [NearbyPlaceSheet.formatPlaceDescription].
 */
class NearbyPlaceSheetTest {
    @Test
    fun `buildBottomSheetItems includes optional links only when present`() {
        val resources: Resources = mock()
        whenever(resources.getString(R.string.nearby_bookmark)).thenReturn("Bookmark")
        whenever(resources.getString(R.string.nearby_directions)).thenReturn("Directions")
        whenever(resources.getString(R.string.nearby_wikidata)).thenReturn("Wikidata")
        whenever(resources.getString(R.string.nearby_report_problem_short)).thenReturn("Report")
        whenever(resources.getString(R.string.nearby_wikipedia)).thenReturn("Wikipedia")
        whenever(resources.getString(R.string.nearby_commons)).thenReturn("Commons")

        val placeWithAllLinks: Place = mock()
        whenever(placeWithAllLinks.hasWikidataLink()).thenReturn(true)
        whenever(placeWithAllLinks.hasWikipediaLink()).thenReturn(true)
        whenever(placeWithAllLinks.hasCommonsLink()).thenReturn(true)

        val allItems = NearbyPlaceSheet.buildBottomSheetItems(placeWithAllLinks, resources)
        assertEquals(
            listOf("Bookmark", "Directions", "Wikidata", "Report", "Wikipedia", "Commons"),
            allItems.map { it.title },
        )

        val placeWithoutOptionalLinks: Place = mock()
        whenever(placeWithoutOptionalLinks.hasWikidataLink()).thenReturn(false)
        whenever(placeWithoutOptionalLinks.hasWikipediaLink()).thenReturn(false)
        whenever(placeWithoutOptionalLinks.hasCommonsLink()).thenReturn(false)
        val minimalItems =
            NearbyPlaceSheet.buildBottomSheetItems(placeWithoutOptionalLinks, resources)
        assertEquals(
            listOf("Bookmark", "Directions", "Report"),
            minimalItems.map { it.title },
        )
    }

    @Test
    fun `formatPlaceDescription strips place name prefix and trailing parenthesis`() {
        val placeWithPrefix =
            Place().apply {
                name = "Eiffel Tower"
                longDescription = "Eiffel Tower (Iron lattice tower in Paris)"
            }
        assertEquals(
            "Iron lattice tower in Paris",
            NearbyPlaceSheet.formatPlaceDescription(placeWithPrefix),
        )

        val placeWithoutPrefix =
            Place().apply {
                name = "Louvre"
                longDescription = "Historic monument in Paris."
            }
        assertEquals(
            "Historic monument in Paris.",
            NearbyPlaceSheet.formatPlaceDescription(placeWithoutPrefix),
        )
    }
}
