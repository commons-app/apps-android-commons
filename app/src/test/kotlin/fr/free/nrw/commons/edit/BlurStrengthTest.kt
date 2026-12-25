package fr.free.nrw.commons.edit

import fr.free.nrw.commons.ajpegtran.blur.BlurRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurStrengthTest {
    @Test
    fun maxStrengthUsesSolidAverage() {
        assertEquals(
            BlurStrength.SOLID_BLOCK,
            BlurStrength.blockPx(100, regionWidth = 200, regionHeight = 100),
        )
        assertEquals(BlurStrength.MAX_PROGRESS, BlurStrength.DEFAULT_PROGRESS)
        val regions =
            BlurStrength.toBlurRegions(
                BlurRegion(200, 100, 0, 0, BlurStrength.SOLID_BLOCK, BlurStrength.SOLID_BLOCK, true),
                strength = 100,
            )
        assertEquals(1, regions.size)
        assertEquals(BlurStrength.SOLID_BLOCK, regions[0].blockWidth)
        assertEquals(BlurStrength.SOLID_BLOCK, regions[0].blockHeight)
    }

    @Test
    fun lightStrengthUsesMcuSizedBlocks() {
        assertEquals(
            BlurStrength.MCU_PX,
            BlurStrength.blockPx(0, regionWidth = 200, regionHeight = 200),
        )
        val regions =
            BlurStrength.toBlurRegions(
                BlurRegion(200, 200, 10, 20, BlurStrength.SOLID_BLOCK, BlurStrength.SOLID_BLOCK, true),
                strength = 0,
            )
        assertEquals(1, regions.size)
        assertEquals(BlurStrength.MCU_PX, regions[0].blockWidth)
        assertEquals(BlurStrength.MCU_PX, regions[0].blockHeight)
    }

    @Test
    fun midStrengthUsesBlocksBetweenMcuAndRegion() {
        val block = BlurStrength.blockPx(50, regionWidth = 200, regionHeight = 200)
        assertTrue("mid strength block was $block", block in 16..192)
        assertEquals(0, block % BlurStrength.MCU_PX)
    }

    @Test
    fun higherStrengthIncreasesBlockSize() {
        val low = BlurStrength.blockPx(10, regionWidth = 400, regionHeight = 400)
        val high = BlurStrength.blockPx(90, regionWidth = 400, regionHeight = 400)
        assertTrue(high > low)
    }

    @Test
    fun midStrengthEmitsAverageTiles() {
        val region = BlurRegion(64, 64, 0, 0, BlurStrength.SOLID_BLOCK, BlurStrength.SOLID_BLOCK, true)
        val block = BlurStrength.blockPx(50, region.width, region.height)
        val regions = BlurStrength.toBlurRegions(region, strength = 50)
        assertTrue(block > BlurStrength.MCU_PX)
        assertTrue(regions.size > 1)
        assertTrue(regions.all { it.blockWidth == BlurStrength.SOLID_BLOCK })
    }
}
