package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

// How long to wait for the player before keeping Play, for slow phones or big files
private const val CHECK_TIMEOUT_MS = 10_000L

/**
 * Asks the player whether this phone can play the file, without playing it, so Play can be greyed
 * out before the user taps it. The player opens the file and sets up its decoders, as it does when
 * Play is tapped. Returns true when the player gives no answer in time, so Play stays.
 *
 * Must be called on the main thread, like the player.
 */
internal suspend fun canPlayFile(
    context: Context,
    path: String,
): Boolean =
    withTimeoutOrNull(CHECK_TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            val player = ExoPlayer.Builder(context).build()

            fun finish(canPlay: Boolean) {
                player.release()
                if (continuation.isActive) continuation.resume(canPlay)
            }
            player.addListener(
                object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) {
                            // Ready with nothing to play means no track could be decoded
                            val tracks = player.currentTracks
                            val hasTrack =
                                tracks.isTypeSelected(C.TRACK_TYPE_AUDIO) || tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
                            finish(hasTrack)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) = finish(false)
                },
            )
            continuation.invokeOnCancellation { player.release() }
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            player.prepare()
        }
    } ?: true
