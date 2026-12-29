package fr.free.nrw.commons.upload.mediaDetails

import android.app.Dialog
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.DialogTrimVideoBinding
import fr.free.nrw.commons.upload.conversion.MIN_TRIM_MS
import fr.free.nrw.commons.upload.conversion.TrimRange
import fr.free.nrw.commons.upload.conversion.canTrim
import fr.free.nrw.commons.upload.conversion.readTrimmableDurationMs
import fr.free.nrw.commons.upload.conversion.selectedTrim
import fr.free.nrw.commons.upload.conversion.shownTenths
import fr.free.nrw.commons.upload.conversion.sliderValues
import fr.free.nrw.commons.upload.conversion.withTenth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val ARG_VIDEO = "video"
private const val ARG_START_US = "start_us"
private const val ARG_END_US = "end_us"
private const val MILLIS_PER_SECOND = 1000L
private const val TENTHS_PER_SECOND = 10L

private fun formatTime(tenths: Long): String =
    withTenth(DateUtils.formatElapsedTime(tenths / TENTHS_PER_SECOND), tenths, Locale.getDefault())

/**
 * Lets the user choose the part of a video to keep, with a preview of the original video. The
 * choice is sent as a fragment result, read with [trimFromResult].
 */
class TrimVideoDialogFragment : DialogFragment() {
    private var binding: DialogTrimVideoBinding? = null
    private var player: ExoPlayer? = null

    // 0 until the length of the video is read, or when the video is too short to trim
    private var durationMs = 0L

    // The thumbs, kept here so they survive the dialog being recreated
    private var chosen: TrimRange? = null

    private val videoUri: Uri get() = requireArguments().getString(ARG_VIDEO)!!.toUri()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        chosen = trimFromResult(savedInstanceState ?: requireArguments())
        // The app's light or dark theme stays, with what Material's slider needs added to it
        val themed = ContextThemeWrapper(requireContext(), R.style.ThemeOverlay_Commons_TrimVideo)
        val views = DialogTrimVideoBinding.inflate(LayoutInflater.from(themed))
        binding = views
        views.rsTrim.setLabelFormatter { formatTime(shownTenths(it.toLong())) }
        views.rsTrim.addOnChangeListener { slider, value, fromUser ->
            if (fromUser) {
                player?.pause()
                player?.seekTo(value.toLong())
                chosen = selectedTrim(slider.values[0], slider.values[1], durationMs)
                showSelection()
            }
        }
        readDuration(views)
        return AlertDialog
            .Builder(requireContext())
            .setTitle(R.string.upload_trim_video)
            .setView(views.root)
            .setPositiveButton(R.string.upload_trim_apply) { _, _ -> send(chosen) }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.upload_trim_reset) { _, _ -> send(null) }
            .create()
    }

    override fun onStart() {
        super.onStart()
        val views = binding ?: return
        player =
            ExoPlayer.Builder(requireContext()).build().also {
                views.pvTrimPreview.player = it
                it.setMediaItem(MediaItem.fromUri(videoUri))
                it.prepare()
                it.seekTo((chosen?.startUs ?: 0L) / MILLIS_PER_SECOND)
            }
        (dialog as? AlertDialog)?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = durationMs > 0
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The dialog stays open through a rotation, so the preview is resized here
        binding?.pvTrimPreview?.updateLayoutParams {
            height = resources.getDimensionPixelSize(R.dimen.upload_trim_preview_height)
        }
    }

    override fun onStop() {
        releasePlayer()
        super.onStop()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        chosen?.let {
            outState.putLong(ARG_START_US, it.startUs)
            outState.putLong(ARG_END_US, it.endUs)
        }
    }

    private fun readDuration(views: DialogTrimVideoBinding) {
        val context = requireContext().applicationContext
        val uri = videoUri
        lifecycleScope.launch {
            val duration =
                withContext(Dispatchers.IO) {
                    readTrimmableDurationMs(context, uri, readSharedVideoInfo(context, uri).durationMs)
                }
            if (duration == null || !canTrim(duration)) {
                views.tvTrimSelection.setText(R.string.upload_trim_too_short)
                return@launch
            }
            durationMs = duration
            with(views.rsTrim) {
                valueFrom = 0f
                valueTo = duration.toFloat()
                values = sliderValues(chosen, duration)
                setMinSeparationValue(MIN_TRIM_MS.toFloat())
                visibility = View.VISIBLE
            }
            showSelection()
            (dialog as? AlertDialog)?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = true
        }
    }

    private fun showSelection() {
        val views = binding ?: return
        val start = shownTenths(views.rsTrim.values[0].toLong())
        val end = shownTenths(views.rsTrim.values[1].toLong())
        // The length is taken from the rounded times, so the three always add up
        views.tvTrimSelection.text =
            getString(R.string.upload_trim_selection, formatTime(start), formatTime(end), formatTime(end - start))
    }

    /** Sends the choice. The preview's decoder is freed first, because the conversion needs one. */
    private fun send(trim: TrimRange?) {
        releasePlayer()
        val result = bundleOf()
        trim?.let {
            result.putLong(ARG_START_US, it.startUs)
            result.putLong(ARG_END_US, it.endUs)
        }
        parentFragmentManager.setFragmentResult(REQUEST_KEY, result)
    }

    private fun releasePlayer() {
        binding?.pvTrimPreview?.player = null
        player?.release()
        player = null
    }

    companion object {
        const val REQUEST_KEY = "trim_video"

        fun newInstance(
            videoUri: Uri,
            trim: TrimRange?,
        ) = TrimVideoDialogFragment().apply {
            arguments =
                bundleOf(ARG_VIDEO to videoUri.toString()).apply {
                    trim?.let {
                        putLong(ARG_START_US, it.startUs)
                        putLong(ARG_END_US, it.endUs)
                    }
                }
        }

        /** The trim in [result], or null for the whole video. */
        fun trimFromResult(result: Bundle): TrimRange? =
            if (result.containsKey(ARG_END_US)) {
                TrimRange(result.getLong(ARG_START_US), result.getLong(ARG_END_US))
            } else {
                null
            }
    }
}
