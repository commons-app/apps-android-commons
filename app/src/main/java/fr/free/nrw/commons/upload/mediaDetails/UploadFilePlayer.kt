package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.annotation.VisibleForTesting
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.media.MediaDetailPlayer
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import fr.free.nrw.commons.wikidata.model.gallery.MediaDerivative
import okhttp3.OkHttpClient
import java.io.File

// How often the played part of the waveform is updated
private const val PROGRESS_UPDATE_MS = 200L

/**
 * Plays the audio or video file on the upload screen after the user taps Play. Reuses the player
 * of the media details screen. The player is only made when Play is tapped. It pauses when the user
 * leaves the app and is released when the screen closes.
 */
internal class UploadFilePlayer(
    private val contextProvider: () -> Context,
    private val bindingProvider: () -> FragmentUploadMediaDetailFragmentBinding?,
    private val httpClientProvider: () -> OkHttpClient,
) : DefaultLifecycleObserver {
    private var player: MediaDetailPlayer? = null

    /**
     * Plays a video in place of its frame or icon. A sound keeps its waveform or icon, with one
     * row of controls under it.
     *
     * @param path The app copy of the file
     * @param isAudio True for a sound
     */
    fun play(
        path: String,
        mimeType: String,
        isAudio: Boolean,
    ) {
        val binding = bindingProvider() ?: return
        val player =
            player ?: MediaDetailPlayer(contextProvider(), httpClientProvider(), ::onCannotPlay)
                .also { player = it }
        binding.btnPlayFile.visibility = View.GONE
        val playerView =
            if (isAudio) {
                binding.putSoundControlsUnderPreview()
                binding.pvSoundPlayer
            } else {
                binding.ivFileType.visibility = View.GONE
                binding.ivVideoFrame.visibility = View.GONE
                binding.fillFilePreviewSpace(true)
                // There is only one source, the file itself, so there is no quality to choose
                binding.pvFilePlayer.findViewById<View>(R.id.mediaDetailMediaQualityButton)?.visibility = View.GONE
                binding.pvFilePlayer
            }
        playerView.visibility = View.VISIBLE
        player.play(MediaDerivative(Uri.fromFile(File(path)).toString(), mimeType), playerView)
        if (isAudio) {
            playerView.player?.addListener(soundProgressListener)
        }
    }

    /**
     * Puts the row of sound controls under the waveform, or under the icon when Android could not
     * read the waveform. The icon is taller than the waveform.
     */
    private fun FragmentUploadMediaDetailFragmentBinding.putSoundControlsUnderPreview() {
        val above =
            if (ivAudioWaveform.visibility == View.VISIBLE) R.dimen.upload_waveform_height else R.dimen.big_height
        pvSoundPlayer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = root.resources.getDimensionPixelSize(above)
        }
    }

    /** Turns the played part of the waveform blue, a few times a second while the sound plays. */
    private val showSoundProgress =
        object : Runnable {
            override fun run() {
                val binding = bindingProvider() ?: return
                val player = binding.pvSoundPlayer.player ?: return
                if (player.duration > 0) {
                    binding.ivAudioWaveform.playedFraction = player.currentPosition.toFloat() / player.duration
                }
                if (player.isPlaying) {
                    binding.ivAudioWaveform.postDelayed(this, PROGRESS_UPDATE_MS)
                }
            }
        }

    /** Starts or stops [showSoundProgress], and catches the user moving the seek bar while paused */
    private val soundProgressListener =
        object : Player.Listener {
            override fun onEvents(
                player: Player,
                events: Player.Events,
            ) {
                if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_POSITION_DISCONTINUITY)) {
                    bindingProvider()?.ivAudioWaveform?.let {
                        it.removeCallbacks(showSoundProgress)
                        it.post(showSoundProgress)
                    }
                }
            }
        }

    fun pause() {
        player?.pause()
    }

    override fun onPause(owner: LifecycleOwner) {
        pause()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        release()
    }

    fun release() {
        player?.release()
        player = null
        bindingProvider()?.let {
            it.ivAudioWaveform.removeCallbacks(showSoundProgress)
            it.pvFilePlayer.player = null
            it.pvSoundPlayer.player = null
        }
    }

    /**
     * Puts the frame or icon back when the phone cannot play the file, for example Theora or MIDI.
     * The waveform is hidden too, so nothing looks playable next to the message.
     */
    @VisibleForTesting
    internal fun onCannotPlay() {
        release()
        val binding = bindingProvider() ?: return
        binding.pvFilePlayer.visibility = View.GONE
        binding.pvSoundPlayer.visibility = View.GONE
        binding.ivAudioWaveform.visibility = View.GONE
        val hasFrame = binding.ivVideoFrame.drawable != null
        if (hasFrame) {
            binding.ivVideoFrame.visibility = View.VISIBLE
        } else {
            binding.ivFileType.visibility = View.VISIBLE
        }
        binding.fillFilePreviewSpace(hasFrame)
        showLongToast(contextProvider(), R.string.upload_cannot_play_file)
    }
}
