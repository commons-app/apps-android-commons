package fr.free.nrw.commons.edit

import fr.free.nrw.commons.ajpegtran.blur.BlurRegion
import kotlin.math.min

/**
 * Maps the blur-strength SeekBar (0–100%) to ajpegtran pixelization block size.
 *
 * 100% is the privacy default: the selection becomes one solid average color
 * (`blockWidth` / `blockHeight` = -1). Lower values use MCU-aligned mosaic
 * blocks so the area stays partly recognizable.
 */
object BlurStrength {
    const val MAX_PROGRESS = 100

    /** Fully obscured privacy default. */
    const val DEFAULT_PROGRESS = MAX_PROGRESS

    /** JPEG MCU edge length in pixels; finest lossless pixelization step. */
    const val MCU_PX = 8

    /** Sentinel for ajpegtran region-average (solid) fill. */
    const val SOLID_BLOCK = -1

    /**
     * Returns the pixelization block edge length for [strength], or
     * [SOLID_BLOCK] when the whole selection should be one average color.
     *
     * @param strength SeekBar progress in `0`..[MAX_PROGRESS]
     * @param regionWidth width of the selection in pixels
     * @param regionHeight height of the selection in pixels
     */
    fun blockPx(
        strength: Int,
        regionWidth: Int,
        regionHeight: Int,
    ): Int {
        val clamped = strength.coerceIn(0, MAX_PROGRESS)
        if (clamped >= MAX_PROGRESS) {
            return SOLID_BLOCK
        }
        val shortest = min(regionWidth, regionHeight).coerceAtLeast(MCU_PX)
        val maxBlock = (shortest / MCU_PX) * MCU_PX
        // 0% → one MCU (finest); 99% → nearly the whole selection (coarsest).
        val span = (MAX_PROGRESS - 1).coerceAtLeast(1)
        val raw = MCU_PX + ((maxBlock - MCU_PX) * clamped) / span
        return (raw / MCU_PX).coerceAtLeast(1) * MCU_PX
    }

    /**
     * Builds ajpegtran [BlurRegion]s for [region] at [strength].
     *
     * Full strength uses one solid average (-1). The finest step uses native
     * MCU pixelization (`blockWidth` = 8). Coarser steps emit one average-filled
     * tile per strength-mapped block so pixel size tracks the SeekBar.
     */
    fun toBlurRegions(
        region: BlurRegion,
        strength: Int,
    ): List<BlurRegion> {
        val block = blockPx(strength, region.width, region.height)
        return when {
            block == SOLID_BLOCK ->
                listOf(
                    BlurRegion(
                        region.width,
                        region.height,
                        region.cornerX,
                        region.cornerY,
                        SOLID_BLOCK,
                        SOLID_BLOCK,
                        true,
                    ),
                )
            block <= MCU_PX ->
                listOf(
                    BlurRegion(
                        region.width,
                        region.height,
                        region.cornerX,
                        region.cornerY,
                        MCU_PX,
                        MCU_PX,
                        true,
                    ),
                )
            else -> averageTiles(region, block)
        }
    }

    private fun averageTiles(
        region: BlurRegion,
        block: Int,
    ): List<BlurRegion> {
        val tiles = ArrayList<BlurRegion>()
        var y = 0
        while (y < region.height) {
            val tileHeight = min(block, region.height - y)
            var x = 0
            while (x < region.width) {
                val tileWidth = min(block, region.width - x)
                tiles.add(
                    BlurRegion(
                        tileWidth,
                        tileHeight,
                        region.cornerX + x,
                        region.cornerY + y,
                        SOLID_BLOCK,
                        SOLID_BLOCK,
                        true,
                    ),
                )
                x += block
            }
            y += block
        }
        return tiles
    }
}
