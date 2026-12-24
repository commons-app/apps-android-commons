package fr.free.nrw.commons.upload

import android.app.ProgressDialog
import android.content.DialogInterface
import androidx.lifecycle.lifecycleScope
import fr.free.nrw.commons.R
import fr.free.nrw.commons.upload.conversion.ConversionState
import fr.free.nrw.commons.upload.conversion.VideoConversions
import fr.free.nrw.commons.utils.DialogOptions
import fr.free.nrw.commons.utils.DialogUtil.showAlertDialog
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PERCENT = 100

/**
 * Submits the upload once every phone video in it is converted to WebM. While one still converts,
 * a dialog shows how far the conversions are, and the upload starts by itself when they are done.
 * Cancel only stops waiting: the videos go on converting, and the user can tap Upload again.
 */
@Suppress("DEPRECATION") // ProgressDialog, as the rest of the upload screen uses
internal fun UploadActivity.submitWhenVideosAreConverted() {
    val targets = getUploadableFiles().orEmpty().filter { it.convertsFromVideo }.map { it.file }
    if (targets.isEmpty()) {
        presenter!!.handleSubmit()
        return
    }
    val context = applicationContext
    lifecycleScope.launch {
        val job = coroutineContext.job
        var dialog: ProgressDialog? = null
        try {
            val states =
                combine(targets.map { VideoConversions.state(context, it) }) { it.toList() }
                    .onEach { states ->
                        val converting = states.filterIsInstance<ConversionState.Converting>()
                        if (converting.isNotEmpty()) {
                            val waiting =
                                dialog ?: ProgressDialog(this@submitWhenVideosAreConverted).apply {
                                    setCancelable(false)
                                    setButton(DialogInterface.BUTTON_NEGATIVE, getString(R.string.cancel)) { _, _ ->
                                        job.cancel()
                                    }
                                    show()
                                }
                            dialog = waiting
                            waiting.setMessage(getString(R.string.upload_conversion_waiting, overallPercent(states)))
                        }
                    }.first { states -> states.none { it is ConversionState.Converting } }
            dialog?.dismiss()
            if (states.all { it == ConversionState.Done }) {
                // From now on the WebMs may be uploaded, so leaving the screen must not delete them
                isUploadSubmitted = true
                presenter!!.handleSubmit()
            } else {
                showAlertDialog(
                    this@submitWhenVideosAreConverted,
                    DialogOptions(
                        message = getString(R.string.upload_conversion_failed_upload),
                        positiveButtonText = getString(R.string.ok),
                    ),
                )
            }
        } finally {
            dialog?.dismiss()
        }
    }
}

/**
 * Stops converting the videos of an upload that was left, and deletes their WebMs. After Upload
 * was tapped they are kept, because the upload needs them. If that upload never starts after all,
 * the upload worker deletes the unused WebMs a day later, as it does for picture copies.
 */
internal fun UploadActivity.stopVideoConversions() {
    if (isUploadSubmitted) return
    getUploadableFiles().orEmpty().forEach { VideoConversions.discard(applicationContext, it) }
}

/** How far all the conversions are together, from 0 to 100. */
internal fun overallPercent(states: List<ConversionState>): Int {
    val fractions =
        states.map { state ->
            when (state) {
                is ConversionState.Converting -> state.fraction
                else -> 1f
            }
        }
    return (fractions.average() * PERCENT).roundToInt().coerceIn(0, PERCENT)
}
