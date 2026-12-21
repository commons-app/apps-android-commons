package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaCodecList
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

// How far the sound may run ahead of the video, so little of it waits in memory
private const val AUDIO_LEAD_US = 1_000_000L
private const val PERCENT = 100

/**
 * Converts a video, such as an MP4 recorded by the phone's camera, to a WebM file with VP8 video
 * and Opus sound, which Commons accepts. Only Android's own media APIs are used.
 *
 * The video keeps its size (it is only shrunk above [MAX_VP8_SIDE] pixels, for example 4K, which
 * the VP8 encoder cannot take), since Commons makes smaller copies itself. Phone videos stored
 * sideways come out upright.
 */
class WebmConverter(
    private val context: Context,
) {
    /**
     * Converts [source] into [target]. This can take longer than the video itself on phones
     * without a hardware VP8 encoder. It stops when the coroutine is cancelled. When it fails or
     * is cancelled, the half-written [target] is deleted.
     *
     * @param onProgress called with how much of the video is converted, from 0 to 1, each time it
     * moves by at least 1%
     * @throws java.io.IOException when the file cannot be read or this phone cannot encode it
     */
    suspend fun convert(
        source: Uri,
        target: File,
        onProgress: (Float) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        var converted = false
        try {
            VideoPipeline(context, source).use { video ->
                AudioPipeline.open(context, source).use { audio ->
                    val muxer = WebmMuxer(target, hasAudio = audio != null)
                    try {
                        pump(video, audio, muxer, onProgress)
                    } finally {
                        muxer.release()
                    }
                }
            }
            onProgress(1f)
            converted = true
        } finally {
            if (!converted) {
                target.delete()
            }
        }
    }

    /** Runs video and sound through to the muxer, keeping the sound close to the video. */
    private fun CoroutineScope.pump(
        video: VideoPipeline,
        audio: AudioPipeline?,
        muxer: WebmMuxer,
        onProgress: (Float) -> Unit,
    ) {
        var reported = -1
        while (!video.isDone) {
            ensureActive()
            video.step(muxer)
            if (audio != null && !audio.isDone && audio.lastTimeUs <= video.lastTimeUs + AUDIO_LEAD_US) {
                audio.step(muxer)
            }
            reported = report(video, reported, onProgress)
        }
        while (audio != null && !audio.isDone) {
            ensureActive()
            audio.step(muxer)
        }
        muxer.finish()
    }

    private fun report(
        video: VideoPipeline,
        reported: Int,
        onProgress: (Float) -> Unit,
    ): Int {
        if (video.durationUs <= 0) {
            return reported
        }
        val percent = (video.lastTimeUs * PERCENT / video.durationUs).toInt().coerceIn(0, PERCENT - 1)
        if (percent > reported) {
            onProgress(percent / PERCENT.toFloat())
        }
        return maxOf(percent, reported)
    }

    companion object {
        /**
         * Whether this phone can convert videos: the Opus encoder needs Android 10, and both
         * encoders must be present.
         */
        fun isSupported(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                hasEncoder(MediaFormat.MIMETYPE_VIDEO_VP8) &&
                hasEncoder(MediaFormat.MIMETYPE_AUDIO_OPUS)

        private fun hasEncoder(mime: String): Boolean =
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
    }
}
