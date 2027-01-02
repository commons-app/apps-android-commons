package fr.free.nrw.commons.edit

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.ImageView
import androidx.core.graphics.withMatrix
import fr.free.nrw.commons.ajpegtran.Properties
import fr.free.nrw.commons.ajpegtran.blur.BlurRegion
import kotlin.math.max
import kotlin.math.min

private typealias BlurHandle = BlurRegionEditor.Handle

private const val DELETE_MARKER_RADIUS_DP = 6f
private const val DELETE_MARKER_TOUCH_RADIUS_DP = 10f
private const val DELETE_MARKER_DRAG_CANCEL_DP = 8f
private const val CORNER_HANDLE_RADIUS_DP = 4f
private const val CORNER_TOUCH_SLOP_DP = 24f
private const val EDGE_TOUCH_SLOP_DP = 20f
private const val BORDER_STROKE_WIDTH = 1.5f
private const val MIN_REGION_SIZE_DP = 10f
private const val MIN_DRAWN_REGION_SIZE_PX = 15
private const val FILL_ALPHA = 80
private const val MAX_COLOR_CHANNEL = 255

/** Looks of the delete marker drawn at the top right corner of a region. */
private class DeleteMarker(
    val radius: Float,
    val xSize: Float,
    val circlePaint: Paint,
    val xPaint: Paint,
)

private fun newPaint(
    color: Int,
    style: Paint.Style,
    antiAlias: Boolean = true,
    strokeWidth: Float? = null,
    strokeCap: Paint.Cap? = null,
): Paint =
    Paint().apply {
        this.color = color
        this.style = style
        isAntiAlias = antiAlias
        strokeWidth?.let { this.strokeWidth = it }
        strokeCap?.let { this.strokeCap = it }
    }

/** Draws a red circle with a white X over the top right corner of [rect], mapped by [ivMatrix]. */
private fun Canvas.drawDeleteMarker(
    ivMatrix: Matrix,
    rect: RectF,
    marker: DeleteMarker,
) {
    val cornerPt = floatArrayOf(rect.right, rect.top)
    ivMatrix.mapPoints(cornerPt)
    val cx = cornerPt[0]
    val cy = cornerPt[1]
    val size = marker.xSize

    drawCircle(cx, cy, marker.radius, marker.circlePaint)
    drawLine(cx - size, cy - size, cx + size, cy + size, marker.xPaint)
    drawLine(cx + size, cy - size, cx - size, cy + size, marker.xPaint)
}

/**
 * Custom overlay view to allow users to draw and select multiple rectangular
 * regions on top of an image. Supports pinch-to-zoom (two fingers) and
 * double-tap to reset while single-finger drag draws blur rectangles.
 * Resize rectangle by pointed edges and corners.
 * All drawn regions are stored in raw image pixel coordinates. Zoom and pan
 * are applied directly to the ImageView's imageMatrix so that the overlay
 * drawing and the image are always perfectly synchronized.
 */
class BlurOverlayView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : View(context, attrs, defStyleAttr) {
        private val regions = ArrayList<RectF>()
        private var currentActiveBox: RectF? = null
        private var startX = 0f
        private var startY = 0f
        private lateinit var borderPaint: Paint
        private lateinit var fillPaint: Paint
        private var isScaling = false
        private var lastMidX = 0f
        private var lastMidY = 0f
        private var baseMatrix = Matrix()
        private val deleteMarkerRadiusDp = DELETE_MARKER_RADIUS_DP
        private val deleteMarkerXSizeDp = 2f
        private val deleteMarkerStrokeWidthDp = 1f
        private val deleteMarkerTouchRadiusDp = DELETE_MARKER_TOUCH_RADIUS_DP
        private var density = 0f
        private lateinit var deleteCirclePaint: Paint
        private lateinit var deleteXPaint: Paint
        private var deleteBoxIndex = -1
        private var startScreenX = 0f
        private var startScreenY = 0f
        private lateinit var scaleDetector: ScaleGestureDetector
        private lateinit var doubleTapDetector: GestureDetector
        private var imageView: ImageView? = null
        private var resizeRegionIndex = -1
        private var resizeHandle: BlurHandle? = null
        private val cornerHandleRadiusDp = CORNER_HANDLE_RADIUS_DP
        private val edgeHandleRadiusDp = 2f
        private val cornerTouchSlopDp = CORNER_TOUCH_SLOP_DP
        private val edgeTouchSlopDp = EDGE_TOUCH_SLOP_DP
        private val borderStrokeWidth = BORDER_STROKE_WIDTH
        private val minRegionSizeDp = MIN_REGION_SIZE_DP
        private lateinit var handlePaint: Paint
        private lateinit var activeHandlePaint: Paint
        private lateinit var handleBorderPaint: Paint
        private var moveRegionIndex = -1
        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private var imageProperties: Properties? = null
        private lateinit var regionEditor: BlurRegionEditor

