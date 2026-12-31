package fr.free.nrw.commons.nearby.presenter

import androidx.annotation.VisibleForTesting
import androidx.lifecycle.LifecycleCoroutineScope
import fr.free.nrw.commons.bookmarks.locations.BookmarkLocationsDao
import fr.free.nrw.commons.bookmarks.locations.bookmarkKey
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.location.LocationServiceManager.LocationChangeType
import fr.free.nrw.commons.location.LocationUpdateListener
import fr.free.nrw.commons.nearby.MarkerPlaceGroup
import fr.free.nrw.commons.nearby.NearbyController
import fr.free.nrw.commons.nearby.PlacesRepository
import fr.free.nrw.commons.nearby.contract.NearbyParentFragmentContract
import fr.free.nrw.commons.utils.LocationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

private const val SCROLL_DELAY = 800L // Delay for debounce of onscroll, in milliseconds.
private const val LOCAL_SCROLL_DELAY = 200L // SCROLL_DELAY but for local db place search

/** The location changes that start a new search of places */
private val SEARCH_TYPES =
    setOf(
        LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED,
        LocationChangeType.MAP_UPDATED,
        LocationChangeType.SEARCH_CUSTOM_AREA,
        LocationChangeType.CUSTOM_QUERY,
    )

/** Returns the area visible on the map, or null if the map can't tell yet. */
private fun NearbyParentFragmentContract.View.visibleArea(): SearchArea? =
    screenTopRight?.let { topRight ->
        screenBottomLeft?.let { SearchArea(topRight, it, isOnlyNeedsPhoto) }
    }

/**
 * Presenter for NearbyParentFragment that coordinates map updates, location
 * changes, area searches, and map scrolling.
 * TooManyFunctions is suppressed because every function is one user action or map event.
 */
