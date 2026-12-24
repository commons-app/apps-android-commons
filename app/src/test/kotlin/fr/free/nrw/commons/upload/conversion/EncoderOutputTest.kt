package fr.free.nrw.commons.upload.conversion

import android.media.MediaCodec
import android.media.MediaFormat
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestCommonsApplication::class)
class EncoderOutputTest {
    private val encoder = mock(MediaCodec::class.java)
    private val info = MediaCodec.BufferInfo()
    private val formats = mutableListOf<MediaFormat>()
    private val samples = mutableListOf<Long>()

    @Test
    fun takesEveryPieceTheEncoderHasReady() {
        // With only the first piece taken, the encoder fills up and stops taking frames
        encoderGives(piece(0, 0), piece(1, 33_000), piece(2, 66_000), TRY_AGAIN)

        val ended = drain()

        assertFalse(ended)
        assertEquals(listOf(0L, 33_000L, 66_000L), samples)
        verify(encoder).releaseOutputBuffer(0, false)
        verify(encoder).releaseOutputBuffer(1, false)
        verify(encoder).releaseOutputBuffer(2, false)
    }

    @Test
    fun waitsOnlyForTheFirstPiece() {
        encoderGives(piece(0, 0), piece(1, 33_000), TRY_AGAIN)

        drain()

        verify(encoder).dequeueOutputBuffer(info, CODEC_WAIT_US)
        verify(encoder, times(2)).dequeueOutputBuffer(info, 0)
    }

    @Test
    fun stopsAtTheLastPiece() {
        encoderGives(piece(0, 0), piece(1, 33_000, MediaCodec.BUFFER_FLAG_END_OF_STREAM), piece(2, 66_000))

        val ended = drain()

        assertTrue(ended)
        assertEquals(listOf(0L, 33_000L), samples)
        verify(encoder, never()).releaseOutputBuffer(eq(2), anyBoolean())
    }

    @Test
    fun passesTheFormatOnAndKeepsGoing() {
        val format = MediaFormat()
        `when`(encoder.outputFormat).thenReturn(format)
        encoderGives(MediaCodec.INFO_OUTPUT_FORMAT_CHANGED, piece(0, 0), TRY_AGAIN)

        drain()

        assertEquals(listOf(format), formats)
        assertEquals(listOf(0L), samples)
    }

    @Test
    fun releasesButDoesNotWriteCodecSetupPieces() {
        encoderGives(piece(0, 0, MediaCodec.BUFFER_FLAG_CODEC_CONFIG), piece(1, 0), TRY_AGAIN)

        drain()

        assertEquals(listOf(0L), samples)
        verify(encoder).releaseOutputBuffer(0, false)
        verify(encoder).releaseOutputBuffer(1, false)
    }

    private fun drain(): Boolean =
        drainEncoderOutput(encoder, info, { formats += it }) { _, sample ->
            samples += sample.presentationTimeUs
        }

    /** Makes the encoder give these, one per call: buffer indexes from [piece], or INFO_ values. */
    private fun encoderGives(vararg outputs: Any) {
        val queue = ArrayDeque(outputs.toList())
        doAnswer { call ->
            when (val next = queue.removeFirst()) {
                is Piece -> {
                    call.getArgument<MediaCodec.BufferInfo>(0).set(0, SIZE, next.timeUs, next.flags)
                    next.index
                }
                else -> next as Int
            }
        }.`when`(encoder).dequeueOutputBuffer(any(), anyLong())
        `when`(encoder.getOutputBuffer(anyInt())).thenReturn(ByteBuffer.allocate(SIZE))
    }

    private fun piece(
        index: Int,
        timeUs: Long,
        flags: Int = 0,
    ) = Piece(index, timeUs, flags)

    private data class Piece(
        val index: Int,
        val timeUs: Long,
        val flags: Int,
    )

    private companion object {
        const val SIZE = 10
        const val TRY_AGAIN = MediaCodec.INFO_TRY_AGAIN_LATER
    }
}