        fun setImageView(imageView: ImageView) {
            this.imageView = imageView
        }

        /**
         * Called when entering blur mode save the current imageMatrix.
         */
        fun setBaseMatrix(matrix: Matrix) {
            baseMatrix = Matrix(matrix)
        }

        init {
            initView(context)
        }

        private fun initView(context: Context) {
            density = context.resources.displayMetrics.density

            borderPaint = newPaint(Color.CYAN, Paint.Style.STROKE, strokeWidth = borderStrokeWidth)
            fillPaint =
                newPaint(
                    Color.argb(FILL_ALPHA, 0, MAX_COLOR_CHANNEL, MAX_COLOR_CHANNEL),
                    Paint.Style.FILL,
                    antiAlias = false,
                )
            deleteCirclePaint = newPaint(Color.RED, Paint.Style.FILL)
            deleteXPaint =
                newPaint(
                    Color.WHITE,
                    Paint.Style.STROKE,
                    strokeWidth = deleteMarkerStrokeWidthDp * density,
                    strokeCap = Paint.Cap.ROUND,
                )
            handlePaint = newPaint(Color.WHITE, Paint.Style.FILL)
            activeHandlePaint = newPaint(Color.CYAN, Paint.Style.FILL)
            handleBorderPaint = newPaint(Color.WHITE, Paint.Style.STROKE, strokeWidth = 1f * density)

            // Pinch-to-zoom.
            scaleDetector =
                ScaleGestureDetector(
                    context,
                    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        override fun onScale(d: ScaleGestureDetector): Boolean {
                            val iv = imageView ?: return true
                            val m = Matrix(iv.imageMatrix)
                            val factor = d.scaleFactor
                            m.postScale(factor, factor, d.focusX, d.focusY)
                            iv.imageMatrix = m
                            invalidate()
                            return true
                        }
                    },
                )
            scaleDetector.isQuickScaleEnabled = false

            // Double-tap to reset zoom back to baseMatrix.
            doubleTapDetector =
                GestureDetector(
                    context,
                    object : GestureDetector.SimpleOnGestureListener() {
                        override fun onDoubleTap(e: MotionEvent): Boolean {
                            resetZoom()
                            return true
                        }
                    },
                )

            regionEditor =
                BlurRegionEditor(
                    regions = regions,
                    cornerTouchSlop = cornerTouchSlopDp * density,
                    edgeTouchSlop = edgeTouchSlopDp * density,
                    minRegionSize = minRegionSizeDp,
                    handlePaints = BlurHandlePaints(handlePaint, activeHandlePaint, handleBorderPaint),
                    mcuImage = { BlurRegionEditor.sourceOf(imageProperties, imageView?.drawable) },
                )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val ivMatrix = imageView?.imageMatrix ?: return

            // Draw rectangles in image-pixel space via the shared imageMatrix.
            canvas.withMatrix(ivMatrix) {
                for (rect in regions) {
                    drawRect(rect, fillPaint)
                    drawRect(rect, borderPaint)
                }
                currentActiveBox?.let {
                    drawRect(it, fillPaint)
                    drawRect(it, borderPaint)
                }
            }

            // Resize handles.
            val radii = BlurHandleRadii(cornerHandleRadiusDp * density, edgeHandleRadiusDp * density)
            for (i in regions.indices) {
                val rect = regions[i]
                if (rect.width() <= 0 || rect.height() <= 0) continue
                val activeHandle = if (i == resizeRegionIndex) resizeHandle else null
                regionEditor.drawHandles(canvas, ivMatrix, rect, radii, activeHandle)
            }

