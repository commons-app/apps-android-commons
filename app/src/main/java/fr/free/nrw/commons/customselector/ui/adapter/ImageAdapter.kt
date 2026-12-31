package fr.free.nrw.commons.customselector.ui.adapter

import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.Group
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.simplecityapps.recyclerview_fastscroll.views.FastScrollRecyclerView
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.customselector.helper.ImageHelper.CUSTOM_SELECTOR_PREFERENCE_KEY
import fr.free.nrw.commons.customselector.helper.ImageHelper.SHOW_ALREADY_ACTIONED_IMAGES_PREFERENCE_KEY
import fr.free.nrw.commons.customselector.helper.ImageSelectionManager
import fr.free.nrw.commons.customselector.listeners.ImageSelectListener
import fr.free.nrw.commons.customselector.model.Image
import fr.free.nrw.commons.customselector.model.ImageViewMode
import fr.free.nrw.commons.customselector.ui.selector.ImageLoader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.TreeMap
import kotlin.collections.ArrayList

/**
 * Custom selector ImageAdapter.
 */
class ImageAdapter(
    /**
     * Application Context.
     */
    private val context: Context,
    /**
     * Image select listener for click events on image.
     */
    private var imageSelectListener: ImageSelectListener,
    /**
     * ImageLoader queries images.
     */
    private var imageLoader: ImageLoader,
    /**
     * Selection manager for image selection operations.
     */
    val selectionManager: ImageSelectionManager =
        ImageSelectionManager(
            context,
            imageSelectListener,
            imageLoader,
        ),
    initialViewMode: ImageViewMode = ImageViewMode.GRID,
) : RecyclerView.Adapter<ImageAdapter.ImageViewHolder>(),
    FastScrollRecyclerView.SectionedAdapter {
    private val inflater: LayoutInflater = LayoutInflater.from(context)

    /**
     * Currently displayed layout. Changing it does not reset the selection state.
     */
    var viewMode: ImageViewMode = initialViewMode

    /**
     * ImageSelectedOrUpdated payload class.
     */
    class ImageSelectedOrUpdated

    /**
     * ImageUnselected payload class.
     */
    class ImageUnselected

    /**
     * Determines whether addition of all actionable images is done or not
     */
    private var reachedEndOfFolder: Boolean = false

    /**
     * List of all images in adapter.
     */
    private var images: ArrayList<Image> = ArrayList()

    /**
     * Stores all images
     */
    private var allImages: List<Image> = ArrayList()

    /**
     * Map to store actionable images
     */
    private var actionableImagesMap: TreeMap<Int, Image> = TreeMap()

    private var uploadingContributionList: List<Contribution> = ArrayList()

    /**
     * Stores already added positions of actionable images
     */
    private var alreadyAddedPositions: ArrayList<Int> = ArrayList()

    /**
     * Next starting index to initiate query to find next actionable image
     */
    private var nextImagePosition = 0

    /**
     * Helps to maintain the increasing sequence of the position. eg- 0, 1, 2, 3
     */
    private var imagePositionAsPerIncreasingOrder = 0

    /**
     * Stores the number of images currently visible on the screen
     */
    private val _currentImagesCount = MutableStateFlow(0)
    val currentImagesCount = _currentImagesCount

    /**
     * Stores whether images are being loaded or not
     */
    private val _isLoadingImages = MutableStateFlow(false)
    val isLoadingImages = _isLoadingImages

    /**
     * Coroutine Dispatchers and Scope.
     */
    private var defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
    private var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    private val scope: CoroutineScope = MainScope()
    private val listItemDetailsBinder = ListItemDetailsBinder(context, scope, ioDispatcher)
    private val itemViewBinder = ItemViewBinder()

    private val showAlreadyActionedImages: Boolean
        get() =
            context
                .getSharedPreferences(CUSTOM_SELECTOR_PREFERENCE_KEY, 0)
                .getBoolean(SHOW_ALREADY_ACTIONED_IMAGES_PREFERENCE_KEY, true)

    /**
     * Create View holder.
     */
    override fun getItemViewType(position: Int): Int = viewMode.ordinal

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ImageViewHolder {
        val itemLayout =
            when (viewMode) {
                ImageViewMode.GRID -> R.layout.item_custom_selector_image
                ImageViewMode.LIST -> R.layout.item_custom_selector_image_list
            }
        val itemView = inflater.inflate(itemLayout, parent, false)
        return ImageViewHolder(itemView)
    }

    /**
     * Bind View holder, load image, selected view, click listeners.
     */
    override fun onBindViewHolder(
        holder: ImageViewHolder,
        position: Int,
    ) {
        if (position >= images.size) {
            return
        }
        val image = images[position]
        holder.image.setImageDrawable(null)
        if (context.contentResolver.getType(image.uri) == null) {
            // Image does not exist anymore, update adapter.
            holder.itemView.post {
                val updatedPosition = images.indexOf(image)
                if (updatedPosition != -1) {
                    images.removeAt(updatedPosition)
                    // Keep allImages in sync: getItemCount() reports its size, so
                    // leaving it unchanged makes the RecyclerView bind positions
                    // that no longer exist in images.
                    allImages = allImages - image
                    notifyItemRemoved(updatedPosition)
                    notifyItemRangeChanged(updatedPosition, images.size)
                }
            }
            return
        }
        itemViewBinder.bind(holder, position, image)
    }

    private inner class ItemViewBinder {
        fun bind(
            holder: ImageViewHolder,
            position: Int,
            image: Image,
        ) {
            var boundImage = image
            val showActioned = showAlreadyActionedImages
            val isSelected =
                selectionManager.isSelected(
                    position,
                    image,
                    showActioned,
                    ArrayList(actionableImagesMap.values),
                )
            if (isSelected) {
                holder.itemSelected()
            } else {
                holder.itemUnselected()
            }
            imageLoader.queryAndSetView(
                holder,
                image,
                ioDispatcher,
                defaultDispatcher,
                uploadingContributionList,
            )
            if (showActioned) {
                imageLoader.queryAndSetDuplicate(holder, image, allImages, ioDispatcher)
            }
            scope.launch {
                boundImage = loadThumbnailAndDetails(holder, position, image)
            }

            holder.itemView.setOnClickListener {
                selectionManager.onThumbnailClicked(
                    position,
                    holder,
                    images,
                    actionableImagesMap,
                ) { pos, payload ->
                    notifyItemChanged(pos, payload)
                }
            }

            // launch media preview on long click.
            holder.itemView.setOnLongClickListener {
                imageSelectListener.onLongPress(
                    images.indexOf(boundImage),
                    images,
                    selectionManager.selectedImages,
                )
                true
            }
        }

        private suspend fun loadThumbnailAndDetails(
            holder: ImageViewHolder,
            position: Int,
            initialImage: Image,
        ): Image {
            var boundImage = initialImage
            if (!showAlreadyActionedImages) {
                // If the position is not already visited, find the next actionable image position
                // from all images; otherwise reuse the image already stored in actionableImagesMap.
                if (!alreadyAddedPositions.contains(position)) {
                    processThumbnailForActionedImage(
                        holder,
                        position,
                        uploadingContributionList,
                    )
                    _isLoadingImages.value = false
                } else {
                    val actionableImages: List<Image> = ArrayList(actionableImagesMap.values)
                    if (actionableImages.size > position) {
                        boundImage = actionableImages[position]
                        loadThumbnail(holder, boundImage.uri)
                        imageLoader.queryAndSetDuplicate(holder, boundImage, allImages, ioDispatcher)
                    }
                }
            } else {
                loadThumbnail(holder, boundImage.uri)
            }
            listItemDetailsBinder.bind(holder, position, boundImage, viewMode)
            return boundImage
        }

        fun loadThumbnail(
            holder: ImageViewHolder,
            uri: Uri,
        ) {
            Glide
                .with(holder.image)
                .load(uri)
                .thumbnail(THUMBNAIL_SIZE_MULTIPLIER)
                .into(holder.image)
        }
    }

    /**
     * Process thumbnail for actioned image
     */
    suspend fun processThumbnailForActionedImage(
        holder: ImageViewHolder,
        position: Int,
        uploadingContributionList: List<Contribution>,
    ) {
        _isLoadingImages.value = true
        val next =
            imageLoader.nextActionableImage(
                allImages,
                ioDispatcher,
                defaultDispatcher,
                nextImagePosition,
                uploadingContributionList,
            )

        // If next actionable image is found, saves it, as the the search for
        // finding next actionable image will start from this position
        if (next > -1) {
            nextImagePosition = next + 1

            // If map doesn't contains the next actionable image, that means it's a
            // new actionable image, it will put it to the map as actionable images
            // and it will load the new image in the view holder
            if (!actionableImagesMap.containsKey(next)) {
                actionableImagesMap[next] = allImages[next]
                alreadyAddedPositions.add(imagePositionAsPerIncreasingOrder)
                imagePositionAsPerIncreasingOrder++
                _currentImagesCount.value = imagePositionAsPerIncreasingOrder
                itemViewBinder.loadThumbnail(holder, allImages[next].uri)
                imageLoader.queryAndSetDuplicate(holder, allImages[next], allImages, ioDispatcher)
                notifyItemInserted(position)
                notifyItemRangeChanged(position, itemCount + 1)
            }

            // If next actionable image is not found, that means searching is
            // complete till end, and it will stop searching.
        } else {
            reachedEndOfFolder = true
            notifyItemRemoved(position)
        }
        _isLoadingImages.value = false
    }

    /**
     * Initialize the data set.
     */
    fun init(
        newImages: List<Image>,
        fixedImages: List<Image>,
        emptyMap: TreeMap<Int, Image>,
        uploadedImages: List<Contribution> = ArrayList(),
    ) {
        _isLoadingImages.value = true
        allImages = fixedImages
        val oldImageList: ArrayList<Image> = images
        val newImageList: ArrayList<Image> = ArrayList(newImages)
        actionableImagesMap = emptyMap
        alreadyAddedPositions = ArrayList()
        uploadingContributionList = uploadedImages
        nextImagePosition = 0
        reachedEndOfFolder = false
        selectionManager.reset()
        imagePositionAsPerIncreasingOrder = 0
        _currentImagesCount.value = imagePositionAsPerIncreasingOrder
        val diffResult =
            DiffUtil.calculateDiff(
                ImagesDiffCallback(oldImageList, newImageList),
            )
        images = newImageList
        diffResult.dispatchUpdatesTo(this)
    }

    /**
     * Refresh the data in the adapter
     */
    fun refresh(
        newImages: List<Image>,
        fixedImages: List<Image>,
        uploadingImages: List<Contribution> = ArrayList(),
    ) {
        selectionManager.reset()
        images.clear()
        init(newImages, fixedImages, TreeMap(), uploadingImages)
        notifyDataSetChanged()
    }

    /**
     * Remove image from actionable images map.
     */
    fun removeImageFromActionableImageMap(image: Image) {
        if (showAlreadyActionedImages) {
            refresh(allImages, allImages, uploadingContributionList)
        } else {
            val iterator = actionableImagesMap.entries.iterator()
            var index = 0

            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.value == image) {
                    imagePositionAsPerIncreasingOrder -= 1
                    _currentImagesCount.value = imagePositionAsPerIncreasingOrder
                    iterator.remove()
                    alreadyAddedPositions.removeAt(alreadyAddedPositions.size - 1)
                    notifyItemRemoved(index)
                    notifyItemRangeChanged(index, itemCount)
                    break
                }
                index++
            }
        }
    }

    /**
     * Returns the total number of items in the data set held by the adapter.
     *
     * @return The total number of items in this adapter.
     */
    override fun getItemCount(): Int {
        // While switch is on initializes the holder with all images size
        return if (showAlreadyActionedImages) {
            allImages.size

            // While switch is off and searching for next actionable has ended, initializes the holder
            // with size of all actionable images
        } else if (actionableImagesMap.size == allImages.size || reachedEndOfFolder) {
            actionableImagesMap.size

            // While switch is off, initializes the holder with and extra view holder so that finding
            // and addition of the next actionable image in the adapter can be continued
        } else {
            actionableImagesMap.size + 1
        }
    }

    val imageIds: List<Long> get() = images.map { it.id }

    /**
     * CleanUp function.
     */
    fun cleanUp() {
        scope.cancel()
    }

    /**
     * Image view holder.
     */
    class ImageViewHolder(
        itemView: View,
    ) : RecyclerView.ViewHolder(itemView) {
        val image: ImageView = itemView.findViewById(R.id.image_thumbnail)
        private val uploadedGroup: Group = itemView.findViewById(R.id.uploaded_group)
        private val uploadingGroup: Group = itemView.findViewById(R.id.uploading_group)
        private val notForUploadGroup: Group = itemView.findViewById(R.id.not_for_upload_group)
        private val duplicateGroup: Group = itemView.findViewById(R.id.duplicate_group)
        private val selectedGroup: Group = itemView.findViewById(R.id.selected_group)
        val imageName: TextView? = itemView.findViewById(R.id.image_name)
        val imageDetails: TextView? = itemView.findViewById(R.id.image_details)
        val locationIndicator: ImageView? = itemView.findViewById(R.id.location_indicator)

        /**
         * Item selected view.
         */
        fun itemSelected() {
            selectedGroup.visibility = View.VISIBLE
        }

        /**
         * Item Unselected view.
         */
        fun itemUnselected() {
            selectedGroup.visibility = View.GONE
        }

        /**
         * Item Uploaded view.
         */
        fun itemUploaded() {
            uploadedGroup.visibility = View.VISIBLE
            duplicateGroup.visibility = duplicateVisibility
        }

        /**
         * Item is uploading
         */
        fun itemUploading() {
            uploadingGroup.visibility = View.VISIBLE
            duplicateGroup.visibility = duplicateVisibility
        }

        /**
         * Item is not for upload view
         */
        fun itemNotForUpload() {
            notForUploadGroup.visibility = View.VISIBLE
            duplicateGroup.visibility = duplicateVisibility
        }

        fun isItemUploaded(): Boolean = uploadedGroup.visibility == View.VISIBLE

        /**
         * Item is not for upload
         */
        fun isItemNotForUpload(): Boolean = notForUploadGroup.visibility == View.VISIBLE

        /**
         * Item is not uploading
         */
        fun itemNotUploading() {
            uploadingGroup.visibility = View.GONE
            duplicateGroup.visibility = duplicateVisibility
        }

        /**
         * Item Not Uploaded view.
         */
        fun itemNotUploaded() {
            uploadedGroup.visibility = View.GONE
            duplicateGroup.visibility = duplicateVisibility
        }

        /**
         * Item can be uploaded view
         */
        fun itemForUpload() {
            notForUploadGroup.visibility = View.GONE
            duplicateGroup.visibility = duplicateVisibility
        }

        /**
         * Item is a near copy of a picture taken just before or after it. The uploaded, uploading
         * and not for upload views take priority over it.
         */
        var isDuplicate: Boolean = false
            set(value) {
                field = value
                duplicateGroup.visibility = duplicateVisibility
            }

        private val duplicateVisibility: Int
            get() {
                val hasOtherStatus =
                    uploadedGroup.visibility == View.VISIBLE ||
                        uploadingGroup.visibility == View.VISIBLE ||
                        notForUploadGroup.visibility == View.VISIBLE
                return if (isDuplicate && !hasOtherStatus) View.VISIBLE else View.GONE
            }
    }

    /**
     * DiffUtilCallback.
     */
    class ImagesDiffCallback(
        var oldImageList: ArrayList<Image>,
        var newImageList: ArrayList<Image>,
    ) : DiffUtil.Callback() {
        /**
         * Returns the size of the old list.
         */
        override fun getOldListSize(): Int = oldImageList.size

        /**
         * Returns the size of the new list.
         */
        override fun getNewListSize(): Int = newImageList.size

        /**
         * Called by the DiffUtil to decide whether two object represent the same Item.
         */
        override fun areItemsTheSame(
            oldItemPosition: Int,
            newItemPosition: Int,
        ): Boolean = newImageList[newItemPosition].id == oldImageList[oldItemPosition].id

        /**
         * Called by the DiffUtil when it wants to check whether two items have the same data.
         * DiffUtil uses this information to detect if the contents of an item has changed.
         */
        override fun areContentsTheSame(
            oldItemPosition: Int,
            newItemPosition: Int,
        ): Boolean = oldImageList[oldItemPosition].equals(newImageList[newItemPosition])
    }

    /**
     * Returns the text for showing inside the bubble during bubble scroll.
     */
    override fun getSectionName(position: Int): String = images[position].date

    companion object {
        private const val THUMBNAIL_SIZE_MULTIPLIER = 0.3f
    }
}
