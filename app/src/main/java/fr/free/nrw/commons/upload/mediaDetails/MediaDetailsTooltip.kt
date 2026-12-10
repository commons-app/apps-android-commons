package fr.free.nrw.commons.upload.mediaDetails

import fr.free.nrw.commons.R

/**
 * The ⓘ help of the media details step for a file of the given type.
 * Pictures and video say "visible or not", audio says "audible or not".
 */
internal fun mediaDetailsTooltip(mimeType: String?): Int =
    when {
        mimeType == null || mimeType.startsWith("image/") -> R.string.media_details_tooltip
        // .ogg files are audio, some file managers share them with this type
        mimeType.startsWith("audio/") || mimeType == "application/ogg" -> R.string.media_details_tooltip_audio
        else -> R.string.media_details_tooltip_file
    }
