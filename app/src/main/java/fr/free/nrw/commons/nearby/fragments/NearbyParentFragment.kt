package fr.free.nrw.commons.nearby.fragments

import android.Manifest.permission
import android.annotation.SuppressLint
import android.app.ProgressDialog
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.preference.PreferenceManager
import android.provider.Settings
import android.text.Html
import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.view.inputmethod.EditorInfo
import android.view.animation.AnimationUtils
import android.widget.RelativeLayout
import android.widget.Toast
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetBehavior.BottomSheetCallback
import com.google.android.material.snackbar.Snackbar
import com.jakewharton.rxbinding3.appcompat.queryTextChanges
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.MapController.NearbyPlacesInfo
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.bookmarks.locations.BookmarkLocationsDao
import fr.free.nrw.commons.contributions.ContributionCameraCoordinator
import fr.free.nrw.commons.contributions.ContributionImagePicker
import fr.free.nrw.commons.contributions.ContributionUploadCoordinator
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.contributions.MainActivity.ActiveFragment
import fr.free.nrw.commons.contributions.loadExploreMapFromNearby
import fr.free.nrw.commons.databinding.FragmentNearbyParentBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import fr.free.nrw.commons.filepicker.FilePicker
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.kvstore.doNotAskForLocationPermission
import fr.free.nrw.commons.kvstore.lastLocation
import fr.free.nrw.commons.kvstore.loginSkipped
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.location.LocationPermissionsHelper
import fr.free.nrw.commons.location.LocationPermissionsHelper.LocationPermissionCallback
import fr.free.nrw.commons.location.LocationServiceManager
import fr.free.nrw.commons.location.LocationServiceManager.LocationChangeType
import fr.free.nrw.commons.location.LocationUpdateListener
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.media.MediaDetailPagerFragment
import fr.free.nrw.commons.media.MediaDetailProvider
import fr.free.nrw.commons.navtab.NavTab
import fr.free.nrw.commons.nearby.BottomSheetAdapter
import fr.free.nrw.commons.nearby.BottomSheetAdapter.ItemClickListener
import fr.free.nrw.commons.nearby.CheckBoxTriStates
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.PlaceTypeLabelsClient
import fr.free.nrw.commons.nearby.MarkerPlaceGroup
import fr.free.nrw.commons.nearby.NearbyController
import fr.free.nrw.commons.nearby.NearbyFilterSearchRecyclerViewAdapter
import fr.free.nrw.commons.nearby.enableSearchIconFocus
import fr.free.nrw.commons.nearby.NearbyFilterState
import fr.free.nrw.commons.nearby.NearbyUtil
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.PlacesRepository
import fr.free.nrw.commons.nearby.WikidataFeedback
import fr.free.nrw.commons.nearby.contract.NearbyParentFragmentContract
import fr.free.nrw.commons.nearby.model.BottomSheetItem
import fr.free.nrw.commons.nearby.presenter.NearbyParentFragmentPresenter
import fr.free.nrw.commons.upload.FileUtils
import fr.free.nrw.commons.utils.DialogUtil.showAlertDialog
import fr.free.nrw.commons.utils.ExecutorUtils.get
import fr.free.nrw.commons.utils.LayoutUtils.getScreenWidth
import fr.free.nrw.commons.utils.LayoutUtils.setLayoutHeightAlignedToWidth
import fr.free.nrw.commons.utils.MapUtils.CAMERA_TARGET_SHIFT_FACTOR_LANDSCAPE
import fr.free.nrw.commons.utils.MapUtils.CAMERA_TARGET_SHIFT_FACTOR_PORTRAIT
import fr.free.nrw.commons.utils.MapUtils.NETWORK_INTENT_ACTION
import fr.free.nrw.commons.utils.MapUtils.defaultLatLng
import fr.free.nrw.commons.utils.NearbyFABUtils.addAnchorToBigFABs
import fr.free.nrw.commons.utils.NearbyFABUtils.addAnchorToSmallFABs
import fr.free.nrw.commons.utils.NearbyFABUtils.removeAnchorFromFAB
import fr.free.nrw.commons.utils.NetworkUtils.isInternetConnectionEstablished
import fr.free.nrw.commons.utils.SystemThemeUtils
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import fr.free.nrw.commons.utils.copyToClipboard
import fr.free.nrw.commons.utils.handleGeoCoordinates
import fr.free.nrw.commons.utils.handleWebUrl
import fr.free.nrw.commons.utils.isMonumentsEnabled
import fr.free.nrw.commons.wikidata.WikidataConstants
import fr.free.nrw.commons.wikidata.WikidataEditListener
import fr.free.nrw.commons.wikidata.WikidataEditListener.WikidataP18EditListener
import io.reactivex.Completable
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.constants.GeoConstants.UnitOfMeasure
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.ScaleDiskOverlay
import org.osmdroid.views.overlay.TilesOverlay
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named
import kotlin.concurrent.Volatile
import kotlin.math.ln

