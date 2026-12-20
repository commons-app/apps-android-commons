@file:Suppress("TooManyFunctions")

package fr.free.nrw.commons.media

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import coil3.Image
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.asImage
import coil3.dispose
import coil3.load
import coil3.request.Disposable
import coil3.request.ImageRequest
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.MediaType
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentMediaDetailBinding
import fr.free.nrw.commons.detailImageUrl
import fr.free.nrw.commons.media.MediaDetailFragment.Companion.DEFAULT_IMAGE_BACKGROUND_COLOR
import fr.free.nrw.commons.utils.handleWebUrl
import io.reactivex.disposables.Disposables

private const val IMAGE_BACKGROUND_COLOR_KEY = "image_background_color"
private const val SVG_MIME_TYPE = "image/svg+xml"

private class DetailImageLoad {
    var thumbnail: Image? = null
    var thumbnailFinished = false
    var fullFinished = false
    var fullSucceeded = false
    var thumbnailRequest: Disposable? = null
}

/** Opens the full-size image. */
internal fun MediaDetailFragment.launchZoomActivity(view: View) {
    val currentMedia = media ?: return
    val imageUrl = currentMedia.imageUrl?.takeIf { it.isNotBlank() } ?: return
    val ctx: Context = view.context
    val zoomableIntent = Intent(ctx, ZoomableActivity::class.java)
    val thumbUrl = currentMedia.thumbUrl
    if (currentMedia.mimeType.equals(SVG_MIME_TYPE, ignoreCase = true)) {
        zoomableIntent.setData(Uri.parse(thumbUrl?.takeIf { it.isNotBlank() } ?: imageUrl))
        zoomableIntent.putExtra(
            ZoomableActivity.ZoomableActivityConstants.SVG_FILE_NAME,
            currentMedia.filename,
        )
        zoomableIntent.putExtra(
            ZoomableActivity.ZoomableActivityConstants.SVG_HAS_PREVIEW,
            !thumbUrl.isNullOrBlank(),
        )
    } else {
        zoomableIntent.setData(Uri.parse(imageUrl))
    }
    zoomableIntent.putExtra(
        ZoomableActivity.ZoomableActivityConstants.ORIGIN,
        "MediaDetails",
    )

    val backgroundColor: Int = imageBackgroundColor
    if (backgroundColor != DEFAULT_IMAGE_BACKGROUND_COLOR) {
        zoomableIntent.putExtra(
            ZoomableActivity.ZoomableActivityConstants.PHOTO_BACKGROUND_COLOR,
            backgroundColor,
        )
    }

    ctx.startActivity(zoomableIntent)
}

/**
 * The imageSpacer is basically a transparent overlay for the ImageView
 * which holds the image to be displayed( moreover this image is out of
 * the scroll view )
 *
 *
 * If the image is sufficiently large i.e. the image height extends the view height, we reduce
 * the height and change the width to maintain the aspect ratio, otherwise image takes up the
 * total possible width and height is adjusted accordingly.
 *
 * @param scrollWidth the current width of the scrollView
 */
internal fun MediaDetailFragment.updateAspectRatio(scrollWidth: Int) {
    val currentBinding = currentBinding ?: return
    if (scrollWidth <= 0 || frameLayoutHeight <= minimumHeightOfMetadata) return
    val width =
        mediaDetailPlayer.selected?.width()
            ?: cachedImageWidth.takeIf { it > 0 }
            ?: restoredPictureSize?.width
            ?: 0
    val height =
        mediaDetailPlayer.selected?.height()
            ?: cachedImageHeight.takeIf { it > 0 }
            ?: restoredPictureSize?.height
            ?: 0
    if (width > 0 && height > 0) {
        var finalHeight: Int = (scrollWidth * height) / width
        val params: ViewGroup.LayoutParams = currentBinding.mediaDetailMediaContainer.layoutParams
        val spacerParams: ViewGroup.LayoutParams =
            currentBinding.mediaDetailImageViewSpacer.layoutParams
        params.width = scrollWidth
        if (finalHeight > frameLayoutHeight - minimumHeightOfMetadata) {
            // Adjust the height and width of image.

            val temp: Int = frameLayoutHeight - minimumHeightOfMetadata
            params.width = (scrollWidth * temp) / finalHeight
            finalHeight = temp
        }
        params.height = finalHeight
        spacerParams.height = finalHeight
        currentBinding.mediaDetailMediaContainer.layoutParams = params
        currentBinding.mediaDetailImageViewSpacer.layoutParams = spacerParams
    }
}

/**
 * Uses two image sources.
 * - low resolution thumbnail is shown initially
 * - when the high resolution image is available, it replaces the low resolution image
 */
