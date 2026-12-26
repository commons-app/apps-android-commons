package fr.free.nrw.commons.upload.conversion

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Writes encoded video and sound into a WebM file.
 *
 * The muxer can only start once the format of every track is known, so samples that arrive
 * earlier wait in memory. Sound is queued and written just before the video that follows it, so
 * the file stays interleaved. The times of each track always go up: encoders sometimes give two
 * frames the same time, which the muxer would refuse.
 */
internal class WebmMuxer(
    target: File,
    hasAudio: Boolean,
) {
    /** Whether to wait for a sound track before starting. Set to false when there is no sound. */
    var expectsAudio = hasAudio
        set(value) {
            field = value
            startIfReady()
        }
    private val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
    private var videoTrack = -1
    private var audioTrack = -1
    private var started = false
    private val waitingVideo = ArrayDeque<Sample>()
    private val waitingAudio = ArrayDeque<Sample>()
    private var lastVideoUs = -1L
    private var lastAudioUs = -1L

    fun setVideoFormat(format: MediaFormat) {
        videoTrack = muxer.addTrack(format)
        startIfReady()
    }

    fun setAudioFormat(format: MediaFormat) {
        audioTrack = muxer.addTrack(format)
        startIfReady()
    }

    fun writeVideo(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
    ) {
        if (started) {
            writeVideoNow(buffer, info)
        } else {
            waitingVideo.addLast(Sample.copyOf(buffer, info))
        }
    }

    fun writeAudio(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
    ) {
        waitingAudio.addLast(Sample.copyOf(buffer, info))
    }

    /** Writes everything still waiting and closes the file. */
    fun finish() {
        if (!started) {
            // The sound never gave a format; keep the video rather than nothing
            check(videoTrack >= 0) { "No video was encoded" }
            start()
        }
        while (waitingAudio.isNotEmpty()) {
            val sample = waitingAudio.removeFirst()
            write(audioTrack, sample.data, sample.info)
        }
        muxer.stop()
    }

    fun release() = muxer.release()

    private fun startIfReady() {
        val tracksKnown = videoTrack >= 0 && (!expectsAudio || audioTrack >= 0)
        if (!started && tracksKnown) {
            start()
        }
    }

    private fun start() {
        muxer.start()
        started = true
        while (waitingVideo.isNotEmpty()) {
            val sample = waitingVideo.removeFirst()
            writeVideoNow(sample.data, sample.info)
        }
    }

    private fun writeVideoNow(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
    ) {
        while (waitingAudio.isNotEmpty() && waitingAudio.first().info.presentationTimeUs <= info.presentationTimeUs) {
            val sample = waitingAudio.removeFirst()
            write(audioTrack, sample.data, sample.info)
        }
        write(videoTrack, buffer, info)
    }

    private fun write(
        track: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
    ) {
        if (track < 0) {
            return
        }
        val isVideo = track == videoTrack
        val last = if (isVideo) lastVideoUs else lastAudioUs
        val time = maxOf(info.presentationTimeUs, last + 1)
        info.set(info.offset, info.size, time, info.flags)
        muxer.writeSampleData(track, buffer, info)
        if (isVideo) lastVideoUs = time else lastAudioUs = time
    }

    /** An encoded sample copied out of the encoder, to be written later. */
    private class Sample(
        val data: ByteBuffer,
        val info: MediaCodec.BufferInfo,
    ) {
        companion object {
            fun copyOf(
                buffer: ByteBuffer,
                info: MediaCodec.BufferInfo,
            ): Sample {
                val source = buffer.duplicate()
                source.position(info.offset)
                source.limit(info.offset + info.size)
                val copy = ByteBuffer.allocate(info.size).put(source)
                copy.flip()
                val copyInfo = MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) }
                return Sample(copy, copyInfo)
            }
        }
    }
}
