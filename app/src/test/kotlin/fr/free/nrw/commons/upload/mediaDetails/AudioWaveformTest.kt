package fr.free.nrw.commons.upload.mediaDetails

import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class AudioWaveformTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun readWaveformReturnsNullForAFileThatIsNotSound() {
        val file = folder.newFile("notes.ogg").apply { writeText("not a sound") }

        assertNull(readWaveform(file.path))
    }

    @Test
    fun readWaveformReturnsNullForAMissingFile() {
        assertNull(readWaveform(folder.root.resolve("missing.ogg").path))
    }

    @Test
    fun barAtSplitsTheFileIntoEqualParts() {
        assertEquals(0, barAt(0, 1_000, 60))
        assertEquals(1, barAt(1_000, 1_000, 60))
        assertEquals(29, barAt(29_999, 1_000, 60))
    }

    @Test
    fun barAtKeepsSoundPastTheEndInTheLastBar() {
        assertEquals(59, barAt(75_000, 1_000, 60))
    }

    @Test
    fun barAtUsesTheFirstBarForAVeryShortFile() {
        assertEquals(0, barAt(5, 0, 60))
    }

    @Test
    fun loudestSampleReadsSixteenBitSound() {
        val buffer = sixteenBitSound(100, -16_384, 2_000)

        assertEquals(0.5f, loudestSample(buffer, isFloat = false), 0.001f)
    }

    @Test
    fun loudestSampleReadsFloatSound() {
        val buffer =
            ByteBuffer.allocate(3 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
                putFloat(0.1f)
                putFloat(-0.8f)
                putFloat(0.3f)
                flip()
            }

        assertEquals(0.8f, loudestSample(buffer, isFloat = true), 0.001f)
    }

    @Test
    fun loudestSampleOnlyReadsTheDecodedPart() {
        val buffer = sixteenBitSound(32_767, 100, 200)
        // Skips the first, loudest sample, like a decoder buffer with an offset
        buffer.position(Short.SIZE_BYTES)

        assertEquals(200f / Short.MAX_VALUE, loudestSample(buffer, isFloat = false), 0.001f)
    }

    @Test
    fun loudestSampleOfSilenceIsZero() {
        assertEquals(0f, loudestSample(sixteenBitSound(0, 0, 0), isFloat = false), 0f)
    }

    @Test
    fun scaleToLoudestMakesTheLoudestBarReachTheTop() {
        val scaled = scaleToLoudest(floatArrayOf(0.1f, 0.4f, 0.2f))

        assertArrayEquals(floatArrayOf(0.25f, 1f, 0.5f), scaled, 0.001f)
    }

    @Test
    fun scaleToLoudestKeepsAnAlmostSilentFileAlmostFlat() {
        val scaled = scaleToLoudest(floatArrayOf(0.01f, 0.02f))

        assertArrayEquals(floatArrayOf(0.1f, 0.2f), scaled, 0.001f)
    }

    @Test
    fun scaleToLoudestKeepsSilenceFlat() {
        assertArrayEquals(floatArrayOf(0f, 0f), scaleToLoudest(floatArrayOf(0f, 0f)), 0f)
    }

    @Test
    fun addPeaksSplitsAPieceThatCoversTwoBars() {
        // 4 samples a second, so each sample is 250 ms. Bars are 500 ms, so the piece covers 2 bars.
        val peaks = FloatArray(4)
        val layout = SoundLayout(isFloat = false, channels = 1, sampleRate = 4)

        addPeaks(peaks, sixteenBitSound(100, 200, 300, 400), startUs = 0, barUs = 500_000, layout = layout)

        assertEquals(200f / Short.MAX_VALUE, peaks[0], 0.001f)
        assertEquals(400f / Short.MAX_VALUE, peaks[1], 0.001f)
        assertEquals(0f, peaks[2], 0f)
    }

    @Test
    fun addPeaksStartsAtTheTimeOfThePiece() {
        val peaks = FloatArray(4)
        val layout = SoundLayout(isFloat = false, channels = 1, sampleRate = 4)

        addPeaks(peaks, sixteenBitSound(100, 200), startUs = 1_000_000, barUs = 500_000, layout = layout)

        assertEquals(0f, peaks[0], 0f)
        assertEquals(0f, peaks[1], 0f)
        assertEquals(200f / Short.MAX_VALUE, peaks[2], 0.001f)
    }

    @Test
    fun addPeaksKeepsBothChannelsOfAFrameTogether() {
        // Stereo: each frame is a left and a right sample
        val peaks = FloatArray(2)
        val layout = SoundLayout(isFloat = false, channels = 2, sampleRate = 2)

        addPeaks(peaks, sixteenBitSound(10, 500, 20, 30), startUs = 0, barUs = 500_000, layout = layout)

        assertEquals(500f / Short.MAX_VALUE, peaks[0], 0.001f)
        assertEquals(30f / Short.MAX_VALUE, peaks[1], 0.001f)
    }

    @Test
    fun addPeaksPutsSoundPastTheEndInTheLastBar() {
        val peaks = FloatArray(2)
        val layout = SoundLayout(isFloat = false, channels = 1, sampleRate = 4)

        addPeaks(peaks, sixteenBitSound(100, 900), startUs = 2_000_000, barUs = 500_000, layout = layout)

        assertEquals(900f / Short.MAX_VALUE, peaks[1], 0.001f)
    }

    private fun sixteenBitSound(vararg samples: Int): ByteBuffer =
        ByteBuffer.allocate(samples.size * Short.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
            samples.forEach { putShort(it.toShort()) }
            flip()
        }
}