            // Delete markers.
            val marker =
                DeleteMarker(
                    radius = deleteMarkerRadiusDp * density,
                    xSize = deleteMarkerXSizeDp * density,
                    circlePaint = deleteCirclePaint,
                    xPaint = deleteXPaint,
                )
            for (rect in regions) {
                if (rect.width() > 0 && rect.height() > 0) {
                    canvas.drawDeleteMarker(ivMatrix, rect, marker)
                }
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(event)
            doubleTapDetector.onTouchEvent(event)

            // Two-finger gesture: pan.
            if (event.pointerCount >= 2) {
                isScaling = true
                currentActiveBox = null
                deleteBoxIndex = -1
                resizeRegionIndex = -1
                resizeHandle = null

                val midX = (event.getX(0) + event.getX(1)) / 2f
                val midY = (event.getY(0) + event.getY(1)) / 2f

                if (event.actionMasked == MotionEvent.ACTION_MOVE) {
                    val iv = imageView ?: return true
                    val dx = midX - lastMidX
                    val dy = midY - lastMidY
                    val m = Matrix(iv.imageMatrix)
                    m.postTranslate(dx, dy)
                    iv.imageMatrix = m
                    invalidate()
                }

                lastMidX = midX
                lastMidY = midY
                return true
            }

            if (isScaling) {
                if (event.actionMasked == MotionEvent.ACTION_UP) isScaling = false
                return true
            }

            // Single-finger gesture - resize, draw, delete
            val ivMatrix = imageView?.imageMatrix ?: Matrix()
            val inv = Matrix()
            ivMatrix.invert(inv)

            val pt = floatArrayOf(event.x, event.y)
            inv.mapPoints(pt)
            val x = pt[0]
            val y = pt[1]

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = x
                    startY = y
                    startScreenX = event.x
                    startScreenY = event.y
                    deleteBoxIndex = -1
                    resizeRegionIndex = -1
                    resizeHandle = null

                    // Check if event is for rectangles movement first,
                    // then for the delete markers.
                    val touchRadius = deleteMarkerTouchRadiusDp * density
                    val cornerPt = FloatArray(2)
                    for (i in regions.indices) {
                        // Move Rectangle
                        if (regions[i].contains(x, y)) {
                            moveRegionIndex = i
                            lastTouchX = x
                            lastTouchY = y
                            parent?.requestDisallowInterceptTouchEvent(true)
                            return true
                        }
                        // Delete markers.
                        cornerPt[0] = regions[i].right
                        cornerPt[1] = regions[i].top
                        ivMatrix.mapPoints(cornerPt)

                        val dx = event.x - cornerPt[0]
                        val dy = event.y - cornerPt[1]
                        if (dx * dx + dy * dy <= touchRadius * touchRadius) {
                            deleteBoxIndex = i
                            break
                        }
                    }
                    if (deleteBoxIndex != -1) return true

                    // Check resize handles on existing rectangles.
                    val found = regionEditor.findResizeHandle(event.x, event.y, ivMatrix)
                    if (found != null) {
                        resizeRegionIndex = found.first
                        resizeHandle = found.second
                        parent?.requestDisallowInterceptTouchEvent(true)
                        invalidate()
                        return true
                    }

                    // Otherwise we'll start drawing a new box on MOVE.
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    // Move rectangle.
                    if (moveRegionIndex != -1) {
                        val dx = x - lastTouchX
                        val dy = y - lastTouchY

                        // Shift the entire rectangle boundaries by the offest.
                        regions[moveRegionIndex].offset(dx, dy)
                        lastTouchX = x
                        lastTouchY = y
                        invalidate()
                        return true
                    }
                    // Delete marker drag-cancel check.
                    if (deleteBoxIndex != -1) {
                        val dxDrag = event.x - startScreenX
                        val dyDrag = event.y - startScreenY
                        val dragCancelDistance = DELETE_MARKER_DRAG_CANCEL_DP * density
                        if (dxDrag * dxDrag + dyDrag * dyDrag > dragCancelDistance * dragCancelDistance) {
                            deleteBoxIndex = -1
                        } else {
                            return true
                        }
                    }

                    // Resize an existing rectangle.
                    if (resizeRegionIndex != -1 && resizeHandle != null) {
                        regionEditor.moveResizeHandle(resizeRegionIndex, resizeHandle!!, x, y)
                        invalidate()
                        return true
                    }

                    // Draw a new rectangle.
                    var activeBox = currentActiveBox
                    if (activeBox == null) {
                        activeBox = RectF(startX, startY, startX, startY)
                        currentActiveBox = activeBox
                    }
                    activeBox.left = min(startX, x)
                    activeBox.top = min(startY, y)
                    activeBox.right = max(startX, x)
                    activeBox.bottom = max(startY, y)
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_UP -> {
                    // Rectangle movement.
                    if (moveRegionIndex != -1) {
                        regionEditor.snapRectToMCU(regions[moveRegionIndex])
                        moveRegionIndex = -1
                    }
                    // Delete marker tap.
                    if (deleteBoxIndex != -1) {
                        if (deleteBoxIndex < regions.size) {
                            regions.removeAt(deleteBoxIndex)
                        }
                        deleteBoxIndex = -1
                        invalidate()
                        return true
                    }

                    // End resize.
                    if (resizeRegionIndex != -1) {
                        regionEditor.snapRectToMCU(regions[resizeRegionIndex])
                        parent?.requestDisallowInterceptTouchEvent(false)
                        resizeRegionIndex = -1
                        resizeHandle = null
                        invalidate()
                        return true
                    }

                    // End drawing.
                    currentActiveBox?.let { activeBox ->
                        if (activeBox.width() > MIN_DRAWN_REGION_SIZE_PX &&
                            activeBox.height() > MIN_DRAWN_REGION_SIZE_PX
                        ) {
                            regionEditor.snapRectToMCU(activeBox)
                            regions.add(activeBox)
                        }
                        currentActiveBox = null
                        invalidate()
                    }
                    return true
                }

                MotionEvent.ACTION_CANCEL -> {
                    moveRegionIndex = -1
                    deleteBoxIndex = -1
                    currentActiveBox = null
                    resizeRegionIndex = -1
                    resizeHandle = null
                    parent?.requestDisallowInterceptTouchEvent(false)
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        fun addRegions(newRegions: List<RectF>) {
            regions.addAll(newRegions)
            invalidate()
        }

        /**
         * Initializes the [imageProperties] with current image properties.
         * */
        fun setImageProperties(properties: Properties) {
            imageProperties = properties
        }

        fun resetZoom() {
            val iv = imageView ?: return
            iv.imageMatrix = Matrix(baseMatrix)
            invalidate()
        }

        /**
         * Clears all the blur regions.
         * */
        fun clearRegions() {
            regions.clear()
            invalidate()
        }

        /**
         * Returns blur regions scaled to the full-size original image dimensions.
         */
        fun getMappedBlurRegions(
            imageView: ImageView,
            originalWidth: Int,
            originalHeight: Int,
        ): List<BlurRegion> {
            val mappedRegions = ArrayList<BlurRegion>()
            val drawable = imageView.drawable ?: return mappedRegions

            val imageWidth = drawable.intrinsicWidth
            val imageHeight = drawable.intrinsicHeight

            val scaleX = originalWidth.toFloat() / imageWidth
            val scaleY = originalHeight.toFloat() / imageHeight

            for (rect in regions) {
                val fullLeft = rect.left * scaleX
                val fullTop = rect.top * scaleY
                val fullWidth = rect.width() * scaleX
                val fullHeight = rect.height() * scaleY

                val cornerX = max(0, fullLeft.toInt())
                val cornerY = max(0, fullTop.toInt())
                val w = min(originalWidth - cornerX, fullWidth.toInt())
                val h = min(originalHeight - cornerY, fullHeight.toInt())

                if (w > 0 && h > 0) {
                    // Geometry only; block size is applied in EditViewModel.blurImage.
                    mappedRegions.add(
                        BlurRegion(
                            w,
                            h,
                            cornerX,
                            cornerY,
                            BlurStrength.SOLID_BLOCK,
                            BlurStrength.SOLID_BLOCK,
                            true,
                        ),
                    )
                }
            }
            return mappedRegions
        }
    }
