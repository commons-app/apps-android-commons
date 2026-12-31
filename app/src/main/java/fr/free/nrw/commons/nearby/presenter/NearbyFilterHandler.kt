package fr.free.nrw.commons.nearby.presenter

import fr.free.nrw.commons.nearby.CheckBoxTriStates
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.MarkerPlaceGroup
import fr.free.nrw.commons.nearby.contract.NearbyParentFragmentContract

/**
 * Handles marker and label filtering logic for NearbyParentFragment.
 */
class NearbyFilterHandler(
    private val viewProvider: () -> NearbyParentFragmentContract.View,
) : NearbyFilterOperations {
    override fun filterByMarkerType(
        selectedLabels: List<Label?>?,
        state: Int,
        filterForPlaceState: Boolean,
        filterForAllNoneType: Boolean,
    ) {
        val view = viewProvider()
        if (filterForAllNoneType) { // Means we will set labels based on states
            when (state) {
                CheckBoxTriStates.UNKNOWN -> {}
                CheckBoxTriStates.UNCHECKED -> {
                    view.filterOutAllMarkers()
                    view.setRecyclerViewAdapterItemsGreyedOut()
                }

                CheckBoxTriStates.CHECKED -> {
                    // Despite showing all labels NearbyFilterState still should be applied
                    view.filterMarkersByLabels(
                        selectedLabels,
                        filterForPlaceState,
                        false,
                    )
                    view.setRecyclerViewAdapterAllSelected()
                }
            }
        } else {
            view.filterMarkersByLabels(
                selectedLabels,
                filterForPlaceState,
                false,
            )
        }
    }

    override fun setCheckboxUnknown() {
        viewProvider().setCheckBoxState(CheckBoxTriStates.UNKNOWN)
    }

    companion object {
        /**
         * Filters [markerLabelList] to non-monument places whose labels match [selectedLabels].
         *
         * @param markerLabelList All marker-place pairs currently loaded.
         * @param selectedLabels Active filter labels selected by the user.
         * @return Filtered list of [MarkerPlaceGroup] items.
         */
        fun filterPlaceGroups(
            markerLabelList: List<MarkerPlaceGroup>,
            selectedLabels: List<Label>,
        ): ArrayList<MarkerPlaceGroup> {
            val placeGroupsToShow = ArrayList<MarkerPlaceGroup>()
            for (markerPlaceGroup in markerLabelList) {
                val place = markerPlaceGroup.place
                if (!place.isMonument &&
                    matchesSelectedLabels(markerPlaceGroup, selectedLabels)
                ) {
                    placeGroupsToShow.add(MarkerPlaceGroup(markerPlaceGroup.isBookmarked, place))
                }
            }
            return placeGroupsToShow
        }

        private fun matchesSelectedLabels(
            markerPlaceGroup: MarkerPlaceGroup,
            selectedLabels: List<Label>,
        ): Boolean {
            val place = markerPlaceGroup.place
            return selectedLabels.contains(place.label) ||
                (selectedLabels.contains(Label.BOOKMARKS) && markerPlaceGroup.isBookmarked)
        }
    }
}
