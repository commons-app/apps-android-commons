package fr.free.nrw.commons.upload

import android.content.Context
import android.text.format.Formatter
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.Contribution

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
            if (contribution.chunkInfo != null && percent > 0) {
                context.getString(R.string.upload_list_paused_at, percent)
            } else {
                context.getString(R.string.paused)
            }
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

/** How much of the file is sent, from 0 to 100 */
internal fun uploadedPercent(
    transferred: Long,
    total: Long,
): Int = if (total <= 0) 0 else (transferred * PERCENT / total).coerceIn(0, PERCENT).toInt()

private const val PERCENT = 100L
