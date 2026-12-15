package fr.free.nrw.commons.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Unit tests for [EditImageAnimator].
 */
class EditImageAnimatorTest {
    @Test
    fun testComputeRotationParamsFromZeroDegrees() {
        val params =
            EditImageAnimator.computeRotationParams(
                drawableWidth = 800f,
                drawableHeight = 400f,
                viewWidth = 400f,
                maxAvailableHeight = 400f,
                currentRotation = 0,
            )

        assertEquals(0, params.rotation)
        assertEquals(90, params.newRotation)
        assertEquals(0.5f, params.imageScale, 0.001f)
        assertEquals(0.5f, params.newImageScale, 0.001f)
        assertEquals(400, params.newViewHeight)
    }

    @Test
    fun testComputeRotationParamsFromNinetyDegrees() {
        val params =
            EditImageAnimator.computeRotationParams(
                drawableWidth = 800f,
                drawableHeight = 400f,
                viewWidth = 400f,
                maxAvailableHeight = 400f,
                currentRotation = 90,
            )

        assertEquals(90, params.rotation)
        assertEquals(180, params.newRotation)
        assertEquals(0.5f, params.imageScale, 0.001f)
        assertEquals(0.5f, params.newImageScale, 0.001f)
        assertEquals(200, params.newViewHeight)
    }

    @Test
    fun testComputeRotationParamsWrapsFullCircle() {
        val params =
            EditImageAnimator.computeRotationParams(
                drawableWidth = 400f,
                drawableHeight = 200f,
                viewWidth = 400f,
                maxAvailableHeight = 400f,
                currentRotation = 360,
            )

        assertEquals(0, params.rotation)
        assertEquals(90, params.newRotation)
    }

    @Test
    fun testComputeRotationParamsThrowsOnUnsupportedAngle() {
        assertThrows(UnsupportedOperationException::class.java) {
            EditImageAnimator.computeRotationParams(
                drawableWidth = 400f,
                drawableHeight = 200f,
                viewWidth = 400f,
                maxAvailableHeight = 400f,
                currentRotation = 45,
            )
        }
    }
}
