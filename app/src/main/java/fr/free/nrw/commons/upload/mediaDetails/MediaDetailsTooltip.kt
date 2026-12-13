package fr.free.nrw.commons.upload.mediaDetails

import fr.free.nrw.commons.R

/**
 * The ⓘ help of the media details step for a file of the given type.
 * Pictures and video say "visible or not", audio says "audible or not".
 *
 * @param path The app copy of the file, used to tell a sound-only .webm from a video
 */
internal fun mediaDetailsTooltip(
    mimeType: String?,
    path: String? = null,
): Int =
    when {
        mimeType == null || mimeType.startsWith("image/") -> R.string.media_details_tooltip
        isAudioFile(mimeType, path) -> R.string.media_details_tooltip_audio
        else -> R.string.media_details_tooltip_file
    }