class NearbyParentFragment :
    CommonsDaggerSupportFragment(),
    NearbyParentFragmentContract.View,
    WikidataP18EditListener,
    LocationUpdateListener,
    LocationPermissionCallback,
    ItemClickListener,
    MediaDetailProvider {
    var binding: FragmentNearbyParentBinding? = null

    val mapEventsOverlay: MapEventsOverlay =
        MapEventsOverlay(
            object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    if (clickedMarker != null) {
                        clickedMarker!!.closeInfoWindow()
                    } else {
                        Timber.e("CLICKED MARKER IS NULL")
                    }
                    if (isListBottomSheetExpanded) {
                        // Back should first hide the bottom sheet if it is expanded
                        hideBottomSheet()
                    } else if (isDetailsBottomSheetVisible) {
                        hideBottomDetailsSheet()
                    }
                    return true
                }

                override fun longPressHelper(p: GeoPoint): Boolean = false
            },
        )

    @Inject
    lateinit var locationManager: LocationServiceManager

    @Inject
    lateinit var nearbyController: NearbyController

    @Inject
    @Named("default_preferences")
    lateinit var applicationKvStore: JsonKvStore

    @Inject
    lateinit var mediaClient: MediaClient

    lateinit var mediaDetails: MediaDetailPagerFragment

    lateinit var media: Media

    @Inject
    lateinit var bookmarkLocationDao: BookmarkLocationsDao

    @Inject
    lateinit var placesRepository: PlacesRepository

    @Inject
    lateinit var cameraCoordinator: ContributionCameraCoordinator

    @Inject
    lateinit var contributionImagePicker: ContributionImagePicker

    @Inject
    lateinit var uploadCoordinator: ContributionUploadCoordinator

    @Inject
    lateinit var wikidataEditListener: WikidataEditListener

    @Inject
    lateinit var systemThemeUtils: SystemThemeUtils

    @Inject
    lateinit var commonPlaceClickActions: CommonPlaceClickActions

    @Inject
    lateinit var placeTypeLabelsClient: PlaceTypeLabelsClient

    private var locationPermissionsHelper: LocationPermissionsHelper? = null
    private var nearbyFilterSearchRecyclerViewAdapter: NearbyFilterSearchRecyclerViewAdapter? = null
    private var searchQueryDisposable: Disposable? = null
    private var bottomSheetListBehavior: BottomSheetBehavior<*>? = null
    private var bottomSheetDetailsBehavior: BottomSheetBehavior<*>? = null
    private var rotateBackward: Animation? = null
    private var fabClose: Animation? = null
    private var fabOpen: Animation? = null
    private var rotateForward: Animation? = null
    private var broadcastReceiver: BroadcastReceiver? = null
    private var isNetworkErrorOccurred = false
    private var snackbar: Snackbar? = null
    private var hasShownOfflinePinsMessage = false
    private var view: View? = null
    private var scope: LifecycleCoroutineScope? = null
    private var presenter: NearbyParentFragmentPresenter? = null

    @Suppress("ktlint:standard:backing-property-naming")
    private var _isDarkTheme = false
    private var isFABsExpanded = false
    private var selectedPlace: Place? = null
    private var clickedMarker: Marker? = null
    private var progressDialog: ProgressDialog? = null
    private val exportDisposable = CompositeDisposable()
    private var isPermissionDenied = false
    private var recenterToUserLocation = false
    private var hasCenteredMapOnLocation = false
    private var mapCenter: GeoPoint? = null
    var intentFilter: IntentFilter = IntentFilter(NETWORK_INTENT_ACTION)
    private var lastPlaceToCenter: Place? = null
    private var lastKnownLocation: LatLng? = null
    private var isVisibleToUser = false
    private var lastFocusLocation: LatLng? = null
    private var adapter: PlaceAdapter? = null
    private var lastMapFocus: GeoPoint? = null
    private var nearbyParentFragmentInstanceReadyCallback: NearbyParentFragmentInstanceReadyCallback? =
        null
    private var isAdvancedQueryFragmentVisible = false
    private var nearestPlace: Place? = null
    private var isDepictsPickerMode: Boolean = false
    private var allPhotoLatLngs: ArrayList<LatLng>? = null
    private var photoPinBoundingBox: BoundingBox? = null
    private var needsZoomOut: Boolean = true

    @Volatile
    private var stopQuery = false
    private var drawableCache: MutableMap<Pair<Context, Int>, Drawable>? = null

    // Explore map data (for if we came from Explore)
    private var prevZoom = 0.0
    private var prevLatitude = 0.0
    private var prevLongitude = 0.0

    private val searchHandler = Handler()
    private val searchRunnable: Runnable? = null

    private var gridLayoutManager: GridLayoutManager? = null
    private var dataList: MutableList<BottomSheetItem>? = null
    private var bottomSheetAdapter: BottomSheetAdapter? = null

    private var userLocationOverlay: Overlay? = null
    private var userLocationErrorOverlay: Overlay? = null

    private val galleryPickLauncherForResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            uploadCoordinator.handleActivityResultWithCallback(
                requireActivity(),
                object : FilePicker.HandleActivityResult {
                    override fun onHandleActivityResult(callbacks: FilePicker.Callbacks) {
                        // Handle the result from the gallery
                        contributionImagePicker.onPictureReturnedFromGallery(
                            result,
                            requireActivity(),
                            callbacks,
                        )
                    }
                },
            )
        }

    private val customSelectorLauncherForResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result: ActivityResult? ->
            uploadCoordinator.handleActivityResultWithCallback(
                requireActivity(),
                object : FilePicker.HandleActivityResult {
                    override fun onHandleActivityResult(callbacks: FilePicker.Callbacks) {
                        if (result != null) {
                            FilePicker.onPictureReturnedFromCustomSelector(
                                result,
                                requireActivity(),
                                callbacks,
                            )
                        }
                    }
                },
            )
        }

    private val cameraPickLauncherForResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result: ActivityResult? ->
            uploadCoordinator.handleActivityResultWithCallback(
                requireActivity(),
                object : FilePicker.HandleActivityResult {
                    override fun onHandleActivityResult(callbacks: FilePicker.Callbacks) {
                        if (result != null) {
                            FilePicker.onPictureReturnedFromCamera(
                                result,
                                requireActivity(),
                                callbacks,
                            )
                        }
                    }
                },
            )
        }

    private lateinit var inAppCameraLocationPermissionLauncher: ActivityResultLauncher<Array<String>>

    private val locationPermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                locationPermissionGranted()
            } else {
                if (shouldShowRequestPermissionRationale(permission.ACCESS_FINE_LOCATION)) {
                    showAlertDialog(
                        requireActivity(),
                        getString(fr.free.nrw.commons.R.string.location_permission_title),
                        getString(fr.free.nrw.commons.R.string.location_permission_rationale_nearby),
                        getString(fr.free.nrw.commons.R.string.ok),
                        getString(fr.free.nrw.commons.R.string.cancel),
                        {
                            askForLocationPermission()
                        },
                        null,
                        null,
                    )
                } else {
                    if (isPermissionDenied) {
                        locationPermissionsHelper?.showAppSettingsDialog(
                            requireActivity(),
                            fr.free.nrw.commons.R.string.nearby_needs_location,
                        )
                    }
                    Timber.d("The user checked 'Don't ask again' or denied the permission twice")
                    isPermissionDenied = true
                }
            }
        }

    /**
     * WLM URL
     */
    val wlmUrl =
        "https://commons.wikimedia.org/wiki/Commons:Mobile_app/Contributing_to_WLM_using_the_app"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        Label.init(requireContext().applicationContext)
        loadExploreMapData()

        binding = FragmentNearbyParentBinding.inflate(inflater, container, false)
        view = binding!!.root

        initNetworkBroadCastReceiver()
        scope = viewLifecycleOwner.lifecycleScope
        presenter =
            NearbyParentFragmentPresenter(
                bookmarkLocationDao!!,
                placesRepository!!,
                nearbyController!!,
            )
        progressDialog = ProgressDialog(activity)
        progressDialog!!.setCancelable(false)
        progressDialog!!.setMessage(getString(fr.free.nrw.commons.R.string.saving_in_progress))
        setHasOptionsMenu(true)

        // Inflate the layout for this fragment
        return view
    }

    override fun onCreateOptionsMenu(
        menu: Menu,
        inflater: MenuInflater,
    ) {
        if (isDepictsPickerMode) return

        inflater.inflate(fr.free.nrw.commons.R.menu.nearby_fragment_menu, menu)
        val refreshButton = menu.findItem(fr.free.nrw.commons.R.id.item_refresh)
        val listMenu = menu.findItem(fr.free.nrw.commons.R.id.list_sheet)
        val showInExploreButton = menu.findItem(fr.free.nrw.commons.R.id.list_item_show_in_explore)
        val saveAsGPXButton = menu.findItem(fr.free.nrw.commons.R.id.list_item_gpx)
        val saveAsKMLButton = menu.findItem(fr.free.nrw.commons.R.id.list_item_kml)
        val onlyNeedsPhotoButton = menu.findItem(fr.free.nrw.commons.R.id.item_only_needs_photo)
        showOnlyNeedsPhotoState(onlyNeedsPhotoButton)
        onlyNeedsPhotoButton.setOnMenuItemClickListener {
            NearbyFilterState.setNeedPhotoSelected(!NearbyFilterState.getInstance().isNeedPhotoSelected)
            showOnlyNeedsPhotoState(it)
            setFilterState()
            presenter?.onOnlyNeedsPhotoChanged()
            true
        }
        refreshButton.setOnMenuItemClickListener {
            runNearbyMenuAction { emptyCache() }
            false
        }
        listMenu.setOnMenuItemClickListener {
            listOptionMenuItemClicked()
            false
        }

        showInExploreButton.setOnMenuItemClickListener { item ->
            (context as MainActivity).loadExploreMapFromNearby(
                binding?.map?.zoomLevelDouble ?: 0.0, // Using safe calls to avoid NPE
                binding?.map?.mapCenter?.latitude ?: 0.0,
                binding?.map?.mapCenter?.longitude ?: 0.0,
            )
            return@setOnMenuItemClickListener true
        }

        saveAsGPXButton.setOnMenuItemClickListener {
            runNearbyMenuAction {
                val dialog = progressDialog ?: return@runNearbyMenuAction
                dialog.setTitle(getString(fr.free.nrw.commons.R.string.saving_gpx_file))
                dialog.show()
                savePlacesAsGPX()
            }
            false
        }
        saveAsKMLButton.setOnMenuItemClickListener {
            runNearbyMenuAction {
                val dialog = progressDialog ?: return@runNearbyMenuAction
                dialog.setTitle(getString(fr.free.nrw.commons.R.string.saving_kml_file))
                dialog.show()
                savePlacesAsKML()
            }
            false
        }
    }

    /** Shows a red pin when only places without a picture are shown, red and green pins otherwise. */
    private fun showOnlyNeedsPhotoState(item: MenuItem) {
        if (NearbyFilterState.getInstance().isNeedPhotoSelected) {
            item.setIcon(fr.free.nrw.commons.R.drawable.ic_nearby_red_pin)
            item.setTitle(fr.free.nrw.commons.R.string.nearby_show_all_places)
        } else {
            item.setIcon(fr.free.nrw.commons.R.drawable.ic_nearby_all_pins)
            item.setTitle(fr.free.nrw.commons.R.string.nearby_show_only_needs_photo)
        }
    }

    // Cache and export actions surface all storage failures as IllegalStateException to the menu host.
    @Suppress("TooGenericExceptionCaught")
    private inline fun runNearbyMenuAction(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            throw IllegalStateException(e)
        }
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        // Initialize the launcher in the appropriate lifecycle method (e.g., onViewCreated)
        inAppCameraLocationPermissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
                cameraCoordinator.handleLocationPermissionResult(
                    requireActivity(),
                    result,
                    inAppCameraLocationPermissionLauncher,
                    cameraPickLauncherForResult,
                )
            }
        _isDarkTheme = systemThemeUtils?.isDeviceInNightMode() == true
        if (isMonumentsEnabled) {
            binding?.rlContainerWlmMonthMessage?.visibility = View.VISIBLE
        } else {
            binding?.rlContainerWlmMonthMessage?.visibility = View.GONE
        }
        locationPermissionsHelper =
            locationManager?.let { LocationPermissionsHelper(requireActivity(), it, this) }

        // Set up the floating activity button to toggle the visibility of the legend
        binding?.fabLegend?.setOnClickListener {
            if (binding?.nearbyLegendLayout?.root?.visibility == View.VISIBLE) {
                binding?.nearbyLegendLayout?.root?.visibility = View.GONE
            } else {
                binding?.nearbyLegendLayout?.root?.visibility = View.VISIBLE
            }
        }

        arguments?.let {
            isDepictsPickerMode = it.getBoolean(ARG_PICKER_MODE, false)
            if (isDepictsPickerMode) {
                allPhotoLatLngs = it.getParcelableArrayList(ARG_PHOTO_LATLNGS)
                if (!allPhotoLatLngs.isNullOrEmpty()) {
                    val first = allPhotoLatLngs!![0]
                    lastMapFocus = GeoPoint(first.latitude, first.longitude)
                    mapCenter = lastMapFocus
                    needsZoomOut = true
                }
            }
        }

        presenter?.attachView(this)
        isPermissionDenied = false
        recenterToUserLocation = false
        hasCenteredMapOnLocation = false
        initThemePreferences()
        initViews()
        presenter?.setActionListeners(applicationKvStore)
        presenter?.removeOldCachedPlaces(applicationKvStore)
        org.osmdroid.config.Configuration
            .getInstance()
            .load(requireContext(), PreferenceManager.getDefaultSharedPreferences(requireContext()))

        // Use the Wikimedia tile server, rather than OpenStreetMap (Mapnik)
        binding?.map?.setTileSource(TileSourceFactory.WIKIMEDIA)
        binding?.map?.setTilesScaledToDpi(true)

        // Add referer HTTP header because the Wikimedia tile server requires it.
        org.osmdroid.config.Configuration
            .getInstance()
            .getAdditionalHttpRequestProperties()
            .put("Referer", "http://maps.wikimedia.org/")

        if (lastMapFocus == null && applicationKvStore?.lastLocation != null) {
            // Checking for last searched location
            val locationLatLng = applicationKvStore!!.lastLocation!!.split(",")
            lastMapFocus = GeoPoint(locationLatLng[0].toDouble(), locationLatLng[1].toDouble())
        } else if (lastMapFocus == null) {
            lastMapFocus = GeoPoint(DEFAULT_LATITUDE, DEFAULT_LONGITUDE)
        }

        val scaleBarOverlay = ScaleBarOverlay(binding?.map)
        scaleBarOverlay.setScaleBarOffset(SCALE_BAR_OFFSET_X, SCALE_BAR_OFFSET_Y)
        val barPaint =
            Paint().apply {
                setARGB(
                    SCALE_BAR_BACKGROUND_ALPHA,
                    SCALE_BAR_BACKGROUND_RED,
                    SCALE_BAR_BACKGROUND_GREEN,
                    SCALE_BAR_BACKGROUND_BLUE,
                )
            }
        scaleBarOverlay.setBackgroundPaint(barPaint)
        scaleBarOverlay.enableScaleBar()
        binding?.map?.overlays?.add(scaleBarOverlay)
        binding
            ?.map
            ?.getZoomController()
            ?.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        binding?.map?.controller?.setZoom(ZOOM_LEVEL.toInt())

        // if we came from Explore map using 'Show in Nearby', load Explore map camera position
        if (isCameFromExploreMap()) {
            moveCameraToPosition(
                GeoPoint(prevLatitude, prevLongitude),
                prevZoom,
                1L,
            )
        }
        binding?.map?.getOverlays()?.add(mapEventsOverlay)

        binding?.map?.addMapListener(
            object : MapListener {
                override fun onScroll(event: ScrollEvent): Boolean {
                    presenter?.handleMapScrolled(scope, !isNetworkErrorOccurred)
                    return true
                }

                override fun onZoom(event: ZoomEvent): Boolean = false
            },
        )

        binding?.map?.setMultiTouchControls(true)
        nearbyParentFragmentInstanceReadyCallback?.onReady()
        initNearbyFilter()
        addCheckBoxCallback()
        if (!isCameFromExploreMap()) {
            // Jump instead of animating from 0,0: searches use the visible map area
            binding?.map?.controller?.setCenter(lastMapFocus)
        }
        moveCameraToPosition(lastMapFocus!!)
        initRvNearbyList()
        onResume()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            binding?.tvAttribution?.text =
                Html.fromHtml(
                    getString(fr.free.nrw.commons.R.string.map_attribution),
                    Html.FROM_HTML_MODE_LEGACY,
                )
        } else {
            @Suppress("DEPRECATION")
            binding?.tvAttribution?.text =
                Html.fromHtml(getString(fr.free.nrw.commons.R.string.map_attribution))
        }
        binding?.tvAttribution?.movementMethod = LinkMovementMethod.getInstance()
        if (!isDepictsPickerMode) {
            binding?.nearbyFilterList?.btnAdvancedOptions?.setOnClickListener {
                binding
                    ?.nearbyFilter
                    ?.searchViewLayout
                    ?.searchView
                    ?.clearFocus()
                showHideAdvancedQueryFragment(true)
                val fragment = AdvanceQueryFragment()
                val bundle = Bundle()
                try {
                    bundle.putString(
                        "query",
                        FileUtils.readFromResource("/queries/radius_query_for_upload_wizard.rq"),
                    )
                } catch (e: IOException) {
                    Timber.e(e)
                }
                fragment.arguments = bundle
                fragment.callback =
                    object : AdvanceQueryFragment.Callback {
                        override fun close() {
                            showHideAdvancedQueryFragment(false)
                        }

                        override fun reset() {
                            resetAdvancedQuery()
                        }

                        override fun apply(query: String) {
                            presenter?.setAdvancedQuery(query)
                            presenter?.updateMapAndList(LocationChangeType.CUSTOM_QUERY)
                            showHideAdvancedQueryFragment(false)
                        }
                    }
                childFragmentManager
                    .beginTransaction()
                    .replace(fr.free.nrw.commons.R.id.fl_container_nearby_children, fragment)
                    .commit()
            }

            binding?.tvLearnMore?.setOnClickListener {
                onLearnMoreClicked()
            }
        }

        // hide fab components if depicts picker mode
        if (isDepictsPickerMode) {
            binding?.fabCamera?.visibility = View.GONE
            binding?.fabPlus?.visibility = View.GONE
            binding?.fabLegend?.visibility = View.GONE
            binding?.nearbyFilter?.root?.visibility = View.GONE
            binding?.rlContainerWlmMonthMessage?.visibility = View.GONE
            binding?.bottomSheetNearby?.root?.visibility = View.GONE
        }

        if (!locationPermissionsHelper?.checkLocationPermission(requireActivity())!!) {
            askForLocationPermission()
        }
        applyNearbyFabLayout()
    }

    fun addPhotoMarkerIfDepictsMode() {
        if (isDepictsPickerMode) {
            addPhotoMarkers(allPhotoLatLngs!!)
        }
    }

    /**
     * called when new location data is received from Explore map without re-creating the fragment
     */
    fun onExploreMapDataReceived(bundle: Bundle) {
        if (bundle.containsKey("prev_zoom")) {
            prevZoom = bundle.getDouble("prev_zoom")
            prevLatitude = bundle.getDouble("prev_latitude")
            prevLongitude = bundle.getDouble("prev_longitude")
            if (binding?.map != null) {
                moveCameraToPosition(GeoPoint(prevLatitude, prevLongitude), prevZoom, 1L)
            }
            if (isResumed) {
                val changeType =
                    fr.free.nrw.commons.location.LocationServiceManager.LocationChangeType.MAP_UPDATED
                presenter?.updateMapAndList(changeType)
            }
        }
    }

    /**
     * Fetch Explore map camera data from fragment arguments if any.
     */
    fun loadExploreMapData() {
        // get fragment arguments
        if (arguments != null) {
            prevZoom = requireArguments().getDouble("prev_zoom")
            prevLatitude = requireArguments().getDouble("prev_latitude")
            prevLongitude = requireArguments().getDouble("prev_longitude")
        }
    }

    /**
     * Checks if fragment arguments contain data from Explore map. if present, then the user
     * navigated from Explore using 'Show in Nearby'.
     *
     * @return true if user navigated from Explore map
     */
    fun isCameFromExploreMap(): Boolean = prevZoom != 0.0 || prevLatitude != 0.0 || prevLongitude != 0.0

    /**
     * Initialise background based on theme, this should be doe ideally via styles, that would need
     * another refactor
     */
    private fun initThemePreferences() {
        if (_isDarkTheme) {
            binding!!.bottomSheetNearby.rvNearbyList.setBackgroundColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.contributionListDarkBackground),
            )
            binding!!.nearbyFilterList.checkboxTriStates.setTextColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.white),
            )
            binding!!.nearbyFilterList.checkboxTriStates.setTextColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.white),
            )
            binding!!.nearbyFilterList.root.setBackgroundColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.contributionListDarkBackground),
            )
            binding!!
                .map.overlayManager.tilesOverlay
                .setColorFilter(TilesOverlay.INVERT_COLORS)
        } else {
            binding!!.bottomSheetNearby.rvNearbyList.setBackgroundColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.white),
            )
            binding!!.nearbyFilterList.checkboxTriStates.setTextColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.contributionListDarkBackground),
            )
            binding!!.nearbyFilterList.root.setBackgroundColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.white),
            )
            binding!!.nearbyFilterList.root.setBackgroundColor(
                requireContext().resources.getColor(fr.free.nrw.commons.R.color.white),
            )
        }
    }

    private fun initRvNearbyList() {
        binding!!.bottomSheetNearby.rvNearbyList.layoutManager = LinearLayoutManager(context)
        adapter =
            PlaceAdapter(
                bookmarkLocationsDao = bookmarkLocationDao,
                scope = scope,
                onPlaceClicked = { place: Place ->
                    moveCameraToPosition(
                        GeoPoint(
                            place.location.latitude,
                            place.location.longitude,
                        ),
                    )
                },
                onBookmarkClicked = { place: Place?, _: Boolean? ->
                    presenter!!.toggleBookmarkedStatus(place, scope)
                },
                commonPlaceClickActions = commonPlaceClickActions,
                inAppCameraLocationPermissionLauncher = inAppCameraLocationPermissionLauncher,
                galleryPickLauncherForResult = galleryPickLauncherForResult,
                cameraPickLauncherForResult = cameraPickLauncherForResult,
            )
        binding!!.bottomSheetNearby.rvNearbyList.adapter = adapter
    }

    private fun addCheckBoxCallback() {
        binding!!.nearbyFilterList.checkboxTriStates.setCallback { o, state, b, b1 ->
            presenter!!.filterByMarkerType(
                o,
                state,
                b,
                b1,
            )
        }
    }

    private fun performMapReadyActions() {
        if (!isDepictsPickerMode &&
            activity is MainActivity &&
            (activity as MainActivity).activeFragment == ActiveFragment.NEARBY
        ) {
            if (applicationKvStore!!.doNotAskForLocationPermission &&
                !locationPermissionsHelper!!.checkLocationPermission(requireActivity())
            ) {
                isPermissionDenied = true
            }
        }
        presenter!!.onMapReady()
    }

    private fun addPhotoMarkers(coordList: ArrayList<LatLng>) {
        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var minLng = Double.MAX_VALUE
        var maxLng = -Double.MAX_VALUE

        if (coordList.isEmpty()) return

        coordList.forEachIndexed { index, latLng ->
            // add marker details
            val marker = Marker(binding?.map)
            marker.position = GeoPoint(latLng.latitude, latLng.longitude)
            marker.title = "Photo ${index + 1}"
            marker.icon = getDrawable(requireContext(), R.drawable.ic_mappin)
            binding!!.map.overlays.add(marker)
            // disable zooming in to the pin , only show the info
            // close details of if open place to avoid confusion
            marker.setOnMarkerClickListener { m: Marker, mapView: MapView? ->
                bottomSheetDetailsBehavior?.state = BottomSheetBehavior.STATE_HIDDEN
                m.showInfoWindow()
                true
            }
        }
        allPhotoLatLngs!!.forEach {
            minLat = minLat.coerceAtMost(it.latitude)
            maxLat = maxLat.coerceAtLeast(it.latitude)
            minLng = minLng.coerceAtMost(it.longitude)
            maxLng = maxLng.coerceAtLeast(it.longitude)
        }
        photoPinBoundingBox = BoundingBox(maxLat, maxLng, minLat, minLng)
        // center on average of all photos coordinates and zoom out and run only once
        // only if multiple pins are present
        if (needsZoomOut && allPhotoLatLngs?.size!! > 1) {
            val preferredZoom = if (prevZoom > 0.0) prevZoom else ZOOM_LEVEL.toDouble()
            // Calculate what zoom the bounding box WOULD use
            val boundingBoxZoom =
                binding!!.map.calculateBoundingBoxZoom(
                    photoPinBoundingBox!!,
                    BOUNDING_BOX_BORDER_SIZE_PX,
                )
            // BoundingBox might zoom out too far if pins are situated far apart ,
            // which makes the query very slow. so we restrict it
            if (boundingBoxZoom < preferredZoom) {
                binding?.map?.controller?.setZoom(preferredZoom)
                binding?.map?.controller?.animateTo(lastMapFocus)
            } else {
                binding?.map?.zoomToBoundingBox(
                    photoPinBoundingBox,
                    true,
                    BOUNDING_BOX_BORDER_SIZE_PX,
                )
            }
            needsZoomOut = false
        }
        binding?.map?.invalidate()
    }

    override fun askForLocationPermission() {
        Timber.d("Asking for location permission")
        locationPermissionLauncher.launch(permission.ACCESS_FINE_LOCATION)
    }

    private fun locationPermissionGranted(shouldRecenter: Boolean = true) {
        isPermissionDenied = false
        applicationKvStore.doNotAskForLocationPermission = false
        lastKnownLocation = locationManager.getLastLocation()
        val target = lastKnownLocation

        if (target != null) {
            val targetP = GeoPoint(target.latitude, target.longitude)
            updateUserLocationOverlays(targetP, true)
            if (shouldRecenter) {
                mapCenter = targetP
                binding?.map?.controller?.setCenter(targetP)
                if (!isCameFromExploreMap() && !isDepictsPickerMode) {
                    moveCameraToPosition(targetP)
                }
                hasCenteredMapOnLocation = true
            }
        } else if (locationManager.isGPSProviderEnabled() || locationManager.isNetworkProviderEnabled()) {
            locationManager.requestLocationUpdatesFromProvider(LocationManager.NETWORK_PROVIDER)
            locationManager.requestLocationUpdatesFromProvider(LocationManager.GPS_PROVIDER)
            setProgressBarVisibility(true)
        } else {
            activity?.let {
                locationPermissionsHelper?.showLocationOffDialog(
                    it,
                    R.string.ask_to_turn_location_on_text,
                )
            }
        }

        presenter?.onMapReady()
        registerUnregisterLocationListener(false)
    }

    /**
     * Helper method to get the zoom level required to show the bounding box
     */
    fun MapView.calculateBoundingBoxZoom(
        boundingBox: BoundingBox,
        padding: Int,
    ): Double {
        val mapWidth = (width - padding * 2).toDouble()
        val mapHeight = (height - padding * 2).toDouble()
        if (mapWidth <= 0 || mapHeight <= 0) return 15.0

        val zoomLat = ln(mapHeight * DEGREES_IN_FULL_CIRCLE / (MAP_TILE_SIZE_PX * boundingBox.latitudeSpan)) / ln(2.0)
        val zoomLng = ln(mapWidth * DEGREES_IN_FULL_CIRCLE / (MAP_TILE_SIZE_PX * boundingBox.longitudeSpan)) / ln(2.0)

        return minOf(zoomLat, zoomLng)
    }

    override fun onResume() {
        super.onResume()
        binding?.map?.onResume()
        clickedMarker?.infoWindow?.isOpen?.let {
            if (!it) {
                bottomSheetDetailsBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
            }
        }
        presenter?.attachView(this)
        registerNetworkReceiver()

        binding?.map?.setMultiTouchControls(true)
        binding?.map?.isClickable = true

        if (isResumed &&
            (activity as? MainActivity)?.activeFragment == ActiveFragment.NEARBY &&
            !isDepictsPickerMode
        ) {
            if (activity?.let { locationPermissionsHelper?.checkLocationPermission(it) } == true) {
                locationPermissionGranted(shouldRecenter = !hasCenteredMapOnLocation)
            } else {
                startMapWithoutPermission(shouldRecenter = !hasCenteredMapOnLocation)
            }
        }
        drawableCache = HashMap()
    }

    /**
     * Starts the map without GPS and without permission By default it points to DEFAULT_LATITUDE,DEFAULT_LONGITUDE
     * coordinates, other than that it points to the last known location which can be get by the key
     * "LastLocation" from applicationKvStore
     */
    private fun startMapWithoutPermission(shouldRecenter: Boolean = true) {
        if (applicationKvStore!!.lastLocation != null) {
            val locationLatLng =
                applicationKvStore!!
                    .lastLocation!!
                    .split(",".toRegex())
                    .dropLastWhile { it.isEmpty() }
                    .toTypedArray()
            lastKnownLocation =
                LatLng(
                    locationLatLng[0].toDouble(),
                    locationLatLng[1].toDouble(),
                    1f,
                )
        } else {
            lastKnownLocation = defaultLatLng
        }
        if (shouldRecenter) {
            if (binding!!.map != null && !isCameFromExploreMap()) {
                moveCameraToPosition(
                    GeoPoint(lastKnownLocation!!.latitude, lastKnownLocation!!.longitude),
                )
            }
            hasCenteredMapOnLocation = true
        }
        presenter!!.onMapReady()
    }

    private fun registerNetworkReceiver() {
        if (activity != null) {
            requireActivity().registerReceiver(broadcastReceiver, intentFilter)
        }
    }

    override fun onPause() {
        super.onPause()
        binding!!.map.onPause()
        compositeDisposable.clear()
        exportDisposable.clear()
        if (progressDialog?.isShowing == true) {
            progressDialog?.dismiss()
        }
        presenter!!.detachView()
        registerUnregisterLocationListener(true)
        try {
            if (broadcastReceiver != null && activity != null) {
                requireContext().unregisterReceiver(broadcastReceiver)
            }

            if (locationManager != null && presenter != null) {
                locationManager!!.removeLocationListener(presenter!!)
                locationManager!!.unregisterLocationManager()
            }
        } catch (e: IllegalArgumentException) {
            Timber.e(e)
            // Broadcast receivers should always be unregistered inside catch,
            // you never know if they were already registered or not
        } catch (e: IllegalStateException) {
            Timber.e(e)
        } catch (e: SecurityException) {
            Timber.e(e)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        exportDisposable.clear()
        if (progressDialog?.isShowing == true) {
            progressDialog?.dismiss()
        }
        progressDialog = null
        searchQueryDisposable?.dispose()
        searchQueryDisposable = null
        searchRunnable?.let {
            searchHandler.removeCallbacks(it)
        } ?: run {
            Timber.w("NearbyParentFragment: searchRunnable is null")
        }

        if (presenter == null) Timber.w("NearbyParentFragment: presenter is null")
        if (applicationKvStore == null) Timber.w("NearbyParentFragment: applicationKvStore is null")

        if (::uploadCoordinator.isInitialized && uploadCoordinator.isInternalUploadInProgress) {
            return
        }

        presenter?.removeNearbyPreferences(applicationKvStore ?: return)
    }

    private fun initViews() {
        Timber.d("init views called")
        initBottomSheets()
        loadAnimations()
        setBottomSheetCallbacks()
        addActionToTitle()
        if (!isMonumentsEnabled) {
            NearbyFilterState.setWlmSelected(false)
        }
    }

    /**
     * a) Creates bottom sheet behaviours from bottom sheets, sets initial states and visibility b)
     * Gets the touch event on the map to perform following actions: if fab is open then close fab.
     * if bottom sheet details are expanded then collapse bottom sheet details. if bottom sheet
     * details are collapsed then hide the bottom sheet details. if listBottomSheet is open then
     * hide the list bottom sheet.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun initBottomSheets() {
        bottomSheetListBehavior =
            BottomSheetBehavior.from<View>(binding!!.bottomSheetNearby.bottomSheet)
        bottomSheetDetailsBehavior = BottomSheetBehavior.from(binding!!.bottomSheetDetails.root)
        bottomSheetDetailsBehavior?.setState(BottomSheetBehavior.STATE_HIDDEN)
        binding!!.bottomSheetDetails.root.visibility = View.VISIBLE
        binding?.bottomSheetNearby?.root?.visibility =
            if (isDepictsPickerMode) View.GONE else View.VISIBLE
        bottomSheetListBehavior?.setState(BottomSheetBehavior.STATE_HIDDEN)
    }

    private val spanCount: Int
        /**
         * Determines the number of spans (columns) in the RecyclerView based on device orientation
         * and adapter item count.
         *
         * @return The number of spans to be used in the RecyclerView.
         */
        get() {
            val orientation = resources.configuration.orientation
            return if (bottomSheetAdapter != null) {
                if ((orientation == Configuration.ORIENTATION_PORTRAIT)) {
                    PORTRAIT_SPAN_COUNT
                } else {
                    bottomSheetAdapter!!.itemCount
                }
            } else {
                if ((orientation == Configuration.ORIENTATION_PORTRAIT)) PORTRAIT_SPAN_COUNT else LANDSCAPE_SPAN_COUNT
            }
        }

    fun initNearbyFilter() {
        binding!!.nearbyFilterList.root.visibility = View.GONE
        hideBottomSheet()
        binding!!.nearbyFilter.searchViewLayout.searchView.apply {
            setIconifiedByDefault(false)
            isIconified = false
            setQuery("", false)
            clearFocus()

            imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            enableSearchIconFocus(R.string.nearby_filter_search)
        }
        binding!!.nearbyFilter.searchViewLayout.searchView.setOnQueryTextFocusChangeListener { v, hasFocus ->
            setLayoutHeightAlignedToWidth(
                FILTER_LIST_HEIGHT_TO_WIDTH_RATIO,
                binding!!.nearbyFilterList.root,
            )
            if (hasFocus) {
                binding!!.nearbyFilterList.root.visibility = View.VISIBLE
                presenter!!.searchViewGainedFocus()
            } else {
                binding!!.nearbyFilterList.root.visibility = View.GONE
            }
        }
        binding!!.nearbyFilterList.searchListView.setHasFixedSize(true)
        binding!!.nearbyFilterList.searchListView.addItemDecoration(
            DividerItemDecoration(
                context,
                DividerItemDecoration.VERTICAL,
            ),
        )
        val linearLayoutManager = LinearLayoutManager(activity)
        linearLayoutManager.orientation = LinearLayoutManager.VERTICAL
        binding!!.nearbyFilterList.searchListView.layoutManager = linearLayoutManager
        nearbyFilterSearchRecyclerViewAdapter =
            NearbyFilterSearchRecyclerViewAdapter(
                context,
                ArrayList(Label.valuesAsList()),
                binding!!.nearbyFilterList.searchListView,
            )
        nearbyFilterSearchRecyclerViewAdapter!!.setCallback(
            object : NearbyFilterSearchRecyclerViewAdapter.Callback {
                override fun setCheckboxUnknown() {
                    presenter!!.setCheckboxUnknown()
                }

                override fun filterByMarkerType(
                    selectedLabels: ArrayList<Label>,
                    i: Int,
                    b: Boolean,
                    b1: Boolean,
                ) {
                    presenter!!.filterByMarkerType(selectedLabels, i, b, b1)
                    updateFilterBadge()
                }

                override fun isDarkTheme(): Boolean = _isDarkTheme
            },
        )
        restoreStoredFilterSelection()
        loadLocalizedPlaceTypeNames()
        binding!!
            .nearbyFilterList.root
            .layoutParams.width =
            getScreenWidth(
                requireActivity(),
                FILTER_LIST_WIDTH_FRACTION,
            ).toInt()
        binding!!.nearbyFilterList.searchListView.adapter = nearbyFilterSearchRecyclerViewAdapter
        setLayoutHeightAlignedToWidth(FILTER_LIST_HEIGHT_TO_WIDTH_RATIO, binding!!.nearbyFilterList.root)
        searchQueryDisposable?.dispose()
        searchQueryDisposable =
            binding!!
                .nearbyFilter.searchViewLayout.searchView
                .queryTextChanges()
                .debounce(FILTER_SEARCH_DEBOUNCE_MS, TimeUnit.MILLISECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { query: CharSequence ->
                    nearbyFilterSearchRecyclerViewAdapter?.filter?.filter(query.toString())
                }
    }

    private fun loadLocalizedPlaceTypeNames() {
        compositeDisposable.add(
            placeTypeLabelsClient.getLabels(Locale.getDefault().language)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ names ->
                    Label.setLocalizedNames(names)
                    nearbyFilterSearchRecyclerViewAdapter?.notifyDataSetChanged()
                }, { throwable ->
                    Timber.e(throwable, "Failed to load localized place type names")
                })
        )
    }

    private fun restoreStoredFilterSelection() {
        val adapter = nearbyFilterSearchRecyclerViewAdapter ?: return
        val savedLabels = ArrayList(NearbyFilterState.getInstance().selectedLabels)
        adapter.selectedLabels.clear()
        val savedSet = savedLabels.toSet()
        Label.valuesAsList().forEach { label ->
            val isSelected = savedSet.contains(label)
            label.setSelected(isSelected)
            if (isSelected) {
                adapter.selectedLabels.add(label)
            }
        }
        NearbyFilterState.setSelectedLabels(ArrayList(adapter.selectedLabels))
        adapter.notifyDataSetChanged()
        updateFilterBadge()
    }

    private fun updateFilterBadge() {
        val count = nearbyFilterSearchRecyclerViewAdapter?.selectedLabels?.size ?: 0
        val total = Label.values().size
        binding?.nearbyFilter?.searchViewLayout?.filterCount?.apply {
            // all or none selected = effectively no filter
            visibility = if (count in 1 until total) View.VISIBLE else View.GONE
            text = count.toString()
        }
    }

    override fun setCheckBoxAction() {
        binding!!.nearbyFilterList.checkboxTriStates.addAction()
        binding!!.nearbyFilterList.checkboxTriStates.state = CheckBoxTriStates.UNKNOWN
    }

    override fun setCheckBoxState(state: Int) {
        binding!!.nearbyFilterList.checkboxTriStates.state = state
    }

    override fun setFilterState() {
        if (NearbyController.currentLocation != null) {
            presenter!!.filterByMarkerType(
                nearbyFilterSearchRecyclerViewAdapter!!.selectedLabels,
                binding!!.nearbyFilterList.checkboxTriStates.state,
                true,
                false,
            )
        }
    }

    /**
     * Defines how bottom sheets will act on click
     */
    private fun setBottomSheetCallbacks() {
        bottomSheetDetailsBehavior!!.setBottomSheetCallback(
            object : BottomSheetCallback() {
                override fun onStateChanged(
                    bottomSheet: View,
                    newState: Int,
                ) {
                    prepareViewsForSheetPosition(newState)
                }

                override fun onSlide(bottomSheet: View, slideOffset: Float) = Unit
            },
        )

        binding!!.bottomSheetDetails.root.setOnClickListener { v ->
            if (bottomSheetDetailsBehavior!!.state == BottomSheetBehavior.STATE_COLLAPSED) {
                bottomSheetDetailsBehavior!!.setState(BottomSheetBehavior.STATE_EXPANDED)
            } else if (bottomSheetDetailsBehavior!!.state
                == BottomSheetBehavior.STATE_EXPANDED
            ) {
                bottomSheetDetailsBehavior!!.setState(BottomSheetBehavior.STATE_COLLAPSED)
            }
        }

        binding!!
            .bottomSheetNearby.bottomSheet.layoutParams.height =
            requireActivity()
                .windowManager
                .defaultDisplay.height / BOTTOM_SHEET_HEIGHT_DIVISOR * BOTTOM_SHEET_HEIGHT_MULTIPLIER
        bottomSheetListBehavior =
            BottomSheetBehavior.from<View>(binding!!.bottomSheetNearby.bottomSheet)
        bottomSheetListBehavior?.setState(BottomSheetBehavior.STATE_COLLAPSED)
        bottomSheetListBehavior?.setBottomSheetCallback(
            object : BottomSheetCallback() {
                override fun onStateChanged(
                    bottomSheet: View,
                    newState: Int,
                ) {
                    if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                        bottomSheetDetailsBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
                    }
                }

                override fun onSlide(bottomSheet: View, slideOffset: Float) = Unit
            },
        )
        if (isDepictsPickerMode) {
            bottomSheetListBehavior?.state = BottomSheetBehavior.STATE_HIDDEN
        }
    }

    /**
     * Loads animations will be used for FABs
     */
    private fun loadAnimations() {
        fabOpen = AnimationUtils.loadAnimation(activity, fr.free.nrw.commons.R.anim.fab_open)
        fabClose = AnimationUtils.loadAnimation(activity, fr.free.nrw.commons.R.anim.fab_close)
        rotateForward =
            AnimationUtils.loadAnimation(activity, fr.free.nrw.commons.R.anim.rotate_forward)
        rotateBackward =
            AnimationUtils.loadAnimation(activity, fr.free.nrw.commons.R.anim.rotate_backward)
    }

    /**
     *
     */
    private fun addActionToTitle() {
        binding!!.bottomSheetDetails.title.setOnLongClickListener { view ->
            requireContext().copyToClipboard(
                "place",
                binding!!
                    .bottomSheetDetails.title.text
                    .toString(),
            )
            Toast
                .makeText(requireContext(), fr.free.nrw.commons.R.string.text_copy, Toast.LENGTH_SHORT)
                .show()
            true
        }

        binding!!.bottomSheetDetails.title.setOnClickListener { view ->
            bottomSheetListBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
            if (bottomSheetDetailsBehavior!!.state == BottomSheetBehavior.STATE_COLLAPSED) {
                bottomSheetDetailsBehavior!!.setState(BottomSheetBehavior.STATE_EXPANDED)
            } else {
                bottomSheetDetailsBehavior!!.setState(BottomSheetBehavior.STATE_COLLAPSED)
            }
        }
    }

    /**
     * Centers the map in nearby fragment to a given place and updates nearestPlace
     *
     * @param place is new center of the map
     */
    override fun centerMapToPlace(place: Place?) {
        Timber.d("Map is centered to place")
        val cameraShift: Double
        if (null != place) {
            lastPlaceToCenter = place
            nearestPlace = place
        }

        if (null != lastPlaceToCenter) {
            val configuration = requireActivity().resources.configuration
            cameraShift =
                if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
                    CAMERA_TARGET_SHIFT_FACTOR_PORTRAIT
                } else {
                    CAMERA_TARGET_SHIFT_FACTOR_LANDSCAPE
                }
            recenterMap(
                LatLng(
                    lastPlaceToCenter!!.location.latitude - cameraShift,
                    lastPlaceToCenter!!.getLocation().longitude,
                    0f,
                ),
            )
        }
        highlightNearestPlace(place!!)
    }

    override fun updateListFragment(placeList: List<Place>) {
        adapter!!.clear()
        adapter!!.items = placeList.filter { it.name.isNotEmpty() }
        binding!!.bottomSheetNearby.noResultsMessage.visibility =
            if (placeList.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun getLastLocation(): LatLng = lastKnownLocation!!

    override fun getLastMapFocus(): LatLng {
        val latLng =
            LatLng(
                lastMapFocus!!.latitude,
                lastMapFocus!!.longitude,
                LOCATION_ACCURACY_METERS,
            )
        return latLng
    }

    /**
     * Computes location where map should be centered
     *
     * @return returns the last location, if available, else returns default location
     */
    override fun getMapCenter(): LatLng {
        if (applicationKvStore!!.lastLocation != null) {
            val locationLatLng =
                applicationKvStore!!
                    .lastLocation!!
                    .split(",".toRegex())
                    .dropLastWhile { it.isEmpty() }
                    .toTypedArray()
            lastKnownLocation =
                LatLng(
                    locationLatLng[0].toDouble(),
                    locationLatLng[1].toDouble(),
                    1f,
                )
        } else {
            lastKnownLocation =
                LatLng(
                    DEFAULT_LATITUDE,
                    DEFAULT_LONGITUDE,
                    1f,
                )
        }
        var latLnge = lastKnownLocation!!
        if (mapCenter != null) {
            latLnge =
                LatLng(
                    mapCenter!!.latitude,
                    mapCenter!!.longitude,
                    LOCATION_ACCURACY_METERS,
                )
        }
        return latLnge
    }

    override fun getMapFocus(): LatLng {
        val mapFocusedLatLng =
            LatLng(
                binding!!.map.mapCenter.latitude,
                binding!!.map.mapCenter.longitude,
                LOCATION_ACCURACY_METERS,
            )
        return mapFocusedLatLng
    }

    override fun isAdvancedQueryFragmentVisible(): Boolean = isAdvancedQueryFragmentVisible

    /**
     * Drops a custom Nearby query and loads places for the current map center again.
     * The advanced query editor stays open so the restored query text remains visible.
     */
    fun resetAdvancedQuery() {
        presenter?.setAdvancedQuery("")
        presenter?.updateMapAndList(LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED)
    }

    override fun showHideAdvancedQueryFragment(shouldShow: Boolean) {
        setHasOptionsMenu(!shouldShow)
        binding!!.flContainerNearbyChildren.visibility = if (shouldShow) View.VISIBLE else View.GONE
        isAdvancedQueryFragmentVisible = shouldShow
    }

    override fun isNetworkConnectionEstablished(): Boolean = isInternetConnectionEstablished(activity)

    /**
     * Adds network broadcast receiver to recognize connection established
     */
    private fun initNetworkBroadCastReceiver() {
        broadcastReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    if (activity != null) {
                        if (isInternetConnectionEstablished(activity)) {
                            if (isNetworkErrorOccurred) {
                                presenter!!.updateMapAndList(LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED)
                                isNetworkErrorOccurred = false
                            }

                            if (snackbar != null) {
                                snackbar!!.dismiss()
                                snackbar = null
                            }
                            hasShownOfflinePinsMessage = false
                        } else {
                            if (snackbar == null) {
                                snackbar =
                                    Snackbar.make(
                                        view!!,
                                        fr.free.nrw.commons.R.string.no_internet,
                                        Snackbar.LENGTH_INDEFINITE,
                                    )
                                hasShownOfflinePinsMessage = false
                                setProgressBarVisibility(false)
                            }

                            isNetworkErrorOccurred = true
                            snackbar!!.show()
                        }
                    }
                }
            }
    }

    /**
     * Updates the internet unavailable snackbar to reflect whether cached pins are shown.
     *
     * @param offlinePinsShown Whether there are pins currently being shown on map.
     */
    override fun updateSnackbar(offlinePinsShown: Boolean) {
        if (!isNetworkErrorOccurred || snackbar == null) {
            return
        }
        // Avoid flickering between offline messages while panning; switch once per offline session.
        if (offlinePinsShown && !hasShownOfflinePinsMessage) {
            snackbar!!.setText(fr.free.nrw.commons.R.string.nearby_showing_pins_offline)
            hasShownOfflinePinsMessage = true
        }
    }

    /**
     * Hide or expand bottom sheet according to states of all sheets
     */
    override fun listOptionMenuItemClicked() {
        bottomSheetDetailsBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
        if (bottomSheetListBehavior!!.state == BottomSheetBehavior.STATE_COLLAPSED ||
            bottomSheetListBehavior!!.state == BottomSheetBehavior.STATE_HIDDEN
        ) {
            bottomSheetListBehavior!!.setState(BottomSheetBehavior.STATE_EXPANDED)
        } else if (bottomSheetListBehavior!!.state == BottomSheetBehavior.STATE_EXPANDED) {
            bottomSheetListBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
        }
    }

    /**
     * Returns the location of the top right corner of the map view.
     *
     * @return a `LatLng` object denoting the location of the top right corner of the map.
     */
    override fun getScreenTopRight(): LatLng? {
        val map = binding?.map ?: return null
        val projection = map.projection ?: return null

        val screenTopRight = projection.fromPixels(map.width, 0)
        return if (screenTopRight != null) {
            LatLng(screenTopRight.latitude, screenTopRight.longitude, 0f)
        } else {
            null
        }
    }

    /**
     * Returns the location of the bottom left corner of the map view.
     *
     * @return a `LatLng` object denoting the location of the bottom left corner of the map.
     */
    override fun getScreenBottomLeft(): LatLng? {
        val map = binding?.map ?: return null
        val projection = map.projection ?: return null

        val screenBottomLeft = projection.fromPixels(0, map.height)
        return if (screenBottomLeft != null) {
            LatLng(screenBottomLeft.latitude, screenBottomLeft.longitude, 0f)
        } else {
            null
        }
    }

    override fun populatePlaces(currentLatLng: LatLng) {
        // these two variables have historically been assigned values the opposite of what their
        // names imply, and quite some existing code depends on this fact
        var screenTopRightLatLng = screenBottomLeft
        var screenBottomLeftLatLng = screenTopRight

        // When the nearby fragment is opened immediately upon app launch, the {screenTopRightLatLng}
        // and {screenBottomLeftLatLng} variables return {LatLng(0.0,0.0)} as output.
        // To address this issue, A small delta value {delta = 0.02} is used to adjust the latitude
        // and longitude values for {ZOOM_LEVEL = 15f}.
        // This adjustment helps in calculating the east and west corner LatLng accurately.
        // Note: This only happens when the nearby fragment is opened immediately upon app launch,
        // otherwise {screenTopRightLatLng} and {screenBottomLeftLatLng} are used to determine
        // the east and west corner LatLng.
        if (isZeroLatLng(screenTopRightLatLng) && isZeroLatLng(screenBottomLeftLatLng)) {
            val delta = FALLBACK_BOUNDS_DELTA_DEGREES
            val westCornerLat = currentLatLng.latitude - delta
            val westCornerLong = currentLatLng.longitude - delta
            val eastCornerLat = currentLatLng.latitude + delta
            val eastCornerLong = currentLatLng.longitude + delta
            screenTopRightLatLng =
                LatLng(
                    westCornerLat,
                    westCornerLong,
                    0f,
                )
            screenBottomLeftLatLng =
                LatLng(
                    eastCornerLat,
                    eastCornerLong,
                    0f,
                )
            if (currentLatLng.equals(
                    getLastMapFocus(),
                )
            ) { // Means we are checking around current location
                populatePlacesForCurrentLocation(
                    mapFocus,
                    screenTopRightLatLng,
                    screenBottomLeftLatLng,
                    currentLatLng,
                    null,
                )
            } else {
                populatePlacesForAnotherLocation(
                    mapFocus,
                    screenTopRightLatLng,
                    screenBottomLeftLatLng,
                    currentLatLng,
                    null,
                )
            }
        } else {
            if (currentLatLng.equals(
                    getLastMapFocus(),
                )
            ) { // Means we are checking around current location
                populatePlacesForCurrentLocation(
                    mapFocus,
                    screenTopRightLatLng,
                    screenBottomLeftLatLng,
                    currentLatLng,
                    null,
                )
            } else {
                populatePlacesForAnotherLocation(
                    mapFocus,
                    screenTopRightLatLng,
                    screenBottomLeftLatLng,
                    currentLatLng,
                    null,
                )
            }
        }

        if (recenterToUserLocation) {
            recenterToUserLocation = false
        }
    }

    override fun populatePlaces(
        currentLatLng: LatLng,
        customQuery: String?,
    ) {
        if (customQuery == null || customQuery.isEmpty()) {
            populatePlaces(currentLatLng)
            return
        }
        // these two variables have historically been assigned values the opposite of what their
        // names imply, and quite some existing code depends on this fact
        val screenTopRightLatLng = screenBottomLeft
        val screenBottomLeftLatLng = screenTopRight

        if (currentLatLng.equals(lastFocusLocation) || lastFocusLocation == null || recenterToUserLocation) {
            // Means we are checking around current location
            populatePlacesForCurrentLocation(
                lastKnownLocation,
                screenTopRightLatLng,
                screenBottomLeftLatLng,
                currentLatLng,
                customQuery,
            )
        } else {
            populatePlacesForAnotherLocation(
                lastKnownLocation,
                screenTopRightLatLng,
                screenBottomLeftLatLng,
                currentLatLng,
                customQuery,
            )
        }
        if (recenterToUserLocation) {
            recenterToUserLocation = false
        }
    }

    /**
     * Clears the Nearby local cache and then calls for pin details to be fetched afresh.
     *
     */
    private fun emptyCache() {
        // reload the map once the cache is cleared
        compositeDisposable.add(
            placesRepository!!
                .clearCache()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .andThen(
                    Completable.fromAction {
                        // reload only the pin details, by making all loaded pins gray:
                        val newPlaceGroups =
                            ArrayList<MarkerPlaceGroup>(
                                NearbyController.markerLabelList.size,
                            )
                        for (placeGroup in NearbyController.markerLabelList) {
                            val place =
                                Place(
                                    "",
                                    "",
                                    placeGroup.place.label,
                                    "",
                                    placeGroup.place.getLocation(),
                                    "",
                                    placeGroup.place.siteLinks,
                                    "",
                                    placeGroup.place.exists,
                                    placeGroup.place.entityID,
                                )
                            place.setDistance(placeGroup.place.distance)
                            place.isMonument = placeGroup.place.isMonument
                            newPlaceGroups.add(
                                MarkerPlaceGroup(placeGroup.isBookmarked, place),
                            )
                        }
                        presenter!!.loadPlacesDataAsync(newPlaceGroups, scope)
                    },
                ).subscribe(
                    {
                        Timber.d("Nearby Cache cleared successfully.")
                    },
                    { throwable: Throwable? ->
                        Timber.e(throwable, "Failed to clear the Nearby Cache")
                    },
                ),
        )
    }

    private fun savePlacesAsKML() {
        val savePlacesObservable =
            Observable
                .fromCallable {
                    nearbyController?.getPlacesAsKML(mapFocus)
                }
        exportDisposable.clear()
        exportDisposable.add(
            savePlacesObservable
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { kmlString: String? ->
                        if (kmlString != null) {
                            val timeStamp =
                                SimpleDateFormat(
                                    "yyyyMMdd_HHmmss",
                                    Locale.getDefault(),
                                ).format(Date())
                            val fileName =
                                "KML_" + timeStamp + "_" + System.currentTimeMillis() + ".kml"
                            val saved = saveFile(kmlString, fileName)
                            progressDialog?.dismiss()
                            if (saved) {
                                showOpenFileDialog(requireContext(), fileName, false)
                            } else {
                                Toast
                                    .makeText(
                                        this.context,
                                        getString(fr.free.nrw.commons.R.string.failed_to_save_kml_file),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                            }
                        } else {
                            progressDialog?.dismiss()
                        }
                    },
                    { throwable: Throwable ->
                        progressDialog?.dismiss()
                        Timber.d(throwable)
                        showErrorMessage(
                            getString(fr.free.nrw.commons.R.string.error_fetching_nearby_places) +
                                throwable.localizedMessage,
                        )
                        setProgressBarVisibility(false)
                        presenter!!.lockUnlockNearby(false)
                        setFilterState()
                    },
                ),
        )
    }

    private fun savePlacesAsGPX() {
        val savePlacesObservable =
            Observable
                .fromCallable {
                    nearbyController?.getPlacesAsGPX(mapFocus)
                }
        exportDisposable.clear()
        exportDisposable.add(
            savePlacesObservable
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { gpxString: String? ->
                        if (gpxString != null) {
                            val timeStamp =
                                SimpleDateFormat(
                                    "yyyyMMdd_HHmmss",
                                    Locale.getDefault(),
                                ).format(Date())
                            val fileName =
                                "GPX_" + timeStamp + "_" + System.currentTimeMillis() + ".gpx"
                            val saved = saveFile(gpxString, fileName)
                            progressDialog?.dismiss()
                            if (saved) {
                                showOpenFileDialog(requireContext(), fileName, true)
                            } else {
                                Toast
                                    .makeText(
                                        this.context,
                                        getString(fr.free.nrw.commons.R.string.failed_to_save_gpx_file),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                            }
                        } else {
                            progressDialog?.dismiss()
                        }
                    },
                    { throwable: Throwable ->
                        progressDialog?.dismiss()
                        Timber.d(throwable)
                        showErrorMessage(
                            getString(fr.free.nrw.commons.R.string.error_fetching_nearby_places) +
                                throwable.localizedMessage,
                        )
                        setProgressBarVisibility(false)
                        presenter!!.lockUnlockNearby(false)
                        setFilterState()
                    },
                ),
        )
    }

    fun saveFile(
        string: String,
        fileName: String?,
    ): Boolean {
        if (!isExternalStorageWritable) {
            return false
        }

        val downloadsDir =
            Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS,
            )
        val kmlFile = File(downloadsDir, fileName)

        try {
            val fos = FileOutputStream(kmlFile)
            fos.write(string.toByteArray())
            fos.close()
            return true
        } catch (e: IOException) {
            Timber.e(e, "Could not save KML file")
            return false
        }
    }

    private fun showOpenFileDialog(
        context: Context,
        fileName: String,
        isGPX: Boolean,
    ) {
        val title = getString(fr.free.nrw.commons.R.string.file_saved_successfully)
        val message =
            if ((isGPX)) {
                getString(fr.free.nrw.commons.R.string.do_you_want_to_open_gpx_file)
            } else {
                getString(fr.free.nrw.commons.R.string.do_you_want_to_open_kml_file)
            }
        val runnable = Runnable { openFile(context, fileName, isGPX) }
        showAlertDialog(requireActivity(), title, message, runnable) {
            // No action needed when the dialog is dismissed
        }
    }

    private fun openFile(
        context: Context,
        fileName: String,
        isGPX: Boolean,
    ) {
        val file =
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                fileName,
            )
        val uri =
            FileProvider.getUriForFile(
                context,
                context.applicationContext.packageName + ".provider",
                file,
            )
        val intent = Intent(Intent.ACTION_VIEW)

        if (isGPX) {
            intent.setDataAndType(uri, "application/gpx+xml")
        } else {
            intent.setDataAndType(uri, "application/vnd.google-earth.kml+xml")
        }

        intent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Timber.e(e, "No application available to open the GPX/KML file")
            val errorMessageRes =
                if (isGPX) {
                    fr.free.nrw.commons.R.string.no_application_available_to_open_gpx_files
                } else {
                    fr.free.nrw.commons.R.string.no_application_available_to_open_kml_files
                }
            Toast
                .makeText(
                    context,
                    errorMessageRes,
                    Toast.LENGTH_SHORT,
                ).show()
        }
    }

    /**
     * Fetches and updates the data for a specific place, then updates the corresponding marker on the map.
     *
     * @param place        The Place object containing the initial place data.
     * @param marker       The Marker object on the map representing the place.
     * @param isBookMarked A boolean indicating if the place is bookmarked.
     */
    private fun getPlaceData(
        place: Place,
        marker: Marker,
        isBookMarked: Boolean,
    ) {
        val getPlaceObservable =
            Observable
                .fromCallable {
                    nearbyController?.getPlaces(java.util.List.of(place))
                }
        compositeDisposable.add(
            getPlaceObservable
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { placeList: List<Place> ->
                        val updatedPlace = placeList[0]
                        updatedPlace.distance = place.distance
                        updatedPlace.location = place.location
                        marker.title = updatedPlace.name
                        marker.snippet =
                            if (containsParentheses(updatedPlace.longDescription)) {
                                getTextBetweenParentheses(
                                    updatedPlace.longDescription,
                                )
                            } else {
                                updatedPlace.longDescription
                            }
                        marker.showInfoWindow()
                        presenter!!.handlePinClicked(updatedPlace)
                        savePlaceToDatabase(updatedPlace)
                        val icon =
                            getDrawable(
                                requireContext(),
                                getIconFor(updatedPlace, isBookMarked),
                            )
                        marker.icon = icon
                        binding!!.map.invalidate()
                        binding!!.bottomSheetDetails.dataCircularProgress.visibility = View.GONE
                        binding!!.bottomSheetDetails.icon.visibility = View.VISIBLE
                        binding!!.bottomSheetDetails.wikiDataLl.visibility = View.VISIBLE
                        passInfoToSheet(updatedPlace)
                        hideBottomSheet()
                    },
                    { throwable: Throwable ->
                        Timber.d(throwable)
                        showErrorMessage(
                            getString(fr.free.nrw.commons.R.string.could_not_load_place_data) +
                                throwable.localizedMessage,
                        )
                    },
                ),
        )
    }

    private fun populatePlacesForCurrentLocation(
        currentLatLng: LatLng?,
        screenTopRight: LatLng?,
        screenBottomLeft: LatLng?,
        searchLatLng: LatLng,
        customQuery: String?,
    ) {
        val nearbyPlacesInfoObservable =
            Observable
                .fromCallable {
                    nearbyController?.loadAttractionsFromLocation(
                        currentLatLng,
                        screenTopRight,
                        screenBottomLeft,
                        searchLatLng,
                        false,
                        true,
                        isMonumentsEnabled,
                        customQuery,
                        isOnlyNeedsPhoto(),
                    )
                }

        compositeDisposable.add(
            nearbyPlacesInfoObservable
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { nearbyPlacesInfo: NearbyPlacesInfo ->
                        if (nearbyPlacesInfo.placeList == null || nearbyPlacesInfo.placeList.isEmpty()) {
                            showNoPlaces()
                            showErrorMessage(getString(fr.free.nrw.commons.R.string.no_nearby_places_around))
                            setProgressBarVisibility(false)
                            presenter!!.lockUnlockNearby(false)
                        } else {
                            updateMapMarkers(nearbyPlacesInfo.placeList, searchLatLng)
                            lastFocusLocation = searchLatLng
                            lastMapFocus =
                                GeoPoint(
                                    searchLatLng.latitude,
                                    searchLatLng.longitude,
                                )
                        }
                    } as ((NearbyPlacesInfo?) -> Unit)?,
                    { throwable: Throwable ->
                        Timber.d(throwable)
                        showErrorMessage(
                            getString(fr.free.nrw.commons.R.string.error_fetching_nearby_places) +
                                throwable.localizedMessage,
                        )
                        setProgressBarVisibility(false)
                        presenter!!.lockUnlockNearby(false)
                        setFilterState()
                    },
                ),
        )
    }

    private fun populatePlacesForAnotherLocation(
        currentLatLng: LatLng?,
        screenTopRight: LatLng?,
        screenBottomLeft: LatLng?,
        searchLatLng: LatLng,
        customQuery: String?,
    ) {
        val nearbyPlacesInfoObservable =
            Observable
                .fromCallable {
                    nearbyController?.loadAttractionsFromLocation(
                        currentLatLng,
                        screenTopRight,
                        screenBottomLeft,
                        searchLatLng,
                        false,
                        true,
                        isMonumentsEnabled,
                        customQuery,
                        isOnlyNeedsPhoto(),
                    )
                }

        compositeDisposable.add(
            nearbyPlacesInfoObservable
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { nearbyPlacesInfo: NearbyPlacesInfo ->
                        if (nearbyPlacesInfo.placeList == null || nearbyPlacesInfo.placeList.isEmpty()) {
                            showNoPlaces()
                            showErrorMessage(getString(fr.free.nrw.commons.R.string.no_nearby_places_around))
                            setProgressBarVisibility(false)
                            presenter!!.lockUnlockNearby(false)
                        } else {
                            // Updating last searched location
                            applicationKvStore!!.putString(
                                "LastLocation",
                                searchLatLng.latitude.toString() + "," + searchLatLng.longitude,
                            )

                            // curLatLng is used to calculate distance from the current location to the place
                            // and distance is later on populated to the place
                            updateMapMarkers(nearbyPlacesInfo.placeList, searchLatLng)
                            lastMapFocus =
                                GeoPoint(
                                    searchLatLng.latitude,
                                    searchLatLng.longitude,
                                )
                            stopQuery()
                        }
                    } as ((NearbyPlacesInfo?) -> Unit)?,
                    { throwable: Throwable ->
                        Timber.e(throwable)
                        showErrorMessage(
                            getString(fr.free.nrw.commons.R.string.error_fetching_nearby_places) +
                                throwable.localizedMessage,
                        )
                        setProgressBarVisibility(false)
                        presenter!!.lockUnlockNearby(false)
                        setFilterState()
                    },
                ),
        )
    }

    fun savePlaceToDatabase(place: Place?) {
        placesRepository?.save(place)?.subscribeOn(Schedulers.io())?.subscribe()?.let {
            compositeDisposable.add(
                it,
            )
        }
    }

    /**
     * Stops any ongoing queries and clears all disposables.
     * This method sets the stopQuery flag to true and clears the compositeDisposable
     * to prevent any further processing.
     */
    override fun stopQuery() {
        stopQuery = true
        compositeDisposable.clear()
    }

    /**
     * Populates places for your location, should be used for finding nearby places around a
     * location where you are.
     *
     * @param nearbyPlaces This variable has place list information and distances.
     */
    private fun updateMapMarkers(
        nearbyPlaces: List<Place>,
        curLatLng: LatLng,
    ) {
        presenter!!.updateMapMarkers(nearbyPlaces, curLatLng, scope)
    }

    override fun isListBottomSheetExpanded(): Boolean =
        bottomSheetListBehavior!!.state == BottomSheetBehavior.STATE_EXPANDED

    override fun isDetailsBottomSheetVisible(): Boolean =
        bottomSheetDetailsBehavior!!.state != BottomSheetBehavior.STATE_HIDDEN

    override fun isNearbyFilterListVisible(): Boolean = binding?.nearbyFilterList?.root?.visibility == View.VISIBLE

    override fun hideNearbyFilterList() {
        binding?.nearbyFilterList?.root?.visibility = View.GONE
        binding
            ?.nearbyFilter
            ?.searchViewLayout
            ?.searchView
            ?.clearFocus()
    }

    override fun setBottomSheetDetailsSmaller() {
        if (bottomSheetDetailsBehavior!!.state == BottomSheetBehavior.STATE_EXPANDED) {
            bottomSheetDetailsBehavior!!.setState(BottomSheetBehavior.STATE_COLLAPSED)
        } else {
            bottomSheetDetailsBehavior!!.setState(BottomSheetBehavior.STATE_HIDDEN)
        }
    }

    override fun setRecyclerViewAdapterAllSelected() {
        if (nearbyFilterSearchRecyclerViewAdapter != null &&
            NearbyController.currentLocation != null
        ) {
            nearbyFilterSearchRecyclerViewAdapter!!.setRecyclerViewAdapterAllSelected()
            updateFilterBadge()
        }
    }

    override fun setRecyclerViewAdapterItemsGreyedOut() {
        if (nearbyFilterSearchRecyclerViewAdapter != null &&
            NearbyController.currentLocation != null
        ) {
            nearbyFilterSearchRecyclerViewAdapter!!.setRecyclerViewAdapterItemsGreyedOut()
            updateFilterBadge()
        }
    }

    override fun setProgressBarVisibility(isVisible: Boolean) {
        if (isVisible) {
            binding!!.mapProgressBar.visibility = View.VISIBLE
        } else {
            binding!!.mapProgressBar.visibility = View.GONE
        }
    }

    /**
     * Starts animation of fab plus (turning on opening) and other FABs
     */
    override fun animateFABs() {
        if (binding!!.fabPlus.isShown) {
            if (isFABsExpanded) {
                collapseFABs(true)
            } else {
                expandFABs(false)
            }
        }
    }

    private fun showFABs() {
        addAnchorToBigFABs(
            binding!!.fabPlus,
            binding!!.bottomSheetDetails.root.id,
        )
        binding!!.fabPlus.show()
        addAnchorToSmallFABs(
            binding!!.fabGallery,
            requireView().findViewById<View>(fr.free.nrw.commons.R.id.empty_view).id,
        )
        addAnchorToSmallFABs(
            binding!!.fabCamera,
            requireView().findViewById<View>(fr.free.nrw.commons.R.id.empty_view1).id,
        )
        addAnchorToSmallFABs(
            binding!!.fabCustomGallery,
            requireView().findViewById<View>(fr.free.nrw.commons.R.id.empty_view2).id,
        )
    }

    /**
     * Expands camera and gallery FABs, turn forward plus FAB
     *
     * @param isFABsExpanded true if they are already expanded
     */
    private fun expandFABs(isFABsExpanded: Boolean) {
        if (!isFABsExpanded) {
            showFABs()
            binding!!.fabPlus.startAnimation(rotateForward)
            binding!!.fabCamera.startAnimation(fabOpen)
            binding!!.fabGallery.startAnimation(fabOpen)
            binding!!.fabCustomGallery.startAnimation(fabOpen)
            binding!!.fabCustomGallery.show()
            binding!!.fabCamera.show()
            binding!!.fabGallery.show()
            this.isFABsExpanded = true
        }
    }

    /**
     * Hides all fabs
     */
    private fun hideFABs() {
        removeAnchorFromFAB(binding!!.fabPlus)
        binding!!.fabPlus.hide()
        removeAnchorFromFAB(binding!!.fabCamera)
        binding!!.fabCamera.hide()
        removeAnchorFromFAB(binding!!.fabGallery)
        binding!!.fabGallery.hide()
        removeAnchorFromFAB(binding!!.fabCustomGallery)
        binding!!.fabCustomGallery.hide()
    }

    /**
     * Collapses camera and gallery FABs, turn back plus FAB
     *
     * @param isFABsExpanded
     */
    private fun collapseFABs(isFABsExpanded: Boolean) {
        if (isFABsExpanded) {
            binding!!.fabPlus.startAnimation(rotateBackward)
            binding!!.fabCamera.startAnimation(fabClose)
            binding!!.fabGallery.startAnimation(fabClose)
            binding!!.fabCustomGallery.startAnimation(fabClose)
            binding!!.fabCustomGallery.hide()
            binding!!.fabCamera.hide()
            binding!!.fabGallery.hide()
            this.isFABsExpanded = false
        }
    }

    override fun displayLoginSkippedWarning() {
        if (applicationKvStore!!.loginSkipped) {
            // prompt the user to login
            AlertDialog
                .Builder(requireContext())
                .setMessage(fr.free.nrw.commons.R.string.login_alert_message)
                .setCancelable(false)
                .setNegativeButton(fr.free.nrw.commons.R.string.cancel) { dialog, which -> }
                .setPositiveButton(fr.free.nrw.commons.R.string.login) { dialog, which ->
                    // logout of the app
                    val logoutListener =
                        CommonsApplication.BaseLogoutListener(
                            requireActivity(),
                        )
                    val app =
                        requireActivity().application as CommonsApplication
                    app.clearApplicationData(requireContext(), logoutListener)
                }.show()
        }
    }

    private fun handleLocationUpdate(
        latLng: LatLng,
        locationChangeType: LocationChangeType,
    ) {
        lastKnownLocation = latLng
        NearbyController.currentLocation = lastKnownLocation
        presenter!!.updateMapAndList(locationChangeType)

        updateUserLocationOverlays(GeoPoint(latLng.latitude, latLng.longitude), true)
    }

    override fun onLocationChangedSignificantly(latLng: LatLng) {
        Timber.d("Location significantly changed")
        if (latLng != null) {
            handleLocationUpdate(latLng, LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED)
        }
    }

    override fun onLocationChangedSlightly(latLng: LatLng) {
        Timber.d("Location slightly changed")
        if (latLng != null) { // If the map has never ever shown the current location, lets do it know
            handleLocationUpdate(latLng, LocationChangeType.LOCATION_SLIGHTLY_CHANGED)
        }
    }

    override fun onLocationChangedMedium(latLng: LatLng) {
        Timber.d("Location changed medium")
        if (latLng != null) { // If the map has never ever shown the current location, lets do it know
            handleLocationUpdate(latLng, LocationChangeType.LOCATION_SIGNIFICANTLY_CHANGED)
        }
    }

    fun backButtonClicked(): Boolean {
        if (::mediaDetails.isInitialized && mediaDetails.isVisible) {
            removeFragment(mediaDetails)

            binding?.coordinatorLayout?.visibility = View.VISIBLE
            binding?.map?.setMultiTouchControls(true)
            binding?.map?.isClickable = true

            val transaction = childFragmentManager.beginTransaction()
            val fragmentContainer = childFragmentManager.findFragmentById(R.id.coordinator_layout)

            if (fragmentContainer != null) {
                transaction.show(fragmentContainer)
            }

            transaction.commit()
            childFragmentManager.executePendingTransactions()

            (activity as? MainActivity)?.showTabs()
            (activity as? MainActivity)?.supportActionBar?.setDisplayHomeAsUpEnabled(false)
            return true
        } else {
            (activity as? MainActivity)?.setSelectedItemId(NavTab.NEARBY.code())
        }

        return presenter?.backButtonClicked() ?: false
    }

    override fun onLocationPermissionDenied(toastMessage: String) = Unit

    override fun onLocationPermissionGranted() = Unit

    /**
     * onLogoutComplete is called after shared preferences and data stored in local database are
     * cleared.
     */
    override fun setFABPlusAction(onClickListener: View.OnClickListener) {
        binding!!.fabPlus.setOnClickListener(onClickListener)
    }

    override fun setFABRecenterAction(onClickListener: View.OnClickListener) {
        binding!!.fabRecenter.setOnClickListener(onClickListener)
    }

    /**
     * The [NearbyParentFragmentPresenter.lockUnlockNearby] disables enables FAB recenter.
     * This lets us [addPhotoMarkerIfDepictsMode] pre-populating before place markers
     * if nearby places found are null and place markers are not rendered
     */
    override fun disableFABRecenter() {
        binding!!.fabRecenter.isEnabled = false
        addPhotoMarkerIfDepictsMode()
    }

    override fun enableFABRecenter() {
        binding!!.fabRecenter.isEnabled = true
    }

    /**
     * Adds a marker for the user's current position. Adds a circle which uses the accuracy * 2, to
     * draw a circle which represents the user's position with an accuracy of 95%.
     *
     *
     * Should be called only on creation of Map, there is other method to update markers location
     * with users move.
     *
     * @param currentLatLng current location
     */
    override fun addCurrentLocationMarker(currentLatLng: LatLng?) {
        if (null != currentLatLng &&
            !isPermissionDenied &&
            locationManager!!.isGPSProviderEnabled()
        ) {
            get().submit {
                Timber.d("Adds current location marker")
                recenterMarkerToPosition(
                    GeoPoint(currentLatLng.latitude, currentLatLng.longitude),
                )
            }
        } else {
            Timber.d("not adding current location marker..current location is null")
        }
    }

    override fun filterOutAllMarkers() {
        clearAllMarkers()
    }

    /**
     * Filters markers based on selectedLabels and chips
     *
     * @param selectedLabels       label list that user clicked
     * @param filterForPlaceState  true if we filter places for place state
     * @param filterForAllNoneType true if we filter places with all none button
     */
    override fun filterMarkersByLabels(
        selectedLabels: List<Label>?,
        filterForPlaceState: Boolean,
        filterForAllNoneType: Boolean,
    ) {
        val displayExists = false
        val displayNeedsPhoto = false
        val displayWlm = false
        // When selectedLabels is empty, show all places
        val onlyNeedsPhoto = isOnlyNeedsPhoto()
        if (selectedLabels == null || selectedLabels.size == 0) {
            replaceMarkerOverlays(placesToShow(NearbyController.markerLabelList, onlyNeedsPhoto))
            return
        }
        val placeGroupsToShow = ArrayList<MarkerPlaceGroup>()
        for (markerPlaceGroup in NearbyController.markerLabelList) {
            val place = markerPlaceGroup.place
            // When label filter is engaged
            // then compare it against place's label
            val isHiddenMonument = !displayWlm && place.isMonument
            if (!matchesSelectedLabels(markerPlaceGroup, selectedLabels) || isHiddenMonument) {
                continue
            }

            var shouldUpdateMarker = false

            if (displayWlm && place.isMonument) {
                shouldUpdateMarker = true
            } else if (displayExists && displayNeedsPhoto) {
                // Exists and needs photo
                if (place.exists && place.pic.trim { it <= ' ' }.isEmpty()) {
                    shouldUpdateMarker = true
                }
            } else if (displayExists) {
                // Exists and all included needs and doesn't needs photo
                if (place.exists) {
                    shouldUpdateMarker = true
                }
            } else if (displayNeedsPhoto) {
                // All and only needs photo
                if (place.pic.trim { it <= ' ' }.isEmpty()) {
                    shouldUpdateMarker = true
                }
            } else {
                // all
                shouldUpdateMarker = true
            }

            if (shouldUpdateMarker) {
                placeGroupsToShow.add(
                    MarkerPlaceGroup(markerPlaceGroup.isBookmarked, place),
                )
            }
        }
        replaceMarkerOverlays(placesToShow(placeGroupsToShow, onlyNeedsPhoto))
    }

    override fun getCameraTarget(): LatLng? = if (binding!!.map == null) null else mapFocus

    /**
     * Highlights nearest place when user clicks on home nearby banner
     *
     * @param nearestPlace nearest place, which has to be highlighted
     */
    private fun highlightNearestPlace(nearestPlace: Place) {
        binding!!.bottomSheetDetails.icon.visibility = View.VISIBLE
        passInfoToSheet(nearestPlace)
        hideBottomSheet()
        bottomSheetDetailsBehavior!!.state = BottomSheetBehavior.STATE_COLLAPSED
    }

    /**
     * Returns drawable of marker icon for given place
     *
     * @param place        where marker is to be added
     * @param isBookmarked true if place is bookmarked
     * @return returns the drawable of marker according to the place information
     */
    @DrawableRes
    private fun getIconFor(
        place: Place,
        isBookmarked: Boolean,
    ): Int {
        if (nearestPlace != null && place.name == nearestPlace!!.name) {
            // Highlight nearest place only when user clicks on the home nearby banner
            // highlightNearestPlace(place);
            return (
                if (isBookmarked) {
                    R.drawable.ic_custom_map_marker_purple_bookmarked
                } else {
                    R.drawable.ic_custom_map_marker_purple
                }
            )
        }

        val hasPicture = !place.pic.trim { it <= ' ' }.isEmpty()
        if (place.isMonument) {
            // Monuments keep their own marker, in green once they have a picture like other places
            return (
                if (hasPicture) {
                    R.drawable.ic_custom_map_marker_monuments_photo
                } else {
                    R.drawable.ic_custom_map_marker_monuments
                }
            )
        }
        if (hasPicture) {
            return (
                if (isBookmarked) {
                    R.drawable.ic_custom_map_marker_green_bookmarked
                } else {
                    R.drawable.ic_custom_map_marker_green
                }
            )
        }
        if (!place.exists) {
            // Means that the topic of the Wikidata item does not exist in the real world anymore,
            // for instance it is a past event, or a place that was destroyed
            return (R.drawable.ic_clear_black_24dp)
        }
        if (place.name.isEmpty()) {
            return (
                if (isBookmarked) {
                    R.drawable.ic_custom_map_marker_grey_bookmarked
                } else {
                    R.drawable.ic_custom_map_marker_grey
                }
            )
        }
        return (
            if (isBookmarked) {
                R.drawable.ic_custom_map_marker_red_bookmarked
            } else {
                R.drawable.ic_custom_map_marker_red
            }
        )
    }

    /**
     * Gets the specified Drawable object. This is a wrapper method for ContextCompat.getDrawable().
     * This method caches results from previous calls for faster retrieval.
     *
     * @param context The context to use to get the Drawable
     * @param id The integer that describes the Drawable resource
     * @return The Drawable object
     */
    private fun getDrawable(
        context: Context?,
        id: Int?,
    ): Drawable? {
        if (drawableCache == null || context == null || id == null) {
            return null
        }

        val key = Pair(context, id)
        if (!drawableCache!!.containsKey(key)) {
            val drawable = ContextCompat.getDrawable(context, id)

            if (drawable != null) {
                drawableCache!![key] = drawable
            } else {
                return null
            }
        }

        return drawableCache!![key]
    }

    fun convertToMarker(
        place: Place,
        isBookMarked: Boolean,
    ): Marker {
        val icon = getDrawable(requireContext(), getIconFor(place, isBookMarked))
        val point = GeoPoint(place.location.latitude, place.location.longitude)
        val marker = Marker(binding!!.map)
        marker.position = point
        marker.icon = icon
        if (place.name != "") {
            marker.title = place.name
            marker.snippet =
                if (containsParentheses(place.longDescription)) {
                    getTextBetweenParentheses(
                        place.longDescription,
                    )
                } else {
                    place.longDescription
                }
        }
        marker.textLabelFontSize = MARKER_LABEL_FONT_SIZE
        // anchorV is 21.707/28.0 as icon height is 28dp while the pin base is at 21.707dp from top
        marker.setAnchor(Marker.ANCHOR_CENTER, MARKER_ANCHOR_V)
        marker.setOnMarkerClickListener { marker1: Marker, mapView: MapView? ->
            if (clickedMarker != null) {
                clickedMarker!!.closeInfoWindow()
            }
            clickedMarker = marker1
            if (!isNetworkErrorOccurred) {
                binding!!.bottomSheetDetails.dataCircularProgress.visibility =
                    View.VISIBLE
                binding!!.bottomSheetDetails.icon.visibility = View.GONE
                binding!!.bottomSheetDetails.wikiDataLl.visibility = View.GONE
                if (place.name == "") {
                    getPlaceData(place, marker1, isBookMarked)
                } else {
                    marker.showInfoWindow()
                    binding!!.bottomSheetDetails.dataCircularProgress.visibility =
                        View.GONE
                    binding!!.bottomSheetDetails.icon.visibility = View.VISIBLE
                    binding!!.bottomSheetDetails.wikiDataLl.visibility = View.VISIBLE
                    passInfoToSheet(place)
                    hideBottomSheet()
                }
                bottomSheetDetailsBehavior!!.setState(BottomSheetBehavior.STATE_COLLAPSED)
            } else {
                marker.showInfoWindow()
            }
            true
        }
        return marker
    }

    /**
     * Returns a rendering priority for a marker derived from [getIconFor], where a higher value
     * means the marker is drawn on top (OSMDroid renders overlays last-in = on top).
     * All place-type logic stays in [getIconFor]; this method only maps icon → priority.
     *
     *  5 – Purple  : nearest / highlighted place
     *  4 – Red     : exists, needs a photo  ← must always be above green
     *  3 – Monument: WLM monument markers that need a photo
     *  2 – Green   : already has a photo, including WLM monuments
     *  1 – Grey    : loading (no name yet)
     *  0 – Clear   : does not exist in the real world
     */
    private fun getMarkerPriority(
        place: Place,
        isBookmarked: Boolean,
    ): Int =
        when (getIconFor(place, isBookmarked)) {
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_purple,
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_purple_bookmarked,
            -> MARKER_PRIORITY_PURPLE
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_red,
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_red_bookmarked,
            -> MARKER_PRIORITY_RED
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_monuments -> MARKER_PRIORITY_MONUMENT
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_green,
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_green_bookmarked,
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_monuments_photo,
            -> MARKER_PRIORITY_GREEN
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_grey,
            fr.free.nrw.commons.R.drawable.ic_custom_map_marker_grey_bookmarked,
            -> MARKER_PRIORITY_GREY
            else -> 0 // ic_clear_black_24dp – place does not exist in the real world
        }

    /**
     * Adds multiple markers representing places to the map and handles item gestures.
     * Markers are sorted by priority before being added so that higher-priority pins
     * (e.g. red "needs photo" pins) are always rendered on top of lower-priority ones
     * (e.g. green "has photo" pins) in the OSMDroid overlay list.
     *
     * @param markerPlaceGroups The list of marker place groups containing the places and
     * their bookmarked status
     */
    override fun replaceMarkerOverlays(markerPlaceGroups: List<MarkerPlaceGroup>) {
        // Reverse the list first to make it farthest-first (since it comes nearest-first).
        // Then sort by priority (stable sort). This ensures that within the same priority,
        // farthest markers are added first (drawn bottom) and nearest are added last (drawn top).
        val sortedGroups = markerPlaceGroups.reversed().sortedBy { getMarkerPriority(it.place, it.isBookmarked) }
        val newMarkers =
            sortedGroups.map { group ->
                convertToMarker(group.place, group.isBookmarked)
            }
        clearAllMarkers()
        binding!!.map.overlays.addAll(newMarkers)
    }

    override fun recenterMap(currentLatLng: LatLng?) {
        // if user has denied permission twice, then show dialog
        if (isPermissionDenied) {
            if (locationPermissionsHelper!!.checkLocationPermission(requireActivity())) {
                // this will run when user has given permission by opening app's settings
                isPermissionDenied = false
                locationPermissionGranted()
                return
            } else {
                askForLocationPermission()
            }
        } else {
            if (!locationPermissionsHelper!!.checkLocationPermission(requireActivity())) {
                askForLocationPermission()
            } else {
                locationPermissionGranted()
            }
        }
        if (currentLatLng == null) {
            recenterToUserLocation = true
        }
    }

    override fun openLocationSettings() {
        // This method opens the location settings of the device along with a followup toast.
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        val packageManager = requireActivity().packageManager

        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
            Toast
                .makeText(
                    context,
                    fr.free.nrw.commons.R.string.recommend_high_accuracy_mode,
                    Toast.LENGTH_LONG,
                ).show()
        } else {
            Toast
                .makeText(
                    context,
                    fr.free.nrw.commons.R.string.cannot_open_location_settings,
                    Toast.LENGTH_LONG,
                ).show()
        }
    }

    override fun hideBottomSheet() {
        bottomSheetListBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
    }

    override fun hideBottomDetailsSheet() {
        bottomSheetDetailsBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
    }

    /**
     * If nearby details bottom sheet state is collapsed: show fab plus If nearby details bottom
     * sheet state is expanded: show fab plus If nearby details bottom sheet state is hidden: hide
     * all fabs
     *
     * @param bottomSheetState see bottom sheet states
     */
    fun prepareViewsForSheetPosition(bottomSheetState: Int) {
        when (bottomSheetState) {
            (BottomSheetBehavior.STATE_COLLAPSED) -> {
                collapseFABs(isFABsExpanded)
                if (!binding!!.fabPlus.isShown && !isDepictsPickerMode) {
                    showFABs()
                }
            }

            (BottomSheetBehavior.STATE_HIDDEN) -> {
                binding!!.transparentView.isClickable = false
                binding!!.transparentView.setAlpha(0F)
                collapseFABs(isFABsExpanded)
                hideFABs()
            }
        }
    }

    /**
     * Same bottom sheet carries information for all nearby places, so we need to pass information
     * (title, description, distance and links) to view on nearby marker click
     *
     * @param place Place of clicked nearby marker
     */
    private fun passInfoToSheet(place: Place) {
        selectedPlace = place
        dataList = ArrayList()
        (dataList as ArrayList<BottomSheetItem>).add(
            BottomSheetItem(
                R.drawable.ic_round_star_border_24px,
                resources.getString(fr.free.nrw.commons.R.string.nearby_bookmark),
            ),
        )
        (dataList as ArrayList<BottomSheetItem>).add(
            BottomSheetItem(
                R.drawable.ic_directions_black_24dp,
                resources.getString(fr.free.nrw.commons.R.string.nearby_directions),
            ),
        )
        if (place.hasWikidataLink()) {
            (dataList as ArrayList<BottomSheetItem>).add(
                BottomSheetItem(
                    R.drawable.ic_wikidata_logo_24dp,
                    resources.getString(fr.free.nrw.commons.R.string.nearby_wikidata),
                ),
            )
        }
        (dataList as ArrayList<BottomSheetItem>).add(
            BottomSheetItem(
                R.drawable.ic_feedback_black_24dp,
                resources.getString(fr.free.nrw.commons.R.string.nearby_report_problem_short),
            ),
        )
        if (place.hasWikipediaLink()) {
            (dataList as ArrayList<BottomSheetItem>).add(
                BottomSheetItem(
                    R.drawable.ic_wikipedia_logo_24dp,
                    resources.getString(fr.free.nrw.commons.R.string.nearby_wikipedia),
                ),
            )
        }
        if (selectedPlace!!.hasCommonsLink()) {
            (dataList as ArrayList<BottomSheetItem>).add(
                BottomSheetItem(
                    R.drawable.ic_commons_icon_vector,
                    resources.getString(fr.free.nrw.commons.R.string.nearby_commons),
                ),
            )
        }

        if (isDepictsPickerMode) {
            // Hide the existing actions recyclerview and show the confirm button
            binding!!.bottomSheetDetails.bottomSheetRecyclerView.visibility = View.GONE
            binding!!.bottomSheetDetails.depictionsMapConfirm.visibility = View.VISIBLE
            // increase the peek height to make the confirm button visible
            bottomSheetDetailsBehavior!!.peekHeight =
                (
                    (resources.getDimension(R.dimen.overflow_button_dimen)) +
                        (resources.getDimension(R.dimen.big_height))
                ).toInt()
            binding!!.bottomSheetDetails.depictionsMapConfirm.setOnClickListener {
                val intent = Intent()
                intent.putExtra(PICKER_RESULT_PLACE, selectedPlace)
                requireActivity().setResult(android.app.Activity.RESULT_OK, intent)
                requireActivity().finish()
            }
        } else {
            val spanCount = spanCount
            gridLayoutManager = GridLayoutManager(this.context, spanCount)
            binding!!.bottomSheetDetails.bottomSheetRecyclerView.layoutManager = gridLayoutManager
            bottomSheetAdapter =
                BottomSheetAdapter(
                    this.context,
                    dataList as ArrayList<BottomSheetItem>,
                )
            bottomSheetAdapter!!.setClickListener(this)
            binding!!.bottomSheetDetails.bottomSheetRecyclerView.adapter = bottomSheetAdapter
            updateBookmarkButtonImage(selectedPlace!!)
        }

        selectedPlace?.pic?.substringAfterLast("/")?.takeIf { it.isNotEmpty() }?.let { imageName ->
            Glide
                .with(binding!!.bottomSheetDetails.icon.context)
                .clear(binding!!.bottomSheetDetails.icon)

            val loadingDrawable =
                ContextCompat.getDrawable(
                    binding!!.bottomSheetDetails.icon.context,
                    R.drawable.loading_icon,
                )
            val animation =
                AnimationUtils.loadAnimation(
                    binding!!.bottomSheetDetails.icon.context,
                    R.anim.rotate,
                )

            Glide
                .with(binding!!.bottomSheetDetails.icon.context)
                .load("https://commons.wikimedia.org/wiki/Special:Redirect/file/$imageName?width=25")
                .placeholder(loadingDrawable)
                .error(selectedPlace!!.label.icon)
                .listener(
                    object : RequestListener<Drawable> {
                        override fun onLoadFailed(
                            e: GlideException?,
                            model: Any?,
                            target: Target<Drawable>,
                            isFirstResource: Boolean,
                        ): Boolean {
                            binding!!.bottomSheetDetails.icon.clearAnimation()
                            return false
                        }

                        override fun onResourceReady(
                            resource: Drawable,
                            model: Any,
                            target: Target<Drawable>?,
                            dataSource: com.bumptech.glide.load.DataSource,
                            isFirstResource: Boolean,
                        ): Boolean {
                            binding!!.bottomSheetDetails.icon.clearAnimation()
                            return false
                        }
                    },
                ).into(binding!!.bottomSheetDetails.icon)

            if (binding!!.bottomSheetDetails.icon.drawable != null &&
                binding!!
                    .bottomSheetDetails.icon.drawable.constantState == loadingDrawable?.constantState
            ) {
                binding!!.bottomSheetDetails.icon.startAnimation(animation)
            } else {
                binding!!.bottomSheetDetails.icon.clearAnimation()
            }

            binding!!.bottomSheetDetails.icon.setOnClickListener {
                handleMediaClick(imageName)
            }
        } ?: run {
            binding!!.bottomSheetDetails.icon.setImageResource(selectedPlace!!.label.icon)
        }

        binding!!.bottomSheetDetails.title.text = selectedPlace!!.name
        binding!!.bottomSheetDetails.category.text = selectedPlace!!.distance
        // Remove label since it is double information
        var descriptionText =
            selectedPlace!!
                .longDescription
                .replace(selectedPlace!!.getName() + " (", "")
        descriptionText = (
            if (descriptionText == selectedPlace!!.longDescription) {
                descriptionText
            } else {
                descriptionText.replaceFirst(".$".toRegex(), "")
            }
        )
        // Set the short description after we remove place name from long description
        binding!!.bottomSheetDetails.description.text = descriptionText

        binding!!.fabCamera.setOnClickListener { view ->
            if (binding!!.fabCamera.isShown) {
                Timber.d("Camera button tapped. Place: %s", selectedPlace.toString())
                storeSharedPrefs(selectedPlace!!)
                activity?.let {
                    cameraCoordinator.initiateCameraPick(
                        it,
                        inAppCameraLocationPermissionLauncher,
                        cameraPickLauncherForResult,
                    )
                }
            }
        }

        binding!!.fabGallery.setOnClickListener { view ->
            if (binding!!.fabGallery.isShown) {
                Timber.d("Gallery button tapped. Place: %s", selectedPlace.toString())
                storeSharedPrefs(selectedPlace!!)
                activity?.let {
                    contributionImagePicker.initiateGalleryPick(
                        it,
                        galleryPickLauncherForResult,
                        false,
                    )
                }
            }
        }

        binding!!.fabCustomGallery.setOnClickListener { view ->
            if (binding!!.fabCustomGallery.isShown) {
                Timber.d("Gallery button tapped. Place: %s", selectedPlace.toString())
                storeSharedPrefs(selectedPlace!!)
                activity?.let {
                    // Pass singleSelection = true for Nearby flow
                    contributionImagePicker.initiateCustomGalleryPickWithPermission(
                        it,
                        customSelectorLauncherForResult,
                        singleSelection = true,
                    )
                }
            }
        }
    }

    private fun handleMediaClick(imageName: String) {
        val decodedImageName = URLDecoder.decode(imageName, StandardCharsets.UTF_8.toString())

        mediaClient
            .getMedia("File:$decodedImageName")
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ mediaResponse ->
                if (mediaResponse != null) {
                    // Create a Media object from the response
                    media =
                        Media(
                            pageId = mediaResponse.pageId ?: UUID.randomUUID().toString(),
                            thumbUrl = mediaResponse.thumbUrl,
                            imageUrl = mediaResponse.imageUrl,
                            filename = mediaResponse.filename,
                            fallbackDescription = mediaResponse.fallbackDescription,
                            dateUploaded = mediaResponse.dateUploaded,
                            license = mediaResponse.license,
                            licenseUrl = mediaResponse.licenseUrl,
                            author = mediaResponse.author,
                            user = mediaResponse.user,
                            categories = mediaResponse.categories,
                            coordinates = mediaResponse.coordinates,
                            captions = mediaResponse.captions ?: emptyMap(),
                            descriptions = mediaResponse.descriptions ?: emptyMap(),
                            depictionIds = mediaResponse.depictionIds ?: emptyList(),
                            categoriesHiddenStatus = mediaResponse.categoriesHiddenStatus ?: emptyMap(),
                            mimeType = mediaResponse.mimeType,
                            mediaType = mediaResponse.mediaType,
                        )
                    // Remove existing fragment before showing new details
                    if (::mediaDetails.isInitialized && mediaDetails.isAdded) {
                        removeFragment(mediaDetails)
                    }
                    showMediaDetails()
                } else {
                    Timber.e("Fetched media is null for image: $decodedImageName")
                }
            }, { throwable ->
                Timber.e(throwable, "Error fetching media for image: $decodedImageName")
            })
    }

    private fun showMediaDetails() {
        binding?.map?.setMultiTouchControls(false)
        binding?.map?.isClickable = false

        mediaDetails = MediaDetailPagerFragment.newInstance(false, true)

        val transaction = childFragmentManager.beginTransaction()

        val fragmentContainer = childFragmentManager.findFragmentById(R.id.coordinator_layout)
        if (fragmentContainer != null) {
            transaction.hide(fragmentContainer)
        }

        // Replace instead of add to ensure new fragment is used
        transaction.replace(R.id.coordinator_layout, mediaDetails, "MediaDetailFragmentTag")
        transaction.addToBackStack("Nearby_Parent_Fragment_Tag").commit()
        childFragmentManager.executePendingTransactions()

        (activity as? MainActivity)?.supportActionBar?.setDisplayHomeAsUpEnabled(true)

        if (mediaDetails.isAdded) {
            mediaDetails.showImage(0)
        } else {
            Timber.e("Error: MediaDetailPagerFragment is NOT added")
        }
    }

    override fun getMediaAtPosition(i: Int): Media? = media

    override fun getTotalMediaCount(): Int = 2

    override fun getContributionStateAt(position: Int): Int? = null

    override fun refreshNominatedMedia(index: Int) {
        if (this::mediaDetails.isInitialized && !binding?.map?.isClickable!! == true) {
            removeFragment(mediaDetails)
            showMediaDetails()
        }
    }

    private fun removeFragment(fragment: Fragment) {
        childFragmentManager
            .beginTransaction()
            .remove(fragment)
            .commit()
        childFragmentManager.executePendingTransactions()
    }

    private fun storeSharedPrefs(selectedPlace: Place) {
        applicationKvStore!!.putJson<Place>(WikidataConstants.PLACE_OBJECT, selectedPlace)
        uploadCoordinator.isInternalUploadInProgress = true
        val place =
            applicationKvStore!!.getJson<Place>(WikidataConstants.PLACE_OBJECT, Place::class.java)

        Timber.d("Stored place object %s", place.toString())
    }

    private fun updateBookmarkButtonImage(place: Place) {
        NearbyUtil.getBookmarkLocationExists(
            bookmarkLocationDao,
            place.getName(),
            scope,
            bottomSheetAdapter!!,
        )
    }

    private fun toggleBookmarkButtonImage() {
        bottomSheetAdapter?.toggleBookmarkIcon()
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        wikidataEditListener!!.authenticationStateListener = this
    }

    override fun onDestroy() {
        super.onDestroy()
        wikidataEditListener!!.authenticationStateListener = null
    }

    override fun onWikidataEditSuccessful() {
        if (presenter != null && locationManager != null) {
            presenter!!.updateMapAndList(LocationChangeType.MAP_UPDATED)
        }
    }

    private fun showErrorMessage(message: String) {
        Timber.e(message)
        showLongToast(requireActivity(), message)
    }

    fun registerUnregisterLocationListener(removeLocationListener: Boolean) {
        try {
            if (removeLocationListener) {
                locationManager!!.unregisterLocationManager()
                locationManager!!.removeLocationListener(this)
                Timber.d("Location service manager unregistered and removed")
            } else {
                locationManager!!.addLocationListener(this)
                locationManager!!.registerLocationManager()
                Timber.d("Location service manager added and registered")
            }
        } catch (e: IllegalArgumentException) {
            Timber.e(e)
            // Broadcasts are tricky, should be catchedonR
        } catch (e: IllegalStateException) {
            Timber.e(e)
        } catch (e: SecurityException) {
            Timber.e(e)
        }
    }

    override fun setUserVisibleHint(isVisibleToUser: Boolean) {
        super.setUserVisibleHint(isVisibleToUser)
        this.isVisibleToUser = isVisibleToUser
        if (isResumed && isVisibleToUser) {
            performMapReadyActions()
        } else {
            if (null != bottomSheetListBehavior) {
                bottomSheetListBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
            }

            if (null != bottomSheetDetailsBehavior) {
                bottomSheetDetailsBehavior!!.state = BottomSheetBehavior.STATE_HIDDEN
            }
        }
    }

    /**
     * Clears all markers from the map and resets certain map overlays and gestures. After clearing
     * markers, it re-adds a scale bar overlay and rotation gesture overlay to the map.
     */
    override fun isOnlyNeedsPhoto(): Boolean =
        NearbyFilterState.getInstance().isNeedPhotoSelected && !isDepictsPickerMode

    override fun showNoPlaces() {
        presenter?.placeDetailsLoader?.loadPlacesDataAyncJob?.cancel()
        NearbyController.markerLabelList.clear()
        replaceMarkerOverlays(emptyList())
        updateListFragment(emptyList())
    }

    override fun clearAllMarkers() {
        binding!!.map.overlayManager.clear()

        var geoPoint = mapCenter
        val lastLatLng = locationManager.getLastLocation()
        if (lastLatLng != null) {
            geoPoint = GeoPoint(lastLatLng.latitude, lastLatLng.longitude)
        }
        updateUserLocationOverlays(geoPoint, false)

        val scaleBarOverlay = ScaleBarOverlay(binding!!.map)
        scaleBarOverlay.setScaleBarOffset(SCALE_BAR_OFFSET_X, SCALE_BAR_OFFSET_Y)
        val barPaint = Paint()
        barPaint.setARGB(
            SCALE_BAR_BACKGROUND_ALPHA,
            SCALE_BAR_BACKGROUND_RED,
            SCALE_BAR_BACKGROUND_GREEN,
            SCALE_BAR_BACKGROUND_BLUE,
        )
        scaleBarOverlay.setBackgroundPaint(barPaint)
        scaleBarOverlay.enableScaleBar()
        binding!!.map.overlays.add(scaleBarOverlay)
        binding!!.map.overlays.add(mapEventsOverlay)
        addPhotoMarkerIfDepictsMode()
        binding!!.map.setMultiTouchControls(true)
        binding!!.map.invalidate()
    }

    /**
     * Recenters the map to the Center and adds a scale disk overlay and a marker at the position.
     *
     * @param geoPoint The GeoPoint representing the new center position of the map.
     */
    private fun recenterMarkerToPosition(geoPoint: GeoPoint?) {
        geoPoint?.let {
            binding?.map?.controller?.setCenter(it)

            updateUserLocationOverlays(it, true)
        }
    }

    /**
     * Updates the user current location overlays (both the location and error overlays) by
     * replacing any existing location overlays with new overlays at the given GeoPoint. If there
     * are no existing location and error overlays, then new overlays are added.
     *
     * @param geoPoint The GeoPoint representing the user's current location.
     * @param invalidate If true, the map overlays will be invalidated after the user
     * location overlays are updated/added. If false, the overlays will not be invalidated.
     */
    private fun updateUserLocationOverlays(
        geoPoint: GeoPoint?,
        invalidate: Boolean,
    ) {
        geoPoint?.let {
            updateUserLocationOverlay(geoPoint)
            updateUserLocationErrorOverlay(geoPoint)
        }

        if (invalidate) {
            binding!!.map.invalidate()
        }
    }

    /**
     * Updates the user location error overlay by either replacing it with or adding a new one.
     *
     * If the user location error overlay is null, the new overlay is added. If the
     * overlay is not null, it is replaced by the new overlay.
     *
     * @param geoPoint The GeoPoint representing the user's location
     */
    private fun updateUserLocationErrorOverlay(geoPoint: GeoPoint) {
        val overlays = binding?.map?.overlays ?: return

        // Multiply accuracy by 2 to get 95% confidence interval
        val accuracy = getCurrentLocationAccuracy() * 2
        val overlay =
            createCurrentLocationErrorOverlay(
                this.context,
                geoPoint,
                (accuracy).toInt(),
                UnitOfMeasure.meter,
            )

        val index = overlays.indexOf(userLocationErrorOverlay)

        if (userLocationErrorOverlay == null || index == -1) {
            overlays.add(overlay)
        } else {
            overlays[index] = overlay
        }

        userLocationErrorOverlay = overlay
    }

    /**
     * Updates the user location overlay by either replacing it with or adding a new one.
     *
     * If the user location overlay is null, the new overlay is added. If the
     * overlay is not null, it is replaced by the new overlay.
     *
     * @param geoPoint The GeoPoint representing the user's location
     */
    private fun updateUserLocationOverlay(geoPoint: GeoPoint) {
        val overlays = binding?.map?.overlays ?: return

        val overlay = createCurrentLocationOverlay(geoPoint)

        val index = overlays.indexOf(userLocationOverlay)

        if (userLocationOverlay == null || index == -1) {
            overlays.add(overlay)
        } else {
            overlays[index] = overlay
        }

        userLocationOverlay = overlay
    }

    /**
     * @return The accuracy of the current location with a confidence at the 68th percentile.
     * Units are in meters. Returning 0 may indicate failure.
     */
    private fun getCurrentLocationAccuracy(): Float {
        var accuracy = 0f
        val lastLocation = locationManager.getLastLocation()
        if (lastLocation != null) {
            accuracy = lastLocation.accuracy
        }

        return accuracy
    }

    /**
     * Creates the current location overlay
     *
     * @param geoPoint The GeoPoint where the current location overlay will be placed.
     *
     * @return The current location overlay as a Marker
     */
    private fun createCurrentLocationOverlay(geoPoint: GeoPoint): Marker {
        val currentLocationOverlay =
            Marker(
                binding!!.map,
            )
        currentLocationOverlay.position = geoPoint
        currentLocationOverlay.icon =
            getDrawable(
                this.requireContext(),
                fr.free.nrw.commons.R.drawable.current_location_marker,
            )
        currentLocationOverlay.title = "Your Location"
        currentLocationOverlay.textLabelFontSize = CURRENT_LOCATION_LABEL_FONT_SIZE
        currentLocationOverlay.setAnchor(CURRENT_LOCATION_ANCHOR, CURRENT_LOCATION_ANCHOR)

        return currentLocationOverlay
    }

    /**
     * Creates the location error overlay to show the user how accurate the current location
     * overlay is. The edge of the disk is the 95% confidence interval.
     *
     * @param context The Android context
     * @param point The user's location as a GeoPoint
     * @param value The radius of the disk
     * @param unitOfMeasure The unit of measurement of the value/disk radius.
     *
     * @return The location error overlay as a ScaleDiskOverlay.
     */
    private fun createCurrentLocationErrorOverlay(
        context: Context?,
        point: GeoPoint,
        value: Int,
        unitOfMeasure: UnitOfMeasure,
    ): ScaleDiskOverlay {
        val scaleDisk = ScaleDiskOverlay(context, point, value, unitOfMeasure)

        scaleDisk.setCirclePaint2(
            Paint().apply {
                color = Color.rgb(LOCATION_CIRCLE_GRAY, LOCATION_CIRCLE_GRAY, LOCATION_CIRCLE_GRAY)
                style = Paint.Style.STROKE
                strokeWidth = 2f
            },
        )

        scaleDisk.setCirclePaint1(
            Paint().apply {
                color =
                    Color.argb(
                        LOCATION_CIRCLE_FILL_ALPHA,
                        LOCATION_CIRCLE_GRAY,
                        LOCATION_CIRCLE_GRAY,
                        LOCATION_CIRCLE_GRAY,
                    )
                style = Paint.Style.FILL_AND_STROKE
            },
        )

        return scaleDisk
    }

    private fun moveCameraToPosition(geoPoint: GeoPoint) {
        binding!!.map.controller.animateTo(geoPoint)
    }

    /**
     * Moves the camera of the map view to the specified GeoPoint at specified zoom level and speed
     * using an animation.
     *
     * @param geoPoint The GeoPoint representing the new camera position for the map.
     * @param zoom     Zoom level of the map camera
     * @param speed    Speed of animation
     */
    private fun moveCameraToPosition(
        geoPoint: GeoPoint,
        zoom: Double,
        speed: Long,
    ) {
        binding!!.map.controller.animateTo(geoPoint, zoom, speed)
    }

    override fun onBottomSheetItemClick(
        view: View?,
        position: Int,
    ) {
        val item = dataList?.get(position) ?: return // Null check for dataList
        when (item.imageResourceId) {
            R.drawable.ic_round_star_border_24px -> {
                presenter?.toggleBookmarkedStatus(selectedPlace, scope)
                toggleBookmarkButtonImage()
            }

            R.drawable.ic_round_star_filled_24px -> {
                presenter?.toggleBookmarkedStatus(selectedPlace, scope)
                toggleBookmarkButtonImage()
                selectedPlace?.let { updateBookmarkButtonImage(it) }
            }

            R.drawable.ic_directions_black_24dp -> {
                selectedPlace?.let {
                    handleGeoCoordinates(requireContext(), it.getLocation())
                    binding?.map?.zoomLevelDouble ?: 0.0
                }
            }

            R.drawable.ic_wikidata_logo_24dp -> {
                selectedPlace?.siteLinks?.wikidataLink?.let {
                    handleWebUrl(requireContext(), it)
                }
            }

            R.drawable.ic_feedback_black_24dp -> {
                selectedPlace?.let {
                    val intent =
                        Intent(this.context, WikidataFeedback::class.java).apply {
                            putExtra("lat", it.location.latitude)
                            putExtra("lng", it.location.longitude)
                            putExtra("place", it.name)
                            putExtra("qid", it.wikiDataEntityId)
                        }
                    startActivity(intent)
                }
            }

            R.drawable.ic_wikipedia_logo_24dp -> {
                selectedPlace?.siteLinks?.wikipediaLink?.let {
                    handleWebUrl(requireContext(), it)
                }
            }

            R.drawable.ic_commons_icon_vector -> {
                selectedPlace?.siteLinks?.commonsLink?.let {
                    handleWebUrl(requireContext(), it)
                }
            }

            else -> Unit
        }
    }

    override fun onBottomSheetItemLongClick(
        view: View?,
        position: Int,
    ) {
        val item = dataList!![position]
        val message =
            when (item.imageResourceId) {
                R.drawable.ic_round_star_border_24px -> getString(fr.free.nrw.commons.R.string.menu_bookmark)
                R.drawable.ic_round_star_filled_24px -> getString(fr.free.nrw.commons.R.string.menu_bookmark)
                R.drawable.ic_directions_black_24dp -> getString(fr.free.nrw.commons.R.string.nearby_directions)
                R.drawable.ic_wikidata_logo_24dp -> getString(fr.free.nrw.commons.R.string.nearby_wikidata)
                R.drawable.ic_feedback_black_24dp -> getString(fr.free.nrw.commons.R.string.nearby_report_problem)
                R.drawable.ic_wikipedia_logo_24dp -> getString(fr.free.nrw.commons.R.string.nearby_wikipedia)
                R.drawable.ic_commons_icon_vector -> getString(fr.free.nrw.commons.R.string.nearby_commons)
                else -> "Long click"
            }
        Toast.makeText(this.context, message, Toast.LENGTH_SHORT).show()
    }

    interface NearbyParentFragmentInstanceReadyCallback {
        fun onReady()
    }

    fun setNearbyParentFragmentInstanceReadyCallback(
        nearbyParentFragmentInstanceReadyCallback: NearbyParentFragmentInstanceReadyCallback?,
    ) {
        this.nearbyParentFragmentInstanceReadyCallback = nearbyParentFragmentInstanceReadyCallback
    }

    private fun applyNearbyFabLayout() {
        val res = resources
        val spacer1Px = res.getDimensionPixelSize(R.dimen.nearby_fab_spacer1_height)
        val spacer2Px = res.getDimensionPixelSize(R.dimen.nearby_fab_spacer2_height)
        val spacer3Px = res.getDimensionPixelSize(R.dimen.nearby_fab_spacer3_height)
        val spacingPx = res.getDimensionPixelSize(R.dimen.nearby_fab_spread_spacing)
        val marginPx = res.getDimensionPixelSize(R.dimen.nearby_fab_container_margin)
        val alignStart = res.getBoolean(R.bool.nearby_fab_container_align_start)

        binding!!.emptyView1.layoutParams.height = spacer1Px
        binding!!.emptyView1.requestLayout()
        binding!!.emptyView.layoutParams.height = spacer2Px
        binding!!.emptyView.requestLayout()
        binding!!.emptyView2.layoutParams.height = spacer3Px
        binding!!.emptyView2.requestLayout()

        binding!!.fabContainer.updateLayoutParams<RelativeLayout.LayoutParams> {
            if (alignStart) {
                addRule(RelativeLayout.ALIGN_PARENT_START)
                removeRule(RelativeLayout.ALIGN_PARENT_END)
                marginStart = marginPx
                marginEnd = 0
            } else {
                addRule(RelativeLayout.ALIGN_PARENT_END)
                removeRule(RelativeLayout.ALIGN_PARENT_START)
                marginStart = 0
                marginEnd = marginPx
            }
        }

        if (spacingPx == 0) {
            binding!!.fabCamera.translationX = 0f
            binding!!.fabGallery.translationX = 0f
            binding!!.fabCustomGallery.translationX = 0f
        } else {
            val direction = if (binding!!.root.layoutDirection == View.LAYOUT_DIRECTION_RTL) 1 else -1
            listOf(
                binding!!.fabCustomGallery,
                binding!!.fabGallery,
                binding!!.fabCamera,
            ).forEachIndexed { index, fab ->
                fab.translationX = direction * spacingPx * (index + 1f)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val rlBottomSheetLayoutParams = binding!!.bottomSheetNearby.bottomSheet.layoutParams
        rlBottomSheetLayoutParams.height =
            requireActivity().windowManager.defaultDisplay.height /
                BOTTOM_SHEET_HEIGHT_DIVISOR * BOTTOM_SHEET_HEIGHT_MULTIPLIER
        binding!!.bottomSheetNearby.bottomSheet.layoutParams = rlBottomSheetLayoutParams
        val spanCount = spanCount
        if (gridLayoutManager != null) {
            gridLayoutManager!!.spanCount = spanCount
        }
        applyNearbyFabLayout()
    }

    fun onLearnMoreClicked() {
        val intent = Intent(Intent.ACTION_VIEW)
        intent.setData(Uri.parse(wlmUrl))
        startActivity(intent)
    }

    companion object {
        private const val ZOOM_LEVEL = 15f
        private const val DEFAULT_LATITUDE = 51.50550
        private const val DEFAULT_LONGITUDE = -0.07520
        private const val SCALE_BAR_OFFSET_X = 15
        private const val SCALE_BAR_OFFSET_Y = 25
        private const val SCALE_BAR_BACKGROUND_ALPHA = 200
        private const val SCALE_BAR_BACKGROUND_RED = 255
        private const val SCALE_BAR_BACKGROUND_GREEN = 250
        private const val SCALE_BAR_BACKGROUND_BLUE = 250
        private const val BOUNDING_BOX_BORDER_SIZE_PX = 100
        private const val DEGREES_IN_FULL_CIRCLE = 360.0
        private const val MAP_TILE_SIZE_PX = 256.0
        private const val PORTRAIT_SPAN_COUNT = 3
        private const val LANDSCAPE_SPAN_COUNT = 6
        private const val BOTTOM_SHEET_HEIGHT_DIVISOR = 16
        private const val BOTTOM_SHEET_HEIGHT_MULTIPLIER = 9
        private const val FILTER_LIST_HEIGHT_TO_WIDTH_RATIO = 1.25
        private const val FILTER_LIST_WIDTH_FRACTION = 0.75
        private const val FILTER_SEARCH_DEBOUNCE_MS = 500L
        private const val LOCATION_ACCURACY_METERS = 100f
        private const val FALLBACK_BOUNDS_DELTA_DEGREES = 0.009
        private const val MARKER_LABEL_FONT_SIZE = 40
        private const val MARKER_ANCHOR_V = 0.77525f
        private const val MARKER_PRIORITY_PURPLE = 5
        private const val MARKER_PRIORITY_RED = 4
        private const val MARKER_PRIORITY_MONUMENT = 3
        private const val MARKER_PRIORITY_GREEN = 2
        private const val MARKER_PRIORITY_GREY = 1
        private const val CURRENT_LOCATION_LABEL_FONT_SIZE = 24
        private const val CURRENT_LOCATION_ANCHOR = 0.5f
        private const val LOCATION_CIRCLE_GRAY = 128
        private const val LOCATION_CIRCLE_FILL_ALPHA = 40
        const val ARG_PICKER_MODE = "is_picker_mode"
        const val ARG_PHOTO_LATLNGS = "picker_photo_latlngs"
        const val PICKER_RESULT_PLACE = "map_picked_place"

        /**
         * WLM URL
         */
        const val WLM_URL: String =
            "https://commons.wikimedia.org/wiki/Commons:Mobile_app/Contributing_to_WLM_using_the_app"

        @JvmStatic // This makes it callable as a static method from Java
        fun newInstance(): NearbyParentFragment {
            val fragment = NearbyParentFragment()
            fragment.retainInstance = true
            return fragment
        }

        @JvmStatic
        fun newPickerInstance(photoLatLngs: ArrayList<LatLng>?): NearbyParentFragment {
            val fragment = NearbyParentFragment()
            val args = Bundle()
            args.putBoolean(ARG_PICKER_MODE, true)
            args.putParcelableArrayList(ARG_PHOTO_LATLNGS, photoLatLngs)
            fragment.arguments = args
            return fragment
        }

        /**
         * Returns true if the given location is exactly (0.0, 0.0), which is what the map
         * returns for its corners when it has not been laid out yet
         */
        internal fun isZeroLatLng(latLng: LatLng?): Boolean =
            latLng?.latitude == 0.0 && latLng.longitude == 0.0

        /**
         * Returns true if the place has one of the selected labels, or if bookmarks are
         * selected and the place is bookmarked
         */
        internal fun matchesSelectedLabels(
            markerPlaceGroup: MarkerPlaceGroup,
            selectedLabels: List<Label>
        ): Boolean = selectedLabels.contains(markerPlaceGroup.place.label) ||
            (selectedLabels.contains(Label.BOOKMARKS) && markerPlaceGroup.isBookmarked)

        private val isExternalStorageWritable: Boolean
            get() {
                val state = Environment.getExternalStorageState()
                return Environment.MEDIA_MOUNTED == state
            }

        /**
         * Extracts text between the first occurrence of '(' and its corresponding ')' in the input
         * string.
         *
         * @param input The input string from which to extract text between parentheses.
         * @return The text between parentheses if found, or `null` if no parentheses are found.
         */
        fun getTextBetweenParentheses(input: String): String? {
            val startIndex = input.indexOf('(')
            val endIndex = input.indexOf(')', startIndex)
            return if (startIndex != -1 && endIndex != -1) {
                input.substring(startIndex + 1, endIndex)
            } else {
                null
            }
        }

        /**
         * Checks if the given text contains '(' or ')'.
         *
         * @param input The input text to check.
         * @return `true` if '(' or ')' is found, `false` otherwise.
         */
        fun containsParentheses(input: String): Boolean = input.contains("(") || input.contains(")")

        /**
         * Drops the places that already have a picture (green pins) when [onlyNeedsPhoto] is set.
         */
        fun placesToShow(
            placeGroups: List<MarkerPlaceGroup>,
            onlyNeedsPhoto: Boolean,
        ): List<MarkerPlaceGroup> =
            if (onlyNeedsPhoto) {
                placeGroups.filter { it.place.pic.isNullOrBlank() }
            } else {
                placeGroups
            }
    }
}
