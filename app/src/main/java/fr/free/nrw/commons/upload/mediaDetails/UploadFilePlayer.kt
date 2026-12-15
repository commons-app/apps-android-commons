package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.media.MediaDetailPlayer
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import fr.free.nrw.commons.wikidata.model.gallery.MediaDerivative
import okhttp3.OkHttpClient
import java.io.File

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
     * Plays the file in place of its frame or icon.
     *
     * @param path The app copy of the file
     */
    fun play(
        path: String,
        mimeType: String,
    ) {
        val binding = bindingProvider() ?: return
        val player =
            player ?: MediaDetailPlayer(contextProvider(), httpClientProvider(), ::onCannotPlay)
                .also { player = it }
        binding.ivFileType.visibility = View.GONE
        binding.ivVideoFrame.visibility = View.GONE
        binding.btnPlayFile.visibility = View.GONE
        binding.pvFilePlayer.visibility = View.VISIBLE
        binding.fillFilePreviewSpace(true)
        // There is only one source, the file itself, so there is no quality to choose
        binding.pvFilePlayer.findViewById<View>(R.id.mediaDetailMediaQualityButton)?.visibility = View.GONE
        player.play(MediaDerivative(Uri.fromFile(File(path)).toString(), mimeType), binding.pvFilePlayer)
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
        bindingProvider()?.pvFilePlayer?.player = null
    }

    /** Puts the frame or icon back when the phone cannot play the file, for example Theora or MIDI. */
    private fun onCannotPlay() {
        release()
        val binding = bindingProvider() ?: return
        binding.pvFilePlayer.visibility = View.GONE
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
