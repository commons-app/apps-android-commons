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
     * without a hardware VP8 encoder. It stops when the coroutine is cancelled, and fails with
     * [ConversionStalledException] when it stops moving for [STALL_LIMIT_MS]. When it fails or is
     * cancelled, the half-written [target] is deleted.
     *
     * @param trim the part of the video to keep, or null for all of it
     * @param onProgress called with how much of the video is converted, from 0 to 1, each time it
     * moves by at least 1%
     * @throws java.io.IOException when the file cannot be read or this phone cannot encode it
     * or [trim] leaves too little of the video
     */
    suspend fun convert(
        source: Uri,
        target: File,
        trim: TrimRange? = null,
        onProgress: (Float) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        var converted = false
        try {
            VideoPipeline(context, source, trim).use { video ->
                AudioPipeline.open(context, source, video.trim).use { audio ->
                    val muxer = WebmMuxer(target, hasAudio = audio != null)
                    val watch = StallWatch()
                    try {
                        runWatched(watch, unblock = video::abort) {
                            pump(video, audio, muxer, watch, onProgress)
                        }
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
        watch: StallWatch,
        onProgress: (Float) -> Unit,
    ) {
        var reported = -1
        var position = -1L
        while (!video.isDone) {
            ensureActive()
            video.step(muxer)
            if (audio != null && !audio.isDone && audio.lastTimeUs <= video.lastTimeUs + AUDIO_LEAD_US) {
                audio.step(muxer)
            }
            val reached = video.lastTimeUs + video.skippedFrames + (audio?.lastTimeUs ?: 0L)
            position = checkMoving(watch, position, reached)
            reported = report(video, audio, reported, onProgress)
        }
        while (audio != null && !audio.isDone) {
            ensureActive()
            audio.step(muxer)
            position = checkMoving(watch, position, video.lastTimeUs + audio.lastTimeUs)
            reported = report(video, audio, reported, onProgress)
        }
        muxer.finish()
    }

    /**
     * Tells [watch] when [newPosition] has moved on from [position], and fails when nothing has
     * moved for too long.
     *
     * @return the position to compare with next time
     */
    private fun checkMoving(
        watch: StallWatch,
        position: Long,
        newPosition: Long,
    ): Long {
        if (newPosition != position) {
            watch.moved()
        } else if (watch.isStalled()) {
            throw ConversionStalledException()
        }
        return newPosition
    }

    /**
     * Calls [onProgress] when the conversion has moved by at least 1% since [reported].
     *
     * @return the percentage reported so far
     */
    private fun report(
        video: VideoPipeline,
        audio: AudioPipeline?,
        reported: Int,
        onProgress: (Float) -> Unit,
    ): Int {
        val duration = video.durationUs
        val percent =
            convertedPercent(
                durationUs = duration,
                pictureUs = if (video.isDone) duration else video.lastTimeUs,
                soundUs = audio?.let { if (it.isDone) duration else it.lastTimeUs },
            ) ?: return reported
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
