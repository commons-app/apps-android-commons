package fr.free.nrw.commons.nearby.fragments

import android.app.Activity
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.View
import android.view.animation.AnimationUtils
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import fr.free.nrw.commons.R
import fr.free.nrw.commons.nearby.BottomSheetAdapter
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.WikidataFeedback
import fr.free.nrw.commons.nearby.model.BottomSheetItem
import fr.free.nrw.commons.utils.handleGeoCoordinates
import fr.free.nrw.commons.utils.handleWebUrl
import timber.log.Timber

/**
 * Populates the place-details bottom sheet and handles bottom-sheet action clicks
 * for [NearbyParentFragment].
 */
internal object NearbyBottomSheetHelper {
    /**
     * Populates [fragment]'s bottom sheet views, actions, thumbnail, and capture FABs for [place].
     *
     * @param fragment Hosting [NearbyParentFragment].
     * @param place Selected [Place] to display.
     */
    fun passInfoToSheet(
        fragment: NearbyParentFragment,
        place: Place,
    ) {
        fragment.selectedPlace = place
        fragment.dataList = buildBottomSheetItems(fragment.resources, place)
        setupBottomSheetActions(fragment)
        loadPlaceThumbnail(fragment, place)

        val binding = fragment.binding!!
        binding.bottomSheetDetails.title.text = place.name
        binding.bottomSheetDetails.category.text = place.distance
        binding.bottomSheetDetails.description.text = formatPlaceDescription(place)

        setupCaptureFabListeners(fragment)
    }

    /**
     * Builds the list of [BottomSheetItem] actions applicable to [place].
     *
     * @param resources Resources used to resolve item labels.
     * @param place Target [Place].
     * @return Ordered list of bottom-sheet action items.
     */
    fun buildBottomSheetItems(
        resources: Resources,
        place: Place,
    ): ArrayList<BottomSheetItem> {
        val items = ArrayList<BottomSheetItem>()
        items.add(
            BottomSheetItem(
                R.drawable.ic_round_star_border_24px,
                resources.getString(R.string.nearby_bookmark),
            ),
        )
        items.add(
            BottomSheetItem(
                R.drawable.ic_directions_black_24dp,
                resources.getString(R.string.nearby_directions),
            ),
        )
        if (place.hasWikidataLink()) {
            items.add(
                BottomSheetItem(
                    R.drawable.ic_wikidata_logo_24dp,
                    resources.getString(R.string.nearby_wikidata),
                ),
            )
        }
        items.add(
            BottomSheetItem(
                R.drawable.ic_feedback_black_24dp,
                resources.getString(R.string.nearby_report_problem_short),
            ),
        )
        if (place.hasWikipediaLink()) {
            items.add(
                BottomSheetItem(
                    R.drawable.ic_wikipedia_logo_24dp,
                    resources.getString(R.string.nearby_wikipedia),
                ),
            )
        }
        if (place.hasCommonsLink()) {
            items.add(
                BottomSheetItem(
                    R.drawable.ic_commons_icon_vector,
                    resources.getString(R.string.nearby_commons),
                ),
            )
        }
        return items
    }

    /**
     * Formats [place]'s long description by stripping the duplicated place name prefix and
     * trailing punctuation when present.
     *
     * @param place Target [Place].
     * @return Shortened description text for display in the bottom sheet.
     */
    fun formatPlaceDescription(place: Place): String {
        val stripped = place.longDescription.replace("${place.getName()} (", "")
        return if (stripped == place.longDescription) {
            stripped
        } else {
            stripped.replaceFirst(".$".toRegex(), "")
        }
    }

    /**
     * Dispatches a click on [item] in the place-details bottom sheet.
     *
     * @param fragment Hosting [NearbyParentFragment].
     * @param item Clicked [BottomSheetItem].
     */
    fun handleBottomSheetItemClick(
        fragment: NearbyParentFragment,
        item: BottomSheetItem,
    ) {
        val place = fragment.selectedPlace
        when (item.imageResourceId) {
            R.drawable.ic_round_star_border_24px -> handleBookmarkClick(fragment, refresh = false)
            R.drawable.ic_round_star_filled_24px -> handleBookmarkClick(fragment, refresh = true)
            R.drawable.ic_directions_black_24dp ->
                place?.let { handleGeoCoordinates(fragment.requireContext(), it.getLocation()) }
            R.drawable.ic_wikidata_logo_24dp ->
                openSiteLink(fragment, place?.siteLinks?.wikidataLink)
            R.drawable.ic_feedback_black_24dp ->
                place?.let { openWikidataFeedback(fragment, it) }
            R.drawable.ic_wikipedia_logo_24dp ->
                openSiteLink(fragment, place?.siteLinks?.wikipediaLink)
            R.drawable.ic_commons_icon_vector ->
                openSiteLink(fragment, place?.siteLinks?.commonsLink)
            else -> Unit
        }
    }

