package fr.free.nrw.commons.nearby.fragments

import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.jakewharton.rxbinding3.appcompat.queryTextChanges
import fr.free.nrw.commons.R
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.MarkerPlaceGroup
import fr.free.nrw.commons.nearby.NearbyFilterSearchRecyclerViewAdapter
import fr.free.nrw.commons.nearby.enableSearchIconFocus
import fr.free.nrw.commons.utils.LayoutUtils.getScreenWidth
import fr.free.nrw.commons.utils.LayoutUtils.setLayoutHeightAlignedToWidth
import io.reactivex.android.schedulers.AndroidSchedulers
import java.util.concurrent.TimeUnit

/**
 * Sets up the Nearby label-filter search bar, list adapter, and marker filtering logic
 * for [NearbyParentFragment].
 */
internal object NearbyFilterHelper {
    /**
     * Initializes the nearby filter search bar, dropdown list, and debounced query subscription.
     *
     * @param fragment Hosting [NearbyParentFragment].
     */
    fun initNearbyFilter(
        fragment: NearbyParentFragment,
        isDarkTheme: () -> Boolean,
    ) {
        val binding = fragment.binding!!
        binding.nearbyFilterList.root.visibility = View.GONE
        fragment.hideBottomSheet()
        binding.nearbyFilter.searchViewLayout.searchView.apply {
            setIconifiedByDefault(false)
            isIconified = false
            setQuery("", false)
            clearFocus()

            imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            enableSearchIconFocus(R.string.nearby_filter_search)
        }
        binding.nearbyFilter.searchViewLayout.searchView.setOnQueryTextFocusChangeListener { _, hasFocus ->
            setLayoutHeightAlignedToWidth(
                NearbyParentFragment.FILTER_LIST_HEIGHT_TO_WIDTH_RATIO,
                binding.nearbyFilterList.root,
            )
            if (hasFocus) {
                binding.nearbyFilterList.root.visibility = View.VISIBLE
                fragment.presenter!!.searchViewGainedFocus()
            } else {
                binding.nearbyFilterList.root.visibility = View.GONE
            }
        }
        setupFilterRecyclerView(fragment, isDarkTheme)
        fragment.searchQueryDisposable?.dispose()
        fragment.searchQueryDisposable =
            binding.nearbyFilter.searchViewLayout.searchView
                .queryTextChanges()
                .debounce(NearbyParentFragment.FILTER_SEARCH_DEBOUNCE_MS, TimeUnit.MILLISECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { query: CharSequence ->
                    fragment.nearbyFilterSearchRecyclerViewAdapter?.filter?.filter(query.toString())
                }
    }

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
                NearbyParentFragment.matchesSelectedLabels(markerPlaceGroup, selectedLabels)
            ) {
                placeGroupsToShow.add(MarkerPlaceGroup(markerPlaceGroup.isBookmarked, place))
            }
        }
        return placeGroupsToShow
    }

    /**
     * Configures the filter dropdown RecyclerView, adapter callbacks, stored selections, and width.
     */
    private fun setupFilterRecyclerView(
        fragment: NearbyParentFragment,
        isDarkTheme: () -> Boolean,
    ) {
        val binding = fragment.binding!!
        binding.nearbyFilterList.searchListView.setHasFixedSize(true)
        binding.nearbyFilterList.searchListView.addItemDecoration(
            DividerItemDecoration(fragment.context, DividerItemDecoration.VERTICAL),
        )
        val linearLayoutManager = LinearLayoutManager(fragment.activity)
        linearLayoutManager.orientation = LinearLayoutManager.VERTICAL
        binding.nearbyFilterList.searchListView.layoutManager = linearLayoutManager

        val adapter =
            NearbyFilterSearchRecyclerViewAdapter(
                fragment.context,
                ArrayList(Label.valuesAsList()),
                binding.nearbyFilterList.searchListView,
            )
        adapter.setCallback(
            object : NearbyFilterSearchRecyclerViewAdapter.Callback {
                override fun setCheckboxUnknown() {
                    fragment.presenter!!.setCheckboxUnknown()
                }

                override fun filterByMarkerType(
                    selectedLabels: ArrayList<Label>,
                    i: Int,
                    b: Boolean,
                    b1: Boolean,
                ) {
                    fragment.presenter!!.filterByMarkerType(selectedLabels, i, b, b1)
                    fragment.updateFilterBadge()
                }

                override fun isDarkTheme(): Boolean = isDarkTheme()
            },
        )
        fragment.nearbyFilterSearchRecyclerViewAdapter = adapter
        fragment.restoreStoredFilterSelection()
        fragment.loadLocalizedPlaceTypeNames()
        binding.nearbyFilterList.root.layoutParams.width =
            getScreenWidth(
                fragment.requireActivity(),
                NearbyParentFragment.FILTER_LIST_WIDTH_FRACTION,
            ).toInt()
        binding.nearbyFilterList.searchListView.adapter = adapter
        setLayoutHeightAlignedToWidth(
            NearbyParentFragment.FILTER_LIST_HEIGHT_TO_WIDTH_RATIO,
            binding.nearbyFilterList.root,
        )
    }
}