internal fun MediaDetailFragment.setupImageView(media: Media? = this.media) {
    val currentBinding = currentBinding ?: return
    val imageBackgroundColor: Int =
        if (this.media == null) DEFAULT_IMAGE_BACKGROUND_COLOR else imageBackgroundColor
    if (imageBackgroundColor != DEFAULT_IMAGE_BACKGROUND_COLOR) {
        currentBinding.mediaDetailImageView.setBackgroundColor(imageBackgroundColor)
    }

    val imageView = currentBinding.mediaDetailImageView
    (imageView.getTag(R.id.mediaDetailImageView) as? DetailImageLoad)?.thumbnailRequest?.dispose()
    imageView.dispose()
    imageView.setImageResource(R.drawable.image_placeholder)
    val load = DetailImageLoad()
    imageView.setTag(R.id.mediaDetailImageView, load)
    viewDisposables.add(Disposables.fromAction { load.thumbnailRequest?.dispose() })
    currentBinding.mediaDetailImageProgressBar.visibility = View.VISIBLE

    val fullImageUrl = media?.detailImageUrl()
    val thumbnailUrl = media?.thumbUrl
    if (!thumbnailUrl.isNullOrBlank() && thumbnailUrl != fullImageUrl) {
        val targetSize = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val request =
            ImageRequest
                .Builder(imageView.context)
                .data(thumbnailUrl)
                .size(targetSize)
                .listener(
                    onSuccess = { _, result ->
                        if (isCurrentImageLoad(currentBinding, load)) {
                            load.thumbnailFinished = true
                            if (!load.fullSucceeded) {
                                load.thumbnail = result.image
                                imageView.setImageDrawable(result.image.asDrawable(resources))
                                onImageLoadSuccess(result.image.width, result.image.height)
                            }
                        }
                    },
                    onError = { _, _ ->
                        if (isCurrentImageLoad(currentBinding, load)) {
                            load.thumbnailFinished = true
                            if (load.fullFinished && !load.fullSucceeded) {
                                onFullImageError(preserveThumbnail = false)
                            }
                        }
                    },
                ).build()
        load.thumbnailRequest = SingletonImageLoader.get(imageView.context).enqueue(request)
    } else {
        load.thumbnailFinished = true
    }
    loadFullResolutionImage(currentBinding, load, fullImageUrl)
}

private fun MediaDetailFragment.isCurrentImageLoad(
    originalBinding: FragmentMediaDetailBinding,
    load: DetailImageLoad,
): Boolean =
    currentBinding === originalBinding &&
        originalBinding.mediaDetailImageView.getTag(R.id.mediaDetailImageView) === load

private fun MediaDetailFragment.loadFullResolutionImage(
    originalBinding: FragmentMediaDetailBinding,
    load: DetailImageLoad,
    imageUrl: String?,
) {
    if (!isCurrentImageLoad(originalBinding, load)) return
    if (imageUrl.isNullOrBlank()) {
        load.fullFinished = true
        if (load.thumbnailFinished) {
            onFullImageError(preserveThumbnail = load.thumbnail != null)
        }
        return
    }

    val imageView = originalBinding.mediaDetailImageView
    val placeholderImage =
        ContextCompat.getDrawable(imageView.context, R.drawable.image_placeholder)?.asImage()
    imageView.load(imageUrl) {
        placeholder { load.thumbnail ?: placeholderImage }
        error { load.thumbnail ?: placeholderImage }
        listener(
            onSuccess = { _, result ->
                if (isCurrentImageLoad(originalBinding, load)) {
                    load.fullFinished = true
                    load.fullSucceeded = true
                    load.thumbnailRequest?.dispose()
                    onImageLoadSuccess(result.image.width, result.image.height)
                }
            },
            onError = { _, _ ->
                if (isCurrentImageLoad(originalBinding, load)) {
                    load.fullFinished = true
                    if (load.thumbnailFinished) {
                        onFullImageError(preserveThumbnail = load.thumbnail != null)
                    }
                }
            },
        )
    }
}

private fun MediaDetailFragment.onImageLoadSuccess(
    width: Int,
    height: Int,
) {
    val currentBinding = currentBinding ?: return
    cachedImageWidth = width.takeIf { it > 0 } ?: 0
    cachedImageHeight = height.takeIf { it > 0 } ?: 0
    currentBinding.mediaDetailImageProgressBar.visibility = View.GONE
    updateAspectRatio(currentBinding.mediaDetailScrollView.width)
}

internal fun MediaDetailFragment.onFullImageError(preserveThumbnail: Boolean) {
    val currentBinding = currentBinding ?: return
    currentBinding.mediaDetailImageProgressBar.visibility = View.GONE
    if (preserveThumbnail) {
        updateAspectRatio(currentBinding.mediaDetailScrollView.width)
    } else {
        revealMediaDetailWithoutImage()
    }
}

/**
 * Sets up the media view based on the media type.
 *
 * For audio and video, a play button and thumbnail are shown until playback starts. Images
 * render without an overlay.
 */
internal fun MediaDetailFragment.setupMediaView(media: Media) {
    // A thumbnail is always shown initially because audio and video have thumbnails.
    setupImageView(media)
    configureFullscreenButton(media.mediaType)

    when (media.mediaType) {
        MediaType.VIDEO,
        MediaType.AUDIO,
        -> showMediaPoster(playButton = true)
        MediaType.IMAGE,
        MediaType.OTHER,
        -> Unit
    }
}

