package fr.free.nrw.commons.nearby.fragments

import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.MarkerPlaceGroup
import fr.free.nrw.commons.nearby.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class NearbyParentFragmentHelpersTest {
    @Test
    fun isZeroLatLngOnlyForOrigin() {
        assertTrue(NearbyParentFragment.isZeroLatLng(LatLng(0.0, 0.0, 0f)))
        assertFalse(NearbyParentFragment.isZeroLatLng(LatLng(0.0, 1.0, 0f)))
        assertFalse(NearbyParentFragment.isZeroLatLng(LatLng(1.0, 0.0, 0f)))
        assertFalse(NearbyParentFragment.isZeroLatLng(null))
    }

    @Test
    fun matchesSelectedLabelsWhenPlaceHasSelectedLabel() {
        val group = markerPlaceGroup(Label.BANK, isBookmarked = false)
        assertTrue(NearbyParentFragment.matchesSelectedLabels(group, listOf(Label.BANK)))
        assertFalse(NearbyParentFragment.matchesSelectedLabels(group, listOf(Label.HOUSE)))
    }

    @Test
    fun matchesSelectedLabelsWhenBookmarksSelectedAndPlaceBookmarked() {
        val bookmarked = markerPlaceGroup(Label.BANK, isBookmarked = true)
        val notBookmarked = markerPlaceGroup(Label.BANK, isBookmarked = false)
        assertTrue(NearbyParentFragment.matchesSelectedLabels(bookmarked, listOf(Label.BOOKMARKS)))
        assertFalse(
            NearbyParentFragment.matchesSelectedLabels(notBookmarked, listOf(Label.BOOKMARKS)),
        )
    }

    @Test
    fun resolveSearchBoundsUsesDeltaWhenViewportIsZero() {
        val center = LatLng(10.0, 20.0, 0f)
        val (topRight, bottomLeft) =
            NearbyMapSetupHelper.resolveSearchBounds(
                currentLatLng = center,
                screenBottomLeft = LatLng(0.0, 0.0, 0f),
                screenTopRight = LatLng(0.0, 0.0, 0f),
                delta = 0.01,
            )
        assertEquals(9.99, topRight.latitude, 0.0001)
        assertEquals(19.99, topRight.longitude, 0.0001)
        assertEquals(10.01, bottomLeft.latitude, 0.0001)
        assertEquals(20.01, bottomLeft.longitude, 0.0001)
    }

    @Test
    fun resolveSearchBoundsKeepsViewportWhenNonZero() {
        val center = LatLng(10.0, 20.0, 0f)
        val bottomLeft = LatLng(9.5, 19.5, 0f)
        val topRight = LatLng(10.5, 20.5, 0f)
        val result =
            NearbyMapSetupHelper.resolveSearchBounds(
                currentLatLng = center,
                screenBottomLeft = bottomLeft,
                screenTopRight = topRight,
            )
        assertEquals(bottomLeft, result.first)
        assertEquals(topRight, result.second)
    }

    @Test
    fun filterPlaceGroupsExcludesMonumentsAndMatchesSelectedLabels() {
        val bank = markerPlaceGroup(Label.BANK, isBookmarked = true)
        val house = markerPlaceGroup(Label.HOUSE, isBookmarked = false)
        val monumentPlace =
            mock<Place>().apply {
                whenever(label).thenReturn(Label.BANK)
                whenever(isMonument).thenReturn(true)
            }
        val monument = MarkerPlaceGroup(false, monumentPlace)

        val filtered =
            NearbyFilterHelper.filterPlaceGroups(
                listOf(bank, house, monument),
                listOf(Label.BANK),
            )
        assertEquals(1, filtered.size)
        assertEquals(bank.place, filtered[0].place)
        assertTrue(filtered[0].isBookmarked)
    }

    @Test
    fun buildBottomSheetItemsIncludesOptionalLinksOnlyWhenPresent() {
        val resources = ApplicationProvider.getApplicationContext<TestCommonsApplication>().resources
        val placeWithoutLinks =
            mock<Place>().apply {
                whenever(hasWikidataLink()).thenReturn(false)
                whenever(hasWikipediaLink()).thenReturn(false)
                whenever(hasCommonsLink()).thenReturn(false)
            }
        val minimalItems = NearbyBottomSheetHelper.buildBottomSheetItems(resources, placeWithoutLinks)
        assertEquals(
            listOf(
                R.drawable.ic_round_star_border_24px,
                R.drawable.ic_directions_black_24dp,
                R.drawable.ic_feedback_black_24dp,
            ),
            minimalItems.map { it.imageResourceId },
        )

        val placeWithAllLinks =
            mock<Place>().apply {
                whenever(hasWikidataLink()).thenReturn(true)
                whenever(hasWikipediaLink()).thenReturn(true)
                whenever(hasCommonsLink()).thenReturn(true)
            }
        val fullItems = NearbyBottomSheetHelper.buildBottomSheetItems(resources, placeWithAllLinks)
        assertEquals(6, fullItems.size)
    }

    @Test
    fun formatPlaceDescriptionStripsDuplicatedNamePrefix() {
        val placeWithPrefix =
            mock<Place>().apply {
                whenever(getName()).thenReturn("Eiffel Tower")
                whenever(longDescription).thenReturn("Eiffel Tower (Iron lattice tower in Paris)")
            }
        assertEquals(
            "Iron lattice tower in Paris",
            NearbyBottomSheetHelper.formatPlaceDescription(placeWithPrefix),
        )

        val plainPlace =
            mock<Place>().apply {
                whenever(getName()).thenReturn("Eiffel Tower")
                whenever(longDescription).thenReturn("Historic landmark.")
            }
        assertEquals(
            "Historic landmark.",
            NearbyBottomSheetHelper.formatPlaceDescription(plainPlace),
        )
    }

    private fun markerPlaceGroup(
        label: Label,
        isBookmarked: Boolean,
    ): MarkerPlaceGroup {
        val place = mock<Place>()
        whenever(place.label).thenReturn(label)
        return MarkerPlaceGroup(isBookmarked, place)
    }
}
