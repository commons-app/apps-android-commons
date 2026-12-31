package fr.free.nrw.commons.edit

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Checks what [BlurOverlayView] draws: it records every draw call a canvas receives, with the
 * paint that was used, so that the drawing code can be restructured without changing it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class BlurOverlayViewDrawTest {
    private lateinit var context: Context
    private lateinit var view: BlurOverlayView
    private lateinit var imageView: ImageView

    private class RecordingCanvas : Canvas() {
        val calls = ArrayList<String>()

        override fun drawRect(
            rect: RectF,
            paint: Paint,
        ) {
            calls.add("rect ${rect.left},${rect.top},${rect.right},${rect.bottom} ${describe(paint)}")
        }

        override fun drawCircle(
            cx: Float,
            cy: Float,
            radius: Float,
            paint: Paint,
        ) {
            calls.add("circle $cx,$cy r=$radius ${describe(paint)}")
        }

        override fun drawLine(
            startX: Float,
            startY: Float,
            stopX: Float,
            stopY: Float,
            paint: Paint,
        ) {
            calls.add("line $startX,$startY,$stopX,$stopY ${describe(paint)}")
        }

        private fun describe(paint: Paint) =
            "[color=${paint.color} style=${paint.style} width=${paint.strokeWidth} " +
                "cap=${paint.strokeCap} aa=${paint.isAntiAlias}]"
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        view = BlurOverlayView(context)
        // Image pixels are drawn at twice their size, moved 5 right and 7 down. An ImageView without
        // a drawable ignores the matrix it is given, so it is returned directly.
        val matrix =
            Matrix().apply {
                setScale(2f, 2f)
                postTranslate(5f, 7f)
            }
        imageView =
            object : ImageView(context) {
                override fun getImageMatrix(): Matrix = matrix
            }
        view.setImageView(imageView)
    }

    private fun drawn(): List<String> {
        val canvas = RecordingCanvas()
        view.draw(canvas)
        return canvas.calls
    }

    private fun setPrivate(
        name: String,
        value: Any?,
    ) {
        val field = BlurOverlayView::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.set(view, value)
    }

    @Test
    fun `draws nothing without an image view`() {
        val bare = BlurOverlayView(context)
        bare.addRegions(listOf(RectF(10f, 20f, 110f, 80f)))
        val canvas = RecordingCanvas()
        bare.draw(canvas)
        assertEquals(emptyList<String>(), canvas.calls)
    }

    @Test
    fun `draws nothing when there are no regions`() {
        assertEquals(emptyList<String>(), drawn())
    }

    @Test
    fun `draws a region with its handles and its delete marker`() {
        view.addRegions(listOf(RectF(10f, 20f, 110f, 80f)))
        assertEquals(GOLDEN_ONE_REGION, drawn())
    }

    @Test
    fun `leaves out the handles and the marker of an empty region`() {
        view.addRegions(listOf(RectF(10f, 20f, 10f, 80f), RectF(30f, 40f, 90f, 100f)))
        assertEquals(GOLDEN_EMPTY_REGION_FIRST, drawn())
    }

    @Test
    fun `highlights the handle that is being resized`() {
        view.addRegions(listOf(RectF(10f, 20f, 110f, 80f), RectF(30f, 40f, 90f, 100f)))
        setPrivate("resizeRegionIndex", 1)
        setPrivate("resizeHandle", BlurRegionEditor.Handle.RIGHT)
        assertEquals(GOLDEN_RESIZING, drawn())
    }

    private companion object {
        val GOLDEN_ONE_REGION =
            listOf(
                "rect 10.0,20.0,110.0,80.0 [color=1342242815 style=FILL width=0.0 cap=null aa=false]",
                "rect 10.0,20.0,110.0,80.0 [color=-16711681 style=STROKE width=1.5 cap=null aa=true]",
                "circle 25.0,47.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 25.0,47.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,47.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 225.0,47.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 25.0,167.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 25.0,167.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,167.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 225.0,167.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,47.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,47.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,167.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,167.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 25.0,107.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 25.0,107.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,107.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 225.0,107.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,47.0 r=6.0 [color=-65536 style=FILL width=0.0 cap=null aa=true]",
                "line 223.0,45.0,227.0,49.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
                "line 227.0,45.0,223.0,49.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
            )
        val GOLDEN_EMPTY_REGION_FIRST =
            listOf(
                "rect 10.0,20.0,10.0,80.0 [color=1342242815 style=FILL width=0.0 cap=null aa=false]",
                "rect 10.0,20.0,10.0,80.0 [color=-16711681 style=STROKE width=1.5 cap=null aa=true]",
                "rect 30.0,40.0,90.0,100.0 [color=1342242815 style=FILL width=0.0 cap=null aa=false]",
                "rect 30.0,40.0,90.0,100.0 [color=-16711681 style=STROKE width=1.5 cap=null aa=true]",
                "circle 65.0,87.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 65.0,87.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 185.0,87.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 185.0,87.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 65.0,207.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 65.0,207.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 185.0,207.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 185.0,207.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,87.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,87.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,207.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,207.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 65.0,147.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 65.0,147.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 185.0,147.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 185.0,147.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 185.0,87.0 r=6.0 [color=-65536 style=FILL width=0.0 cap=null aa=true]",
                "line 183.0,85.0,187.0,89.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
                "line 187.0,85.0,183.0,89.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
            )
        val GOLDEN_RESIZING =
            listOf(
                "rect 10.0,20.0,110.0,80.0 [color=1342242815 style=FILL width=0.0 cap=null aa=false]",
                "rect 10.0,20.0,110.0,80.0 [color=-16711681 style=STROKE width=1.5 cap=null aa=true]",
                "rect 30.0,40.0,90.0,100.0 [color=1342242815 style=FILL width=0.0 cap=null aa=false]",
                "rect 30.0,40.0,90.0,100.0 [color=-16711681 style=STROKE width=1.5 cap=null aa=true]",
                "circle 25.0,47.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 25.0,47.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,47.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 225.0,47.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 25.0,167.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 25.0,167.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,167.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 225.0,167.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,47.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,47.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,167.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,167.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 25.0,107.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 25.0,107.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,107.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 225.0,107.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 65.0,87.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 65.0,87.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 185.0,87.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 185.0,87.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 65.0,207.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 65.0,207.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 185.0,207.0 r=4.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 185.0,207.0 r=4.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,87.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,87.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 125.0,207.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 125.0,207.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 65.0,147.0 r=2.0 [color=-1 style=FILL width=0.0 cap=null aa=true]",
                "circle 65.0,147.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 185.0,147.0 r=2.0 [color=-16711681 style=FILL width=0.0 cap=null aa=true]",
                "circle 185.0,147.0 r=2.0 [color=-1 style=STROKE width=1.0 cap=null aa=true]",
                "circle 225.0,47.0 r=6.0 [color=-65536 style=FILL width=0.0 cap=null aa=true]",
                "line 223.0,45.0,227.0,49.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
                "line 227.0,45.0,223.0,49.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
                "circle 185.0,87.0 r=6.0 [color=-65536 style=FILL width=0.0 cap=null aa=true]",
                "line 183.0,85.0,187.0,89.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
                "line 187.0,85.0,183.0,89.0 [color=-1 style=STROKE width=1.0 cap=ROUND aa=true]",
            )
    }
}
