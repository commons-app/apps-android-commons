package fr.free.nrw.commons.customselector.helper

import android.net.Uri
import fr.free.nrw.commons.customselector.helper.DuplicateImageFinder.Companion.SAMPLE_SIZE
import fr.free.nrw.commons.customselector.model.Image
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import java.util.Random

/**
 * Tests for [DuplicateImageFinder].
 */
class DuplicateImageFinderTest {
    private val uri: Uri = mock(Uri::class.java)

    /**
     * A picture made of 16x16 random gray blocks, different for each seed.
     */
    private fun scene(seed: Long): IntArray {
        val random = Random(seed)
        val blocks = IntArray(16 * 16) { random.nextInt(256) }
        return IntArray(SAMPLE_SIZE * SAMPLE_SIZE) { i ->
            val x = i % SAMPLE_SIZE
            val y = i / SAMPLE_SIZE
            blocks[(y * 16 / SAMPLE_SIZE) * 16 + x * 16 / SAMPLE_SIZE]
        }
    }

    /**
     * The same picture moved a few pixels to the right, like a second shot of the same subject.
     */
    private fun shifted(
        gray: IntArray,
        pixels: Int,
    ): IntArray =
        IntArray(gray.size) { i ->
            val x = i % SAMPLE_SIZE
            val y = i / SAMPLE_SIZE
            gray[y * SAMPLE_SIZE + maxOf(x - pixels, 0)]
        }

    /**
     * The same picture out of focus.
     */
    private fun blurred(gray: IntArray): IntArray =
        IntArray(gray.size) { i ->
            val x = i % SAMPLE_SIZE
            val y = i / SAMPLE_SIZE
            var sum = 0
            var count = 0
            for (dy in -3..3) {
                for (dx in -3..3) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx in 0 until SAMPLE_SIZE && ny in 0 until SAMPLE_SIZE) {
                        sum += gray[ny * SAMPLE_SIZE + nx]
                        count++
                    }
                }
            }
            sum / count
        }

    private fun image(
        id: Long,
        dateTaken: Long,
    ) = Image(id, "image$id.jpg", uri, "/path/image$id.jpg", 1, "Camera", dateTaken = dateTaken)

    private fun hash(gray: IntArray) = DuplicateImageFinder.differenceHash(gray, SAMPLE_SIZE, SAMPLE_SIZE)

    @Test
    fun hashIsCloseForAnotherShotOfTheSameSubject() {
        val original = scene(1)
        assertEquals(0, DuplicateImageFinder.hammingDistance(hash(original), hash(original)))
        assertTrue(
            DuplicateImageFinder.hammingDistance(hash(original), hash(shifted(original, 4))) <=
                DuplicateImageFinder.MAX_HASH_DISTANCE,
        )
        assertTrue(
            DuplicateImageFinder.hammingDistance(hash(original), hash(blurred(original))) <=
                DuplicateImageFinder.MAX_HASH_DISTANCE,
        )
    }

    @Test
    fun hashIsFarForADifferentSubject() {
        assertTrue(
            DuplicateImageFinder.hammingDistance(hash(scene(1)), hash(scene(2))) >
                DuplicateImageFinder.MAX_HASH_DISTANCE,
        )
    }

    @Test
    fun blurredPictureIsLessSharp() {
        val original = scene(1)
        assertTrue(
            DuplicateImageFinder.sharpness(blurred(original), SAMPLE_SIZE, SAMPLE_SIZE) <
                DuplicateImageFinder.sharpness(original, SAMPLE_SIZE, SAMPLE_SIZE),
        )
    }

    @Test
    fun onlyTheSharpestShotOfAGroupIsNotADuplicate() =
        runBlocking {
            val sharp = scene(1)
            // Sorted like the custom selector: newest first.
            val newer = image(3, 30_000)
            val best = image(2, 25_000)
            val older = image(1, 20_000)
            val pixels =
                mapOf(newer.id to blurred(shifted(sharp, 3)), best.id to sharp, older.id to blurred(sharp))
            val finder = DuplicateImageFinder { pixels[it.id] }
            val images = listOf(newer, best, older)

            assertTrue(finder.isDuplicate(newer, images, Dispatchers.Unconfined))
            assertFalse(finder.isDuplicate(best, images, Dispatchers.Unconfined))
            assertTrue(finder.isDuplicate(older, images, Dispatchers.Unconfined))
        }

    @Test
    fun exactCopiesMarkAllButOne() =
        runBlocking {
            val sharp = scene(1)
            val newer = image(2, 25_000)
            val older = image(1, 20_000)
            val finder = DuplicateImageFinder { sharp }
            val images = listOf(newer, older)

            assertTrue(finder.isDuplicate(newer, images, Dispatchers.Unconfined))
            assertFalse(finder.isDuplicate(older, images, Dispatchers.Unconfined))
        }

    @Test
    fun eachImageIsReadOnce() =
        runBlocking {
            val sharp = scene(1)
            val newer = image(3, 30_000)
            val best = image(2, 25_000)
            val older = image(1, 20_000)
            val reads = HashMap<Long, Int>()
            val finder =
                DuplicateImageFinder {
                    reads[it.id] = (reads[it.id] ?: 0) + 1
                    if (it.id == best.id) sharp else blurred(sharp)
                }
            val images = listOf(newer, best, older)

            images.forEach { finder.isDuplicate(it, images, Dispatchers.Unconfined) }

            assertEquals(mapOf(1L to 1, 2L to 1, 3L to 1), reads)
        }

    @Test
    fun shotsTakenFarApartAreNotDuplicates() =
        runBlocking {
            val sharp = scene(1)
            val newer = image(2, 20_000 + DuplicateImageFinder.MAX_TIME_BETWEEN_SHOTS_MILLIS + 1)
            val older = image(1, 20_000)
            val pixels = mapOf(newer.id to sharp, older.id to blurred(sharp))
            val finder = DuplicateImageFinder { pixels[it.id] }

            assertFalse(finder.isDuplicate(older, listOf(newer, older), Dispatchers.Unconfined))
        }

    @Test
    fun differentSubjectsTakenTogetherAreNotDuplicates() =
        runBlocking {
            val newer = image(2, 25_000)
            val older = image(1, 20_000)
            val pixels = mapOf(newer.id to scene(2), older.id to blurred(scene(1)))
            val finder = DuplicateImageFinder { pixels[it.id] }

            assertFalse(finder.isDuplicate(older, listOf(newer, older), Dispatchers.Unconfined))
        }

    @Test
    fun pictureWithoutDateTakenIsNotADuplicate() =
        runBlocking {
            val sharp = scene(1)
            val newer = image(2, 25_000)
            val older = image(1, 0)
            val pixels = mapOf(newer.id to sharp, older.id to blurred(sharp))
            val finder = DuplicateImageFinder { pixels[it.id] }

            assertFalse(finder.isDuplicate(older, listOf(newer, older), Dispatchers.Unconfined))
        }

    @Test
    fun unreadablePictureIsNotADuplicate() =
        runBlocking {
            val newer = image(2, 25_000)
            val older = image(1, 20_000)
            val finder = DuplicateImageFinder { if (it.id == newer.id) scene(1) else null }

            assertFalse(finder.isDuplicate(older, listOf(newer, older), Dispatchers.Unconfined))
            assertFalse(finder.isDuplicate(newer, listOf(newer, older), Dispatchers.Unconfined))
        }
}