/** Handles clicks on the media view container by starting playback or opening the zoom view. */
internal fun MediaDetailFragment.onMediaClicked() {
    val media = media ?: return

    when (media.mediaType) {
        MediaType.VIDEO,
        MediaType.AUDIO,
        -> prepareMedia()
        MediaType.IMAGE -> launchZoomActivity(binding.mediaDetailImageView)
        MediaType.OTHER -> media.imageUrl?.let { handleWebUrl(requireContext(), Uri.parse(it)) }
    }
}

/** Displays the media poster thumbnail with an optional play button overlay. */
internal fun MediaDetailFragment.showMediaPoster(playButton: Boolean = false) {
    val isAudio = media?.mediaType == MediaType.AUDIO
    val playLabel = if (isAudio) R.string.play_audio else R.string.play_video

    binding.mediaDetailMediaContainer.contentDescription =
        if (playButton) getString(playLabel) else null
    binding.mediaDetailPlayerView.visibility = View.GONE
    binding.mediaDetailPlayButton.visibility = if (playButton) View.VISIBLE else View.GONE
    binding.mediaDetailMediaUnavailable.visibility = View.GONE
    binding.mediaDetailImageView.visibility = View.VISIBLE
}

/** Displays the active media player view in place of the poster thumbnail. */
internal fun MediaDetailFragment.showMediaPlayer() {
    binding.mediaDetailMediaContainer.contentDescription = null
    binding.mediaDetailImageView.visibility = View.GONE
    binding.mediaDetailPlayButton.visibility = View.GONE
    binding.mediaDetailMediaUnavailable.visibility = View.GONE
    binding.mediaDetailPlayerView.visibility = View.VISIBLE
}

/** Displays an unavailable media overlay over the poster thumbnail. */
internal fun MediaDetailFragment.showMediaUnavailable() {
    val isAudio = media?.mediaType == MediaType.AUDIO
    val unavailableLabel =
        if (isAudio) R.string.audio_unavailable else R.string.video_unavailable
    binding.mediaDetailMediaUnavailable.setText(unavailableLabel)
    binding.mediaDetailMediaContainer.contentDescription = getString(unavailableLabel)
    binding.mediaDetailPlayerView.visibility = View.GONE
    binding.mediaDetailPlayButton.visibility = View.GONE
    binding.mediaDetailMediaUnavailable.visibility = View.VISIBLE
    binding.mediaDetailImageView.visibility = View.VISIBLE
}

/**
 * Shows the stored caption when the image never loads.
 * The scroll view stays invisible until an image reports its size, so a 404 would otherwise
 * leave this screen blank.
 */
internal fun MediaDetailFragment.revealMediaDetailWithoutImage(allowRetry: Boolean = true) {
    val currentBinding = this.currentBinding
    val scrollView = currentBinding?.mediaDetailScrollView
    if (currentBinding != null && scrollView != null && scrollView.isAttachedToWindow) {
        val scrollWidth = scrollView.width
        if (scrollWidth <= 0 && allowRetry) {
            scrollView.post { revealMediaDetailWithoutImage(allowRetry = false) }
        } else if (scrollWidth > 0) {
            val height = resources.getDimensionPixelSize(R.dimen.dimen_250)
            val params = currentBinding.mediaDetailMediaContainer.layoutParams
            val spacerParams = currentBinding.mediaDetailImageViewSpacer.layoutParams
            params.width = scrollWidth
            params.height = height
            spacerParams.height = height
            currentBinding.mediaDetailMediaContainer.layoutParams = params
            currentBinding.mediaDetailImageViewSpacer.layoutParams = spacerParams
            scrollView.visibility = View.VISIBLE
        }
    }
}

/**
 * Called when the image background color is changed.
 * You should pass a useable color, not a resource id.
 * @param color
 */
internal fun MediaDetailFragment.onImageBackgroundChanged(color: Int) {
    val currentColor: Int = imageBackgroundColor
    if (currentColor == color) {
        return
    }

    binding.mediaDetailImageView.setBackgroundColor(color)
    imageBackgroundColorPref.edit().putInt(IMAGE_BACKGROUND_COLOR_KEY, color).apply()
}

private val MediaDetailFragment.imageBackgroundColorPref: SharedPreferences
    get() =
        requireContext().getSharedPreferences(
            IMAGE_BACKGROUND_COLOR_KEY + media!!.pageId,
            Context.MODE_PRIVATE,
        )

private val MediaDetailFragment.imageBackgroundColor: Int
    get() {
        val imageBackgroundColorPref: SharedPreferences =
            imageBackgroundColorPref
        return imageBackgroundColorPref.getInt(
            IMAGE_BACKGROUND_COLOR_KEY,
            DEFAULT_IMAGE_BACKGROUND_COLOR,
        )
    }
