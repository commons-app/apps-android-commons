package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.content.res.Configuration
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.cardview.widget.CardView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import fr.free.nrw.commons.R

// The share of the height the details card may take, so the file card above it stays usable
private const val DETAILS_SHARE = 0.45f

private fun Configuration.isLandscape() = orientation == Configuration.ORIENTATION_LANDSCAPE

/**
 * The media details card. With [limitHeight], for audio and video in portrait, it leaves room
 * above it and scrolls its content instead. It is not limited in landscape or while the
 * keyboard is open.
 */
class MediaDetailCardView(
    context: Context,
    attrs: AttributeSet?,
) : CardView(context, attrs) {
    var limitHeight = false
        set(value) {
            field = value
            requestLayout()
        }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val typing = ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        val roomToShare = !typing && !resources.configuration.isLandscape()
        val limited = limitHeight && roomToShare && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED
        val height =
            if (limited) {
                val most = (MeasureSpec.getSize(heightMeasureSpec) * DETAILS_SHARE).toInt()
                MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST)
            } else {
                heightMeasureSpec
            }
        super.onMeasure(widthMeasureSpec, height)
    }
}

/**
 * The file card: the preview, then the file's details. In landscape they are side by side. It
 * follows rotation itself, because the upload screen is not recreated then.
 */
class FileCardLayout(
    context: Context,
    attrs: AttributeSet?,
) : LinearLayout(context, attrs) {
    /** Whether the preview takes all the free space, for a video frame or the player. */
    var fillPreview = false
        set(value) {
            field = value
            arrange()
        }

    override fun onFinishInflate() {
        super.onFinishInflate()
        arrange()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        arrange()
    }

    private fun arrange() {
        val preview = getChildAt(0) ?: return
        val details = getChildAt(1) ?: return
        val sideBySide = resources.configuration.isLandscape()
        orientation = if (sideBySide) HORIZONTAL else VERTICAL
        // Landscape has little height, so almost none of it goes to padding
        val side = resources.getDimensionPixelSize(R.dimen.standard_gap)
        val edge = if (sideBySide) resources.getDimensionPixelSize(R.dimen.tiny_gap) else side
        setPadding(side, edge, side, edge)
        preview.updateLayoutParams<LayoutParams> {
            width = if (sideBySide) 0 else ViewGroup.LayoutParams.MATCH_PARENT
            height =
                when {
                    !fillPreview -> ViewGroup.LayoutParams.WRAP_CONTENT
                    sideBySide -> ViewGroup.LayoutParams.MATCH_PARENT
                    else -> 0
                }
            weight = if (sideBySide || fillPreview) 1f else 0f
        }
        details.updateLayoutParams<LayoutParams> {
            width = if (sideBySide) 0 else ViewGroup.LayoutParams.MATCH_PARENT
            weight = if (sideBySide) 1f else 0f
        }
    }
}
