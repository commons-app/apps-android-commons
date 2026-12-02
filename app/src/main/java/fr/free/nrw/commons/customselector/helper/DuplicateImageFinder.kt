package fr.free.nrw.commons.customselector.helper

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import fr.free.nrw.commons.customselector.model.Image
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import kotlin.math.abs

/**
 * Finds pictures that are near copies of a picture taken just before or after them,
 * for example when several shots of the same subject are taken to get the light or focus right.
 *
 * Pictures taken close together in time are compared with a small "difference hash" of their
 * content. Inside such a group, the sharpest picture is the one to keep, the others are duplicates.
 */
class DuplicateImageFinder(
    /**
     * Reads an image as [SAMPLE_SIZE] x [SAMPLE_SIZE] gray values, row by row, or null if it can't be read.
     */
    private val readGray: (Image) -> IntArray?,
) {
    constructor(contentResolver: ContentResolver) : this({ image -> readGrayFromResolver(contentResolver, image) })

    /**
     * Hash and sharpness of an image, null when the image could not be read.
     */
    private val featuresCache: HashMap<Long, Features?> = HashMap()

    /**
     * Reads one image at a time, so an image shown in several places is read only once.
     */
    private val readMutex = Mutex()

    /**
     * Returns true if [image] is very similar to a picture taken just before or after it
     * in [images], and is not the sharpest picture of that group.
     *
     * @param images All images of the folder, sorted by date taken.
     */
    suspend fun isDuplicate(
        image: Image,
        images: List<Image>,
        dispatcher: CoroutineDispatcher,
    ): Boolean {
        val index = images.indexOfFirst { it.id == image.id }
        val group =
            if (index == -1 || image.dateTaken <= 0) {
                emptyList()
            } else {
                findGroup(index, images, dispatcher)
            }
        if (group.size < 2) {
            return false
        }
        // Ties go to the image with the lowest id, so every image of the group picks the same best one.
        val best =
            group
                .map { it to (getFeatures(it, dispatcher)?.sharpness ?: -1.0) }
                .maxWithOrNull(compareBy<Pair<Image, Double>> { it.second }.thenByDescending { it.first.id })
                ?.first
        return best?.id != image.id
    }

    /**
     * Collects the neighbours of the image at [index] that were taken shortly before or after it
     * and look the same.
     */
    private suspend fun findGroup(
        index: Int,
        images: List<Image>,
        dispatcher: CoroutineDispatcher,
    ): List<Image> {
        val group = arrayListOf(images[index])
        for (step in intArrayOf(-1, 1)) {
            var current = index
            var next = index + step
            while (next in images.indices &&
                group.size < MAX_GROUP_SIZE &&
                areNearDuplicates(images[current], images[next], dispatcher)
            ) {
                group.add(images[next])
                current = next
                next += step
            }
        }
        return group
    }

    private suspend fun areNearDuplicates(
        first: Image,
        second: Image,
        dispatcher: CoroutineDispatcher,
    ): Boolean {
        val takenCloseTogether =
            first.dateTaken > 0 &&
                second.dateTaken > 0 &&
                abs(first.dateTaken - second.dateTaken) <= MAX_TIME_BETWEEN_SHOTS_MILLIS
        if (!takenCloseTogether) {
            return false
        }
        val firstFeatures = getFeatures(first, dispatcher)
        val secondFeatures = getFeatures(second, dispatcher)
        return firstFeatures != null &&
            secondFeatures != null &&
            hammingDistance(firstFeatures.hash, secondFeatures.hash) <= MAX_HASH_DISTANCE
    }

    private suspend fun getFeatures(
        image: Image,
        dispatcher: CoroutineDispatcher,
    ): Features? =
        readMutex.withLock {
            if (!featuresCache.containsKey(image.id)) {
                featuresCache[image.id] = withContext(dispatcher) { computeFeatures(image) }
            }
            featuresCache[image.id]
        }

    private fun computeFeatures(image: Image): Features? {
        val gray = readGray(image) ?: return null
        return Features(
            hash = differenceHash(gray, SAMPLE_SIZE, SAMPLE_SIZE),
            sharpness = sharpness(gray, SAMPLE_SIZE, SAMPLE_SIZE),
        )
    }

    private data class Features(
        val hash: Long,
        val sharpness: Double,
    )

    companion object {
        /**
         * Shots taken further apart than this are never grouped.
         */
        const val MAX_TIME_BETWEEN_SHOTS_MILLIS = 60_000L

        /**
         * Highest number of different hash bits (out of 64) for two images to count as the same shot.
         * Near copies of the same subject differ by about 8 to 10 bits, different subjects by about 30.
         */
        const val MAX_HASH_DISTANCE = 12

        /**
         * Width and height of the gray copy the hash and sharpness are computed on.
         */
        const val SAMPLE_SIZE = 256

        private const val MAX_GROUP_SIZE = 20
        private const val HASH_WIDTH = 9
        private const val HASH_HEIGHT = 8
        private const val RED_WEIGHT = 0.299
        private const val GREEN_WEIGHT = 0.587
        private const val BLUE_WEIGHT = 0.114
        private const val LAPLACIAN_NEIGHBOURS = 4

        /**
         * Reads the image from [contentResolver] as gray values of a [SAMPLE_SIZE] square.
         */
        private fun readGrayFromResolver(
            contentResolver: ContentResolver,
            image: Image,
        ): IntArray? {
            val bitmap = decodeSmallBitmap(contentResolver, image) ?: return null
            val gray = toGray(bitmap)
            bitmap.recycle()
            return gray
        }

        /**
         * Decodes the image at a low resolution and scales it to a square of [SAMPLE_SIZE] pixels.
         */
        private fun decodeSmallBitmap(
            contentResolver: ContentResolver,
            image: Image,
        ): Bitmap? =
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(image.uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var inSampleSize = 1
                while (bounds.outWidth / (inSampleSize * 2) >= SAMPLE_SIZE &&
                    bounds.outHeight / (inSampleSize * 2) >= SAMPLE_SIZE
                ) {
                    inSampleSize *= 2
                }
                val options = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
                val decoded =
                    contentResolver.openInputStream(image.uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }
                decoded?.let {
                    val scaled = Bitmap.createScaledBitmap(it, SAMPLE_SIZE, SAMPLE_SIZE, true)
                    if (scaled != it) {
                        it.recycle()
                    }
                    scaled
                }
            } catch (e: IOException) {
                Timber.e(e, "Could not read image for duplicate check")
                null
            } catch (e: SecurityException) {
                Timber.e(e, "Could not read image for duplicate check")
                null
            }

        private fun toGray(bitmap: Bitmap): IntArray {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return IntArray(pixels.size) { i ->
                val pixel = pixels[i]
                (Color.red(pixel) * RED_WEIGHT + Color.green(pixel) * GREEN_WEIGHT + Color.blue(pixel) * BLUE_WEIGHT)
                    .toInt()
            }
        }

        /**
         * Computes a 64 bit difference hash of a grayscale image: the image is reduced to 9x8 cells,
         * and each bit says whether a cell is brighter than the cell to its right.
         *
         * @param gray Gray value of each pixel, row by row.
         */
        fun differenceHash(
            gray: IntArray,
            width: Int,
            height: Int,
        ): Long {
            var hash = 0L
            for (cellY in 0 until HASH_HEIGHT) {
                val row = DoubleArray(HASH_WIDTH) { cellX -> cellMean(gray, width, height, cellX, cellY) }
                for (cellX in 0 until HASH_WIDTH - 1) {
                    hash = (hash shl 1) or (if (row[cellX] > row[cellX + 1]) 1L else 0L)
                }
            }
            return hash
        }

        /**
         * Average gray value of one cell of the [HASH_WIDTH] x [HASH_HEIGHT] grid.
         */
        private fun cellMean(
            gray: IntArray,
            width: Int,
            height: Int,
            cellX: Int,
            cellY: Int,
        ): Double {
            val startX = cellX * width / HASH_WIDTH
            val endX = maxOf((cellX + 1) * width / HASH_WIDTH, startX + 1)
            val startY = cellY * height / HASH_HEIGHT
            val endY = maxOf((cellY + 1) * height / HASH_HEIGHT, startY + 1)
            var sum = 0L
            for (y in startY until endY) {
                for (x in startX until endX) {
                    sum += gray[y * width + x]
                }
            }
            return sum.toDouble() / ((endX - startX) * (endY - startY))
        }

        /**
         * Number of bits that differ between two hashes.
         */
        fun hammingDistance(
            first: Long,
            second: Long,
        ): Int = java.lang.Long.bitCount(first xor second)

        /**
         * Measures how sharp a grayscale image is, as the variance of its Laplacian.
         * Blurry or shaken pictures have soft edges and get a lower value.
         */
        fun sharpness(
            gray: IntArray,
            width: Int,
            height: Int,
        ): Double {
            if (width <= 2 || height <= 2) {
                return 0.0
            }
            val count = (width - 2) * (height - 2)
            var sum = 0.0
            var sumOfSquares = 0.0
            for (y in 1 until height - 1) {
                for (x in 1 until width - 1) {
                    val laplacian =
                        gray[(y - 1) * width + x] + gray[(y + 1) * width + x] +
                            gray[y * width + x - 1] + gray[y * width + x + 1] -
                            LAPLACIAN_NEIGHBOURS * gray[y * width + x]
                    sum += laplacian
                    sumOfSquares += laplacian.toDouble() * laplacian
                }
            }
            val mean = sum / count
            return sumOfSquares / count - mean * mean
        }
    }
}