@Suppress("TooManyFunctions")
class NearbyParentFragmentPresenter(
    val bookmarkLocationDao: BookmarkLocationsDao,
    val placesRepository: PlacesRepository,
    val nearbyController: NearbyController,
    val uiInteractionHandler: NearbyUiInteractionHandler = NearbyUiInteractionHandler(),
    val filterHandler: NearbyFilterHandler = NearbyFilterHandler { uiInteractionHandler.nearbyParentFragmentView },
    val placeOperations: NearbyPlaceOperations =
        NearbyBookmarkCacheHandler(
            bookmarkLocationDao,
            placesRepository,
            NearbyPlaceDetailsLoader(bookmarkLocationDao, placesRepository, nearbyController) {
                uiInteractionHandler.nearbyParentFragmentView
            },
            { uiInteractionHandler.nearbyParentFragmentView },
        ),
) : NearbyParentFragmentContract.UserActions,
    LocationUpdateListener,
    NearbyUiOperations by uiInteractionHandler,
    NearbyFilterOperations by filterHandler,
    NearbyPlaceOperations by placeOperations {

    val nearbyParentFragmentView: NearbyParentFragmentContract.View
        get() = uiInteractionHandler.nearbyParentFragmentView

    val placeDetailsLoader: NearbyPlaceDetailsLoader
        get() = (placeOperations as? NearbyBookmarkCacheHandler)?.placeDetailsLoader
            ?: NearbyPlaceDetailsLoader(
                bookmarkLocationDao,
                placesRepository,
                nearbyController,
            ) { uiInteractionHandler.nearbyParentFragmentView }

    private var isNearbyLocked = false
    private var currentLatLng: LatLng? = null
    private var customQuery: String? = null

    /** True while the map shows the places of an advanced query */
    private var showsCustomQuery = false

    /** True when the toggle changed during a search, so the area is searched again after it */
    private var searchAgainAfterSearch = false

    private var placeSearchJob: Job? = null
    private var isSearchInProgress = false
    private var localPlaceSearchJob: Job? = null

    @VisibleForTesting
    internal var searchAreas = SearchAreaTracker()

    init {
        uiInteractionHandler.currentLatLngProvider = { currentLatLng }
        if (placeOperations is NearbyBookmarkCacheHandler) {
            placeOperations.lockNearby = ::lockUnlockNearby
            placeOperations.updateMapAndList = ::updateMapAndList
            placeOperations.onPlacesShown = { searchAreas.onPlacesShown() }
        }
    }

    fun initializeMapOperations() {
        // Coming back to the screen only needs a new search if the visible area isn't loaded yet
        if (!searchAreas.isLoaded(nearbyParentFragmentView.visibleArea())) {
            lockUnlockNearby(false)
            updateMapAndList(LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED)
        }
        nearbyParentFragmentView.setCheckBoxAction()
    }

    /**
     * Nearby updates takes time, since they are network operations. During update time, we don't
     * want to get any other calls from user. So locking nearby.
     *
     * @param isNearbyLocked true means lock, false means unlock
     */
    override fun lockUnlockNearby(isNearbyLocked: Boolean) {
        this.isNearbyLocked = isNearbyLocked
        if (isNearbyLocked) {
            // Nearby is only locked when a search starts
            searchAreas.onSearchStarted(nearbyParentFragmentView.visibleArea())
            nearbyParentFragmentView.disableFABRecenter()
        } else {
            nearbyParentFragmentView.enableFABRecenter()
            if (searchAgainAfterSearch) {
                searchAgainAfterSearch = false
                onOnlyNeedsPhotoChanged()
            }
        }
    }

    override fun onOnlyNeedsPhotoChanged() {
        when {
            // Keep the places of an advanced query, the map already hides the green pins
            showsCustomQuery -> return
            isNearbyLocked -> searchAgainAfterSearch = true
            else -> searchInTheArea()
        }
    }

    /**
     * This method should be the single point to update Map and List. Triggered by location changes
     *
     * @param locationChangeType defines if location changed significantly or slightly
     */
    override fun updateMapAndList(locationChangeType: LocationChangeType?) {
        Timber.d("Presenter updates map and list")
        if (isNearbyLocked) {
            Timber.d("Nearby is locked, so updateMapAndList returns")
            return
        }

        if (!nearbyParentFragmentView.isNetworkConnectionEstablished()) {
            Timber.d("Network connection is not established")
            return
        }

        val lastLocation = nearbyParentFragmentView.getLastMapFocus()
        currentLatLng =
            if (nearbyParentFragmentView.getMapCenter() != null) {
                nearbyParentFragmentView.getMapCenter()
            } else {
                lastLocation
            }
        if (currentLatLng == null) {
            Timber.d("Skipping update of nearby places as location is unavailable")
            return
        }
        // check if an upload is in progress
        if (nearbyController.isInternalUploadInProgress) {
            Timber.d("Internal upload in progress, skipping map update")
            return
        }

        if (isNearbyLocked) {
            Timber.d("Nearby is locked, so updateMapAndList returns")
            return
        }

        /**
         * Significant changed - Markers and current location will be updated together
         * Slightly changed - Only current position marker will be updated
         */
        if (locationChangeType in SEARCH_TYPES) showsCustomQuery = locationChangeType == LocationChangeType.CUSTOM_QUERY
        if (locationChangeType == LocationChangeType.CUSTOM_QUERY) {
            Timber.d("ADVANCED_QUERY_SEARCH")
            lockUnlockNearby(true)
            searchAreas.onSearchStarted(null)
            nearbyParentFragmentView.setProgressBarVisibility(true)
            var updatedLocationByUser =
                LocationUtils.deriveUpdatedLocationFromSearchQuery(
                    customQuery!!,
                )
            if (updatedLocationByUser == null) {
                updatedLocationByUser = lastLocation
            }
            nearbyParentFragmentView.populatePlaces(updatedLocationByUser, customQuery)
        } else if (locationChangeType == LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED ||
            locationChangeType == LocationChangeType.MAP_UPDATED
        ) {
            lockUnlockNearby(true)
            nearbyParentFragmentView.setProgressBarVisibility(true)
            nearbyParentFragmentView.populatePlaces(nearbyParentFragmentView.getMapCenter())
        } else if (locationChangeType == LocationChangeType.SEARCH_CUSTOM_AREA) {
            Timber.d("SEARCH_CUSTOM_AREA")
            lockUnlockNearby(true)
            nearbyParentFragmentView.setProgressBarVisibility(true)
            nearbyParentFragmentView.populatePlaces(nearbyParentFragmentView.getMapFocus())
        } else { // Means location changed slightly, ie user is walking or driving.
            Timber.d("Means location changed slightly")
        }
    }

    fun onMapReady() {
        initializeMapOperations()
    }

    override fun setAdvancedQuery(query: String) {
        this.customQuery = query
    }

    /**
     * Initiates a search for places within the area. Depending on whether the search
     * is close to the current location, the map and list are updated
     * accordingly.
     */
    fun searchInTheArea() {
        if (searchAreas.isLoaded(nearbyParentFragmentView.visibleArea())) {
            return
        }
        if (searchCloseToCurrentLocation()) {
            updateMapAndList(LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED)
        } else {
            updateMapAndList(LocationChangeType.SEARCH_CUSTOM_AREA)
        }
    }

    /**
     * Handles the map scroll user action for `NearbyParentFragment`
     *
     * @param scope The lifecycle scope of `nearbyParentFragment`'s `viewLifecycleOwner`
     * @param isNetworkAvailable Whether to load pins from the internet or from the cache.
     */
    override fun handleMapScrolled(
        scope: LifecycleCoroutineScope?,
        isNetworkAvailable: Boolean,
    ) {
        scope ?: return

        placeSearchJob?.cancel()
        localPlaceSearchJob?.cancel()
        if (isNetworkAvailable) {
            placeSearchJob =
                scope.launch(Dispatchers.Main) {
                    delay(SCROLL_DELAY)
                    if (!isSearchInProgress) {
                        isSearchInProgress = true; // search executing flag
                        // Start Search
                        try {
                            searchInTheArea()
                        } finally {
                            isSearchInProgress = false
                        }
                    }
                }
        } else {
            placeDetailsLoader.loadPlacesDataAyncJob?.cancel()
            localPlaceSearchJob =
                scope.launch(Dispatchers.IO) {
                    delay(LOCAL_SCROLL_DELAY)

                    // retrieve and check map boundaries for nullability
                    val mapBottomLeft = nearbyParentFragmentView.screenBottomLeft
                    val mapTopRight = nearbyParentFragmentView.screenTopRight

                    if (mapBottomLeft == null || mapTopRight == null) {
                        Timber.d(
                            "Map boundaries (screenBottomLeft or screenTopRight) are null, " +
                                "skipping local place search as map state is not ready.",
                        )
                        return@launch // exits the coroutine gracefully, preventing the crash.
                    }

                    val mapFocus = nearbyParentFragmentView.mapFocus
                    val markerPlaceGroups =
                        placesRepository
                            .fetchPlaces(
                                nearbyParentFragmentView.screenBottomLeft,
                                nearbyParentFragmentView.screenTopRight,
                            ).sortedBy { it.getDistanceInDouble(mapFocus) }
                            .take(NearbyController.MAX_RESULTS)
                            .map {
                                MarkerPlaceGroup(
                                    bookmarkLocationDao.findBookmarkLocation(it.bookmarkKey()),
                                    it,
                                )
                            }
                    ensureActive()
                    NearbyController.currentLocation = mapFocus
                    placeDetailsLoader.schedulePlacesUpdate(markerPlaceGroups, force = true)
                    withContext(Dispatchers.Main) {
                        nearbyParentFragmentView.updateSnackbar(!markerPlaceGroups.isEmpty())
                    }
                }
        }
    }

    override fun onLocationChangedSignificantly(latLng: LatLng) {
        Timber.d("Location significantly changed")
        updateMapAndList(LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED)
    }

    override fun onLocationChangedSlightly(latLng: LatLng) {
        Timber.d("Location significantly changed")
        updateMapAndList(LocationChangeType.LOCATION_SLIGHTLY_CHANGED)
    }

    override fun onLocationChangedMedium(latLng: LatLng) {
        Timber.d("Location changed medium")
    }
}