    /**
     * Configures either the depicts-picker confirm button or the normal action-grid RecyclerView.
     */
    private fun setupBottomSheetActions(fragment: NearbyParentFragment) {
        val binding = fragment.binding!!
        val selectedPlace = fragment.selectedPlace!!
        if (fragment.isDepictsPickerMode) {
            binding.bottomSheetDetails.bottomSheetRecyclerView.visibility = View.GONE
            binding.bottomSheetDetails.depictionsMapConfirm.visibility = View.VISIBLE
            fragment.bottomSheetDetailsBehavior!!.peekHeight =
                (
                    fragment.resources.getDimension(R.dimen.overflow_button_dimen) +
                        fragment.resources.getDimension(R.dimen.big_height)
                ).toInt()
            binding.bottomSheetDetails.depictionsMapConfirm.setOnClickListener {
                val intent = Intent()
                intent.putExtra(NearbyParentFragment.PICKER_RESULT_PLACE, selectedPlace)
                fragment.requireActivity().setResult(Activity.RESULT_OK, intent)
                fragment.requireActivity().finish()
            }
        } else {
            fragment.gridLayoutManager = GridLayoutManager(fragment.context, fragment.spanCount)
            binding.bottomSheetDetails.bottomSheetRecyclerView.layoutManager =
                fragment.gridLayoutManager
            fragment.bottomSheetAdapter =
                BottomSheetAdapter(
                    fragment.context,
                    fragment.dataList as ArrayList<BottomSheetItem>,
                )
            fragment.bottomSheetAdapter!!.setClickListener(fragment)
            binding.bottomSheetDetails.bottomSheetRecyclerView.adapter = fragment.bottomSheetAdapter
            fragment.updateBookmarkButtonImage(selectedPlace)
        }
    }

    /**
     * Loads the place thumbnail via Glide with a rotating placeholder, or falls back to the label icon.
     */
    private fun loadPlaceThumbnail(
        fragment: NearbyParentFragment,
        place: Place,
    ) {
        val iconView = fragment.binding!!.bottomSheetDetails.icon
        val imageName = place.pic.substringAfterLast("/").takeIf { it.isNotEmpty() }
        if (imageName == null) {
            iconView.setImageResource(place.label.icon)
            return
        }

        Glide.with(iconView.context).clear(iconView)
        val loadingDrawable = ContextCompat.getDrawable(iconView.context, R.drawable.loading_icon)
        val animation = AnimationUtils.loadAnimation(iconView.context, R.anim.rotate)

        Glide
            .with(iconView.context)
            .load("https://commons.wikimedia.org/wiki/Special:Redirect/file/$imageName?width=25")
            .placeholder(loadingDrawable)
            .error(place.label.icon)
            .listener(
                object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        e: GlideException?,
                        model: Any?,
                        target: Target<Drawable>,
                        isFirstResource: Boolean,
                    ): Boolean {
                        iconView.clearAnimation()
                        return false
                    }

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any,
                        target: Target<Drawable>?,
                        dataSource: DataSource,
                        isFirstResource: Boolean,
                    ): Boolean {
                        iconView.clearAnimation()
                        return false
                    }
                },
            ).into(iconView)

        if (iconView.drawable != null &&
            iconView.drawable.constantState == loadingDrawable?.constantState
        ) {
            iconView.startAnimation(animation)
        } else {
            iconView.clearAnimation()
        }
        iconView.setOnClickListener { fragment.handleMediaClick(imageName) }
    }

    /**
     * Attaches click listeners for the camera, gallery, and custom gallery FABs.
     */
    private fun setupCaptureFabListeners(fragment: NearbyParentFragment) {
        val binding = fragment.binding!!
        binding.fabCamera.setOnClickListener {
            if (binding.fabCamera.isShown) {
                Timber.d("Camera button tapped. Place: %s", fragment.selectedPlace.toString())
                fragment.storeSharedPrefs(fragment.selectedPlace!!)
                fragment.activity?.let {
                    fragment.cameraCoordinator.initiateCameraPick(
                        it,
                        fragment.inAppCameraLocationPermissionLauncher,
                        fragment.cameraPickLauncherForResult,
                    )
                }
            }
        }
        binding.fabGallery.setOnClickListener {
            if (binding.fabGallery.isShown) {
                Timber.d("Gallery button tapped. Place: %s", fragment.selectedPlace.toString())
                fragment.storeSharedPrefs(fragment.selectedPlace!!)
                fragment.activity?.let {
                    fragment.contributionImagePicker.initiateGalleryPick(
                        it,
                        fragment.galleryPickLauncherForResult,
                        false,
                    )
                }
            }
        }
        binding.fabCustomGallery.setOnClickListener {
            if (binding.fabCustomGallery.isShown) {
                Timber.d("Gallery button tapped. Place: %s", fragment.selectedPlace.toString())
                fragment.storeSharedPrefs(fragment.selectedPlace!!)
                fragment.activity?.let {
                    // Pass singleSelection = true for Nearby flow
                    fragment.contributionImagePicker.initiateCustomGalleryPickWithPermission(
                        it,
                        fragment.customSelectorLauncherForResult,
                        singleSelection = true,
                    )
                }
            }
        }
    }

    /**
     * Toggles bookmark state for the currently selected place.
     */
    private fun handleBookmarkClick(
        fragment: NearbyParentFragment,
        refresh: Boolean,
    ) {
        fragment.presenter?.toggleBookmarkedStatus(fragment.selectedPlace, fragment.scope)
        fragment.toggleBookmarkButtonImage()
        if (refresh) {
            fragment.selectedPlace?.let { fragment.updateBookmarkButtonImage(it) }
        }
    }

    /**
     * Opens [url] in the browser if non-null.
     */
    private fun openSiteLink(
        fragment: NearbyParentFragment,
        url: Uri?,
    ) {
        url?.let { handleWebUrl(fragment.requireContext(), it) }
    }

    /**
     * Launches [WikidataFeedback] for [place].
     */
    private fun openWikidataFeedback(
        fragment: NearbyParentFragment,
        place: Place,
    ) {
        val intent =
            Intent(fragment.context, WikidataFeedback::class.java).apply {
                putExtra("lat", place.location.latitude)
                putExtra("lng", place.location.longitude)
                putExtra("place", place.name)
                putExtra("qid", place.wikiDataEntityId)
            }
        fragment.startActivity(intent)
    }
}
