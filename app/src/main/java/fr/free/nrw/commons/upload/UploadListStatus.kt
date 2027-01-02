package fr.free.nrw.commons.upload

import android.content.Context
import android.text.format.Formatter
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.upload.worker.uploadErrorMessage

/**
 * The line under an upload in the Pending list: what it is doing and how far it is. A paused
 * upload that already sent part of the file says that it goes on from there.
 */
internal fun pendingStatusText(
    context: Context,
    contribution: Contribution,
): String {
    val percent = uploadedPercent(contribution.transferred, contribution.dataLength)
    return when (contribution.state) {
        Contribution.STATE_METADATA_PENDING -> context.getString(R.string.upload_metadata_pending)
        Contribution.STATE_PAUSED ->
            savedPartPercent(contribution)
                ?.let { context.getString(R.string.upload_list_paused_at, it) }
                ?: context.getString(R.string.paused)
        Contribution.STATE_IN_PROGRESS ->
            if (contribution.transferred > 0) {
                context.getString(
                    R.string.upload_list_uploading,
                    percent,
                    Formatter.formatShortFileSize(context, contribution.transferred),
                    Formatter.formatShortFileSize(context, contribution.dataLength),
                )
            } else {
                context.getString(R.string.contribution_state_starting)
            }
        else -> context.getString(R.string.contribution_state_queued)
    }
}

/**
 * How far an upload got, in percent, when it goes on from the part already sent, or null when it
 * starts again from the beginning.
 */
internal fun savedPartPercent(contribution: Contribution): Int? {
    val percent = uploadedPercent(contribution.transferred, contribution.dataLength)
    return percent.takeIf { contribution.chunkInfo != null && percent > 0 }
}

/**
 * The text under an upload in the Failed list: why it failed and, when Retry will go on from the
 * part already sent, how far it got.
 */
internal fun failedStatusText(
    context: Context,
    contribution: Contribution,
): String {
    val reason =
        uploadErrorMessage(context, contribution.errorInfo)
            ?: context.getString(R.string.contribution_state_failed)
    val percent = retryContinuesFrom(contribution)
    return if (percent != null) {
        reason + "\n" + context.getString(R.string.upload_list_stopped_at, percent)
    } else {
        reason
    }
}

/**
 * How far a failed upload got, in percent, when Retry goes on from there, or null when Retry starts
 * again from the beginning. Retry keeps the sent part only when the upload has a saved reason and
 * its chunks.
 */
internal fun retryContinuesFrom(contribution: Contribution): Int? {
    val percent = uploadedPercent(contribution.transferred, contribution.dataLength)
    val continues = contribution.errorInfo != null && contribution.chunkInfo != null && percent > 0
    return percent.takeIf { continues }
}

/** How much of the file is sent, from 0 to 100 */
internal fun uploadedPercent(
    transferred: Long,
    total: Long,
): Int = if (total <= 0) 0 else (transferred * PERCENT / total).coerceIn(0, PERCENT).toInt()

private const val PERCENT = 100L

/**
 * How many uploads are left, above the Pending list, e.g. "1 upload left" or "3 uploads left",
 * in the user's language. It counts paused and queued uploads too, so it does not say "uploading".
 */
internal fun uploadsLeftText(
    context: Context,
    count: Int,
): String = context.resources.getQuantityString(R.plurals.uploads_left, count, count)
