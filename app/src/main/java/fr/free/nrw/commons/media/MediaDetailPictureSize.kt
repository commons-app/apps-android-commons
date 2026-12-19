package fr.free.nrw.commons.media

import android.os.Bundle
import android.util.Size

private const val PICTURE_SIZE_KEY = "pictureSize"

private const val PICTURE_FILENAME_KEY = "pictureFilename"

/** Saves the size of the picture shown, for [restorePictureSize] after a recreate. */
internal fun MediaDetailFragment.savePictureSize(outState: Bundle) {
    // The picture may not have loaded again since the last recreate
    val size =
        if (cachedImageWidth > 0 && cachedImageHeight > 0) {
            Size(cachedImageWidth, cachedImageHeight)
        } else {
            restoredPictureSize
        } ?: return
    outState.putSize(PICTURE_SIZE_KEY, size)
    outState.putString(PICTURE_FILENAME_KEY, media?.filename ?: restoredPictureFilename)
}

/** Reads back what [savePictureSize] saved. */
internal fun MediaDetailFragment.restorePictureSize(savedState: Bundle) {
    restoredPictureSize = savedState.getSize(PICTURE_SIZE_KEY)
    restoredPictureFilename = savedState.getString(PICTURE_FILENAME_KEY)
}

/**
 * Gives the picture area the height it had before the recreate, so the details don't move down
 * when the picture arrives. A size saved for another file is dropped.
 *
 * @param scrollWidth the current width of the scrollView
 */
internal fun MediaDetailFragment.keepPictureSpace(scrollWidth: Int) {
    if (restoredPictureFilename != media?.filename) {
        restoredPictureSize = null
    }
    if (restoredPictureSize != null && scrollWidth > 0) {
        frameLayoutHeight = binding.mediaDetailFrameLayout.measuredHeight
        updateAspectRatio(scrollWidth)
    }
}
