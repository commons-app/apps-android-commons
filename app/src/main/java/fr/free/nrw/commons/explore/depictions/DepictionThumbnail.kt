package fr.free.nrw.commons.explore.depictions

import android.widget.ImageView
import androidx.annotation.DrawableRes
import coil3.dispose
import coil3.load
import coil3.request.crossfade
import coil3.request.error
import coil3.request.placeholder
import coil3.size.Scale

internal fun ImageView.loadSquareThumbnail(
    url: String?,
    @DrawableRes placeholderRes: Int,
) {
    dispose()
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    if (url.isNullOrBlank() || url == "null") {
        setImageResource(placeholderRes)
        return
    }

    load(url) {
        scale(Scale.FILL)
        crossfade(false)
        placeholder(placeholderRes)
        error(placeholderRes)
        listener(
            onSuccess = { _, _ -> scaleType = ImageView.ScaleType.CENTER_CROP },
            onError = { _, _ -> scaleType = ImageView.ScaleType.CENTER_INSIDE },
        )
    }
}
