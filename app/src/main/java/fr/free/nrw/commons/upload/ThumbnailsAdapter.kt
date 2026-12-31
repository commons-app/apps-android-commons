package fr.free.nrw.commons.upload

import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RelativeLayout
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.facebook.drawee.view.SimpleDraweeView
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.ItemUploadThumbnailBinding
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.upload.mediaDetails.isAudioFile
import java.io.File

/**
 * The adapter class for image thumbnails to be shown while uploading.
 */
internal class ThumbnailsAdapter(
    private val callback: Callback,
) : RecyclerView.Adapter<ThumbnailsAdapter.ViewHolder>() {
    var onThumbnailDeletedListener: OnThumbnailDeletedListener? = null
    var onThumbnailClickedListener: OnThumbnailClickedListener? = null
    var furthestReachedPosition: Int = 0
    var uploadableFiles: List<UploadableFile> = emptyList()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    override fun onCreateViewHolder(
        viewGroup: ViewGroup,
        i: Int,
    ) = ViewHolder(
        ItemUploadThumbnailBinding.inflate(
            LayoutInflater.from(viewGroup.context),
            viewGroup,
            false,
        ),
    )

    override fun onBindViewHolder(
        viewHolder: ViewHolder,
        position: Int,
    ) = viewHolder.bind(position)

    override fun getItemCount(): Int = uploadableFiles.size

    inner class ViewHolder(
        val binding: ItemUploadThumbnailBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        private val rlContainer: RelativeLayout = binding.rlContainer
        private val background: SimpleDraweeView = binding.ivThumbnail
        private val ivError: ImageView = binding.ivError
        private val ivCross: ImageView = binding.icCross

        /**
         * Binds a row item to the ViewHolder
         */
        fun bind(position: Int) {
            val uploadableFile = uploadableFiles[position]
            val uri = uploadableFile.getMediaUri()
            val mimeType = uploadableFile.getMimeType(itemView.context)
            if (mimeType != null && !mimeType.startsWith("image/")) {
                val path = uploadableFile.getFilePath()
                val icon = fileTypeIcon(mimeType, path)
                background.hierarchy.setPlaceholderImage(icon)
                background.hierarchy.setFailureImage(icon)
                if (isAudioFile(mimeType, path)) {
                    // Sound has no picture to show, so show an icon instead
                    background.setImageURI(null as Uri?)
                } else {
                    // Show a frame from the video, or the icon if none can be read
                    background.setImageURI(Uri.fromFile(File(path)))
                }
            } else {
                background.hierarchy.setPlaceholderImage(null)
                background.hierarchy.setFailureImage(null)
                background.setImageURI(Uri.fromFile(File(uri.toString())))
            }
            val currentPosition = callback.getCurrentSelectedFilePosition()
            val isCurrent = position == currentPosition
            val isVisited = position <= furthestReachedPosition
            rlContainer.isEnabled = isVisited
            rlContainer.isClickable = isVisited
            if (isCurrent) {
                val border = GradientDrawable()
                border.shape = GradientDrawable.RECTANGLE
                border.setStroke(8, ContextCompat.getColor(itemView.context, R.color.primaryColor))
                rlContainer.alpha = 1.0f
                rlContainer.background = border
                rlContainer.elevation = 10f
            } else {
                rlContainer.alpha = 0.7f
                rlContainer.background = null
                rlContainer.elevation = 0f
            }

            rlContainer.setOnClickListener {
                val clickedPosition = bindingAdapterPosition
                if (clickedPosition != RecyclerView.NO_POSITION &&
                    clickedPosition != callback.getCurrentSelectedFilePosition() &&
                    clickedPosition <= furthestReachedPosition
                ) {
                    onThumbnailClickedListener?.onThumbnailClicked(clickedPosition)
                }
            }

            ivCross.setOnClickListener {
                val currentPosition = bindingAdapterPosition
                if (currentPosition != RecyclerView.NO_POSITION) {
                    onThumbnailDeletedListener?.onThumbnailDeleted(currentPosition)
                }
            }
        }

        private fun fileTypeIcon(
            mimeType: String,
            path: String,
        ): Drawable? {
            val icon = if (isAudioFile(mimeType, path)) R.drawable.ic_audio_file else R.drawable.ic_video_file
            return AppCompatResources.getDrawable(itemView.context, icon)?.mutate()?.apply {
                setTint(ContextCompat.getColor(itemView.context, R.color.primaryColor))
            }
        }
    }

    /**
     * Callback used to get the current selected file position
     */
    internal fun interface Callback {
        fun getCurrentSelectedFilePosition(): Int
    }

    /**
     * Interface to listen to thumbnail delete events
     */
    fun interface OnThumbnailDeletedListener {
        fun onThumbnailDeleted(position: Int)
    }

    /**
     * Interface to listen to thumbnail click events
     */
    fun interface OnThumbnailClickedListener {
        fun onThumbnailClicked(position: Int)
    }
}
