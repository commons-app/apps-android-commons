package fr.free.nrw.commons.nearby

import android.annotation.SuppressLint
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.MotionEvent
import android.view.View
import android.widget.RadioButton
import android.widget.Toast
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.ActivityWikidataFeedbackBinding
import fr.free.nrw.commons.theme.BaseActivity
import io.reactivex.Single
import io.reactivex.SingleSource
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.Callable
import javax.inject.Inject

private const val DISABLED_DETAILS_ALPHA = 0.3f
private const val DEFAULT_MAP_ZOOM = 16.0

/**
 * Activity for providing feedback about Wikidata items.
 */
class WikidataFeedback : BaseActivity() {
    private lateinit var binding: ActivityWikidataFeedbackBinding
    var place: String = ""
    var wikidataQId: String = ""
    var pageTitle: String = ""
    var lat: Double = 0.0
    var lng: Double = 0.0
    private var selectedLat: Double? = null
    private var selectedLng: Double? = null
    private var isMapInitialized = false
    private var selectedMarker: Marker? = null

    @Inject
    lateinit var pageEditHelper: PageEditHelper

    @Inject
    lateinit var nearbyController: NearbyController

    @Suppress("ktlint:standard:max-line-length")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWikidataFeedbackBinding.inflate(layoutInflater)
        setContentView(binding.root)
        lat = intent.getDoubleExtra("lat", 0.0)
        lng = intent.getDoubleExtra("lng", 0.0)
        place = intent.getStringExtra("place") ?: ""
        wikidataQId = intent.getStringExtra("qid") ?: ""
        pageTitle = getString(R.string.talk) + ":" + wikidataQId
        binding.toolbarBinding.toolbar.title = pageTitle
        binding.textHeader.text =
            getString(R.string.write_something_about_the_item, place)
        binding.radioButton1.setText(
            getString(
                R.string.does_not_exist_anymore_no_picture_can_ever_be_taken_of_it,
                place,
            ),
        )
        binding.radioButton2.setText(
            getString(
                // Generated resource identifiers are indivisible.
                @Suppress("MaxLineLength")
                R.string.is_at_a_different_place_please_specify_the_correct_place_below_if_possible_tell_us_the_correct_latitude_longitude,
                place,
            ),
        )
        binding.radioButton3.setText(getString(R.string.other_problem_or_information_please_explain_below))
        setSupportActionBar(binding.toolbarBinding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        updateInputVisibility()
        binding.radioGroup.setOnCheckedChangeListener { _, _ -> updateInputVisibility() }
        binding.appCompatButton.setOnClickListener { submitFeedback() }
    }

    private fun updateInputVisibility() {
        val movedChecked = binding.radioButton2.isChecked
        val detailsEnabled = movedChecked || binding.radioButton3.isChecked
        binding.detailsEditText.isEnabled = detailsEnabled
        binding.detailsEditText.alpha = if (detailsEnabled) 1f else DISABLED_DETAILS_ALPHA
        binding.movedMapContainer.visibility = if (movedChecked) View.VISIBLE else View.GONE
        if (movedChecked && !isMapInitialized) {
            setupMovedMap()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMovedMap() {
        isMapInitialized = true
        Configuration
            .getInstance()
            .load(this, PreferenceManager.getDefaultSharedPreferences(this))
        Configuration
            .getInstance()
            .additionalHttpRequestProperties["Referer"] = "http://maps.wikimedia.org/"

        val initialPoint = GeoPoint(lat, lng)
        binding.movedMapView.apply {
            setTileSource(TileSourceFactory.WIKIMEDIA)
            setTilesScaledToDpi(true)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
            controller.setZoom(DEFAULT_MAP_ZOOM)
            controller.setCenter(initialPoint)
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
            overlays.add(
                MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                            onMovedLocationTapped(p)
                            return true
                        }

                        override fun longPressHelper(p: GeoPoint): Boolean = false
                    },
                ),
            )
            invalidate()
        }
    }

    internal fun onMovedLocationTapped(point: GeoPoint) {
        selectedLat = point.latitude
        selectedLng = point.longitude
        val formatted = String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude)
        binding.selectedCoordinatesText.text = getString(R.string.nearby_report_new_coordinates, formatted)

        val marker =
            selectedMarker ?: Marker(binding.movedMapView).also {
                it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                binding.movedMapView.overlays.add(it)
                selectedMarker = it
            }
        marker.position = point
        binding.movedMapView.invalidate()
    }

    /**
     * Validate the selected feedback and submit it to the Wikidata talk page.
     */
    @SuppressLint("CheckResult")
    private fun submitFeedback() {
        val checkedId = binding.radioGroup.checkedRadioButtonId
        if (checkedId == -1) {
            Toast
                .makeText(
                    this,
                    getString(R.string.warning_for_no_option_selected),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        val desc =
            when (checkedId) {
                R.id.radioButton2 -> getString(R.string.is_at_a_different_place_wikidata, place)
                else -> findViewById<RadioButton>(checkedId).text
            }
        val rawDetails = binding.detailsEditText.text.toString()
        if (checkedId == R.id.radioButton3 && rawDetails.isEmpty()) {
            Toast
                .makeText(
                    this,
                    getString(R.string.please_enter_some_comments),
                    Toast.LENGTH_SHORT,
                ).show()
        } else {
            val det =
                if (checkedId == R.id.radioButton2) {
                    buildMovedDetails(rawDetails, selectedLat, selectedLng)
                } else {
                    rawDetails
                }
            binding.radioGroup.clearCheck()
            binding.detailsEditText.setText("")
            Single
                .defer<Boolean?>(
                    Callable<SingleSource<Boolean?>> {
                        pageEditHelper.makePageEdit(
                            this,
                            pageTitle,
                            desc.toString(),
                            det,
                            lat,
                            lng,
                        )
                    },
                ).subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ _: Boolean? ->
                }, { throwable: Throwable? ->
                    Timber.e(throwable!!)
                })
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isMapInitialized) {
            binding.movedMapView.onResume()
        }
    }

    override fun onPause() {
        if (isMapInitialized) {
            binding.movedMapView.onPause()
        }
        super.onPause()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    companion object {
        internal fun buildMovedDetails(
            rawDetails: String,
            selectedLat: Double?,
            selectedLng: Double?,
        ): String {
            if (selectedLat == null || selectedLng == null) {
                return rawDetails
            }
            val coordsLine = String.format(Locale.US, "New location: %.5f, %.5f", selectedLat, selectedLng)
            return if (rawDetails.isBlank()) coordsLine else "$rawDetails\n$coordsLine"
        }
    }
}
