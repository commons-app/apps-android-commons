package fr.free.nrw.commons.edit

import android.animation.Animator
import android.animation.Animator.AnimatorListener
import android.animation.ValueAnimator
import android.graphics.Matrix
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import androidx.core.graphics.rotationMatrix
import fr.free.nrw.commons.databinding.ActivityEditBinding
import timber.log.Timber
import kotlin.math.min

/**
 * Target geometry and angle values for a 90-degree image rotation animation.
 */
internal data class RotationAnimationParams(
    val rotation: Int,
    val newRotation: Int,
    val newViewHeight: Int,
    val imageScale: Float,
    val newImageScale: Float,
)

/**
 * Computes geometry and runs the 90-degree rotation animation for [EditActivity].
 */
internal object EditImageAnimator {
    private const val RIGHT_ANGLE_DEGREES = 90
    private const val STRAIGHT_ANGLE_DEGREES = 180
    private const val THREE_QUARTER_ANGLE_DEGREES = 270
    private const val FULL_CIRCLE_DEGREES = 360
    private const val ROTATION_ANIMATION_DURATION_MS = 500L

    /**
     * Animates [binding] image view height, scale, and rotation by 90 degrees and updates [vm].
     *
     * @param binding Activity view binding holding the image view and rotate button.
     * @param vm ViewModel storing the current image rotation.
     * @param maxAvailableHeight Maximum available height for the image view.
     * @param isCropMode Returns true if the editor is currently in crop mode.
     * @param onCropBoundsUpdate Callback invoked after animation ends when in crop mode.
     */
    fun animateImageHeight(
        binding: ActivityEditBinding,
        vm: EditViewModel,
        maxAvailableHeight: Float,
        isCropMode: () -> Boolean,
        onCropBoundsUpdate: () -> Unit,
    ) {
        val drawable = binding.iv.drawable
        val drawableWidth = drawable.intrinsicWidth.toFloat()
        val drawableHeight = drawable.intrinsicHeight.toFloat()
        val viewWidth = binding.iv.measuredWidth.toFloat()
        val viewHeight = binding.iv.measuredHeight.toFloat()
        val params =
            computeRotationParams(
                drawableWidth = drawableWidth,
                drawableHeight = drawableHeight,
                viewWidth = viewWidth,
                maxAvailableHeight = maxAvailableHeight,
                currentRotation = vm.imageRotation,
            )
        // if the the user taps "save" before the animation finishes, it will save the new rotation.
        vm.imageRotation = params.newRotation % FULL_CIRCLE_DEGREES

        val animator = ValueAnimator.ofFloat(0f, 1f).setDuration(ROTATION_ANIMATION_DURATION_MS)
        animator.interpolator = AccelerateDecelerateInterpolator()
        animator.addListener(
            createRotationListener(binding, vm, params.newRotation, isCropMode, onCropBoundsUpdate),
        )
        animator.addUpdateListener { animation ->
            applyAnimatedFrame(
                iv = binding.iv,
                params = params,
                viewHeight = viewHeight,
                animVal = animation.animatedValue as Float,
            )
        }
        animator.start()
    }

    /**
     * Computes the starting/target scale, rotation, and view height for a 90-degree step.
     *
     * @param drawableWidth Intrinsic width of the image drawable.
     * @param drawableHeight Intrinsic height of the image drawable.
     * @param viewWidth Measured width of the image view.
     * @param maxAvailableHeight Maximum available height for the image view.
     * @param currentRotation Current rotation angle in degrees.
     * @return Computed [RotationAnimationParams].
     */
    internal fun computeRotationParams(
        drawableWidth: Float,
        drawableHeight: Float,
        viewWidth: Float,
        maxAvailableHeight: Float,
        currentRotation: Int,
    ): RotationAnimationParams {
        val rotation = currentRotation % FULL_CIRCLE_DEGREES
        val newRotation = rotation + RIGHT_ANGLE_DEGREES
        Timber.d("Rotation $rotation")
        Timber.d("new Rotation $newRotation")

        val imageScale: Float
        val newImageScale: Float
        val newViewHeight: Int
        when (rotation) {
            0, STRAIGHT_ANGLE_DEGREES -> {
                imageScale = min(viewWidth / drawableWidth, maxAvailableHeight / drawableHeight)
                newImageScale = min(viewWidth / drawableHeight, maxAvailableHeight / drawableWidth)
                newViewHeight = min((drawableWidth * newImageScale).toInt(), maxAvailableHeight.toInt())
            }
            RIGHT_ANGLE_DEGREES, THREE_QUARTER_ANGLE_DEGREES -> {
                imageScale = min(viewWidth / drawableHeight, maxAvailableHeight / drawableWidth)
                newImageScale = min(viewWidth / drawableWidth, maxAvailableHeight / drawableHeight)
                newViewHeight = min((drawableHeight * newImageScale).toInt(), maxAvailableHeight.toInt())
            }
            else -> {
                throw UnsupportedOperationException(
                    "rotation can 0, 90, 180 or 270. $rotation is unsupported",
                )
            }
        }
        return RotationAnimationParams(rotation, newRotation, newViewHeight, imageScale, newImageScale)
    }

    /**
     * Creates the [AnimatorListener] that disables the rotate button during animation and
     * refreshes crop overlay bounds upon completion.
     */
    private fun createRotationListener(
        binding: ActivityEditBinding,
        vm: EditViewModel,
        newRotation: Int,
        isCropMode: () -> Boolean,
        onCropBoundsUpdate: () -> Unit,
    ): AnimatorListener =
        object : AnimatorListener {
            override fun onAnimationStart(animation: Animator) {
                binding.rotateBtn.isEnabled = false
            }

            override fun onAnimationEnd(animation: Animator) {
                vm.imageRotation = newRotation % FULL_CIRCLE_DEGREES
                binding.rotateBtn.isEnabled = true

                // If crop mode is active, update the overlay bounds for new rotation
                // Use post{} to wait for the layout pass triggered by requestLayout()
                if (isCropMode()) {
                    binding.iv.post { onCropBoundsUpdate() }
                }
            }

            override fun onAnimationCancel(animation: Animator) = Unit

            override fun onAnimationRepeat(animation: Animator) = Unit
        }

    /**
     * Updates [iv] layout height and image matrix for the animation fraction [animVal].
     */
    private fun applyAnimatedFrame(
        iv: ImageView,
        params: RotationAnimationParams,
        viewHeight: Float,
        animVal: Float,
    ) {
        val drawableWidth = iv.drawable.intrinsicWidth.toFloat()
        val drawableHeight = iv.drawable.intrinsicHeight.toFloat()
        val complementaryAnimVal = 1 - animVal
        val animatedHeight =
            (complementaryAnimVal * viewHeight + animVal * params.newViewHeight).toInt()
        val animatedScale = complementaryAnimVal * params.imageScale + animVal * params.newImageScale
        val animatedRotation = complementaryAnimVal * params.rotation + animVal * params.newRotation
        iv.layoutParams.height = animatedHeight
        val matrix: Matrix =
            rotationMatrix(
                animatedRotation,
                drawableWidth / 2,
                drawableHeight / 2,
            )
        matrix.postScale(
            animatedScale,
            animatedScale,
            drawableWidth / 2,
            drawableHeight / 2,
        )
        matrix.postTranslate(
            -(drawableWidth - iv.measuredWidth) / 2,
            -(drawableHeight - iv.measuredHeight) / 2,
        )
        iv.setImageMatrix(matrix)
        iv.requestLayout()
    }
}
