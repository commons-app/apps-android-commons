package fr.free.nrw.commons.nearby.fragments

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.BottomSheetDetailsBinding
import fr.free.nrw.commons.nearby.BottomSheetAdapter
import fr.free.nrw.commons.nearby.BottomSheetAdapter.ItemClickListener
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.model.BottomSheetItem
import fr.free.nrw.commons.utils.handleStreetAddress

/**
 * Self-contained controller for the nearby place details bottom sheet.
 *
 * Owns [selectedPlace], [gridLayoutManager], [dataList], and [bottomSheetAdapter],
 * taking only [sheetBinding] and [callbacks] with no dependency on the parent fragment.
 */
internal class NearbyPlaceSheet(
    private val sheetBinding: BottomSheetDetailsBinding,
    private val isDepictsPickerMode: Boolean,
    private val callbacks: Callbacks,
) : ItemClickListener {
    /**
     * Callbacks invoked when the user interacts with actions inside the place details sheet.
     */
    interface Callbacks {
        fun onConfirmDepictsPicker(place: Place)

        fun onToggleBookmark(place: Place)

        fun onUpdateBookmarkIcon(
            place: Place,
            adapter: BottomSheetAdapter,
        )

        fun onOpenDirections(place: Place)

        fun onOpenWikidata(url: Uri)

        fun onReportProblem(place: Place)

        fun onOpenWikipedia(url: Uri)

        fun onOpenCommons(url: Uri)

        fun onMediaClicked(imageName: String)

        fun onSetDepictsPickerPeekHeight(peekHeightPx: Int)
    }

    private var selectedPlace: Place? = null
    private var gridLayoutManager: GridLayoutManager? = null
    private var dataList: MutableList<BottomSheetItem>? = null
    private var bottomSheetAdapter: BottomSheetAdapter? = null

    /**
     * Returns the currently displayed [Place], or `null` before any place is bound.
     */
    fun selectedPlace(): Place? = selectedPlace

    /**
     * Binds [place] details, action items, and thumbnail to the bottom sheet.
     */
    fun bind(place: Place) {
        selectedPlace = place
        val context = sheetBinding.root.context
        val resources = context.resources
        val items = buildBottomSheetItems(place, resources)
        dataList = items

        if (isDepictsPickerMode) {
            bindDepictsPickerMode(place, resources)
        } else {
            bindActionGrid(place, items, resources)
        }

        bindPlaceIcon(place)
        sheetBinding.title.text = place.name
        sheetBinding.category.text = place.distance
        sheetBinding.description.text = formatPlaceDescription(place)
        bindStreetAddress(sheetBinding, context, place)
    }

    /**
     * Updates the action grid span count when device orientation changes.
     */
    fun updateSpanCount(orientation: Int) {
        gridLayoutManager?.spanCount = currentSpanCount(orientation)
    }

    /**
     * Computes the grid span count for [orientation] and the current action item count.
     */
    fun currentSpanCount(orientation: Int): Int {
        val portrait = orientation == Configuration.ORIENTATION_PORTRAIT
        return if (bottomSheetAdapter != null) {
            if (portrait) PORTRAIT_SPAN_COUNT else bottomSheetAdapter!!.itemCount
        } else {
            if (portrait) PORTRAIT_SPAN_COUNT else LANDSCAPE_SPAN_COUNT
        }
    }

    private fun bindDepictsPickerMode(
        place: Place,
        resources: Resources,
    ) {
        sheetBinding.bottomSheetRecyclerView.visibility = View.GONE
        sheetBinding.depictionsMapConfirm.visibility = View.VISIBLE
        val peekHeight =
            (
                resources.getDimension(R.dimen.overflow_button_dimen) +
                    resources.getDimension(R.dimen.big_height)
            ).toInt()
        callbacks.onSetDepictsPickerPeekHeight(peekHeight)
        sheetBinding.depictionsMapConfirm.setOnClickListener {
            callbacks.onConfirmDepictsPicker(place)
        }
    }

    private fun bindActionGrid(
        place: Place,
        items: ArrayList<BottomSheetItem>,
        resources: Resources,
    ) {
        val context = sheetBinding.root.context
        val spanCount = currentSpanCount(resources.configuration.orientation)
        gridLayoutManager = GridLayoutManager(context, spanCount)
        sheetBinding.bottomSheetRecyclerView.layoutManager = gridLayoutManager
        bottomSheetAdapter =
            BottomSheetAdapter(context, items).apply {
                setClickListener(this@NearbyPlaceSheet)
            }
        sheetBinding.bottomSheetRecyclerView.adapter = bottomSheetAdapter
        callbacks.onUpdateBookmarkIcon(place, bottomSheetAdapter!!)
    }

    private fun bindPlaceIcon(place: Place) {
        val imageName = place.pic.substringAfterLast("/").takeIf { it.isNotEmpty() }
        if (imageName == null) {
            sheetBinding.icon.setImageResource(place.label.icon)
            return
        }

        val iconView = sheetBinding.icon
        val context = iconView.context
        Glide.with(context).clear(iconView)

        val loadingDrawable = ContextCompat.getDrawable(context, R.drawable.loading_icon)
        val animation = AnimationUtils.loadAnimation(context, R.anim.rotate)

        Glide
            .with(context)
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

        iconView.setOnClickListener {
            callbacks.onMediaClicked(imageName)
        }
    }

    override fun onBottomSheetItemClick(
        view: View?,
        position: Int,
    ) {
        val item = dataList?.getOrNull(position) ?: return
        val place = selectedPlace ?: return
        when (item.imageResourceId) {
            R.drawable.ic_round_star_border_24px,
            R.drawable.ic_round_star_filled_24px,
            -> toggleBookmark(place)
            R.drawable.ic_directions_black_24dp -> callbacks.onOpenDirections(place)
            R.drawable.ic_wikidata_logo_24dp -> place.siteLinks?.wikidataLink?.let(callbacks::onOpenWikidata)
            R.drawable.ic_feedback_black_24dp -> callbacks.onReportProblem(place)
            R.drawable.ic_wikipedia_logo_24dp -> place.siteLinks?.wikipediaLink?.let(callbacks::onOpenWikipedia)
            R.drawable.ic_commons_icon_vector -> place.siteLinks?.commonsLink?.let(callbacks::onOpenCommons)
            else -> Unit
        }
    }

    private fun toggleBookmark(place: Place) {
        callbacks.onToggleBookmark(place)
        bottomSheetAdapter?.toggleBookmarkIcon()
    }

    override fun onBottomSheetItemLongClick(
        view: View?,
        position: Int,
    ) {
        val item = dataList?.getOrNull(position) ?: return
        val context = sheetBinding.root.context
        val labelRes = LONG_CLICK_LABELS[item.imageResourceId]
        val message = if (labelRes != null) context.getString(labelRes) else "Long click"
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val PORTRAIT_SPAN_COUNT = 3
        private const val LANDSCAPE_SPAN_COUNT = 6

        private val LONG_CLICK_LABELS =
            mapOf(
                R.drawable.ic_round_star_border_24px to R.string.menu_bookmark,
                R.drawable.ic_round_star_filled_24px to R.string.menu_bookmark,
                R.drawable.ic_directions_black_24dp to R.string.nearby_directions,
                R.drawable.ic_wikidata_logo_24dp to R.string.nearby_wikidata,
                R.drawable.ic_feedback_black_24dp to R.string.nearby_report_problem,
                R.drawable.ic_wikipedia_logo_24dp to R.string.nearby_wikipedia,
                R.drawable.ic_commons_icon_vector to R.string.nearby_commons,
            )

        /**
         * Builds the ordered list of action items for [place] in the details bottom sheet.
         */
        fun buildBottomSheetItems(
            place: Place,
            resources: Resources,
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
         * Formats [place]'s long description by stripping the duplicated place-name prefix
         * and closing parenthesis when present.
         */
        fun formatPlaceDescription(place: Place): String {
            val raw = place.longDescription
            val stripped = raw.replace("${place.name} (", "")
            return if (stripped == raw) {
                stripped
            } else {
                stripped.replaceFirst(".$".toRegex(), "")
            }
        }
    }
}

private fun bindStreetAddress(
    sheetBinding: BottomSheetDetailsBinding,
    context: Context,
    place: Place,
) {
    val address = place.streetAddress
    if (address.isNullOrBlank()) {
        sheetBinding.streetAddress.visibility = View.GONE
        sheetBinding.streetAddress.text = ""
        sheetBinding.streetAddress.setOnClickListener(null)
        sheetBinding.streetAddress.setOnLongClickListener(null)
        return
    }
    sheetBinding.streetAddress.text = address
    sheetBinding.streetAddress.visibility = View.VISIBLE
    sheetBinding.streetAddress.setOnClickListener {
        handleStreetAddress(context, address)
    }
    sheetBinding.streetAddress.setOnLongClickListener {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(address, address))
        Toast.makeText(context, R.string.address_copied_to_clipboard, Toast.LENGTH_SHORT).show()
        true
    }
}
