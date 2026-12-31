package fr.free.nrw.commons.customselector.helper

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.TestUtility.setFinalStatic
import fr.free.nrw.commons.createTestClient
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.powermock.core.classloader.annotations.PrepareForTest
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@PrepareForTest(OnSwipeTouchListener::class)
internal class OnSwipeTouchListenerTest {
    private lateinit var context: Context
    private lateinit var onSwipeTouchListener: OnSwipeTouchListener
    private lateinit var gesListener: OnSwipeTouchListener.GestureListener

    @Mock
    private lateinit var gestureDetector: GestureDetector

    @Mock
    private lateinit var view: View

    @Mock
    private lateinit var motionEvent1: MotionEvent

    @Mock
    private lateinit var motionEvent2: MotionEvent

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()

        context = ApplicationProvider.getApplicationContext()
        onSwipeTouchListener = OnSwipeTouchListener(context)
        gesListener = OnSwipeTouchListener(context).GestureListener()
        setFinalStatic(
            OnSwipeTouchListener::class.java.getDeclaredField("gestureDetector"),
            gestureDetector,
        )
    }

    /**
     * Test onTouch
     */
    @Test
    fun onTouch() {
        val motionEvent = MotionEvent.obtain(200, 300, MotionEvent.ACTION_MOVE, 15.0f, 10.0f, 0)
        val func =
            onSwipeTouchListener.javaClass.getDeclaredMethod(
                "onTouch",
                View::class.java,
                MotionEvent::class.java,
            )
        func.isAccessible = true
        func.invoke(onSwipeTouchListener, view, motionEvent)
    }

    /**
     * Test onSwipeRight
     */
    @Test
    fun onSwipeRight() {
        onSwipeTouchListener.onSwipeRight()
    }

    /**
     * Test onSwipeLeft
     */
    @Test
    fun onSwipeLeft() {
        onSwipeTouchListener.onSwipeLeft()
    }

    /**
     * Test onSwipeUp
     */
    @Test
    fun onSwipeUp() {
        onSwipeTouchListener.onSwipeUp()
    }

    /**
     * Test onSwipeDown
     */
    @Test
    fun onSwipeDown() {
        onSwipeTouchListener.onSwipeDown()
    }

    /**
     * Test onDown
     */
    @Test
    fun onDown() {
        gesListener.onDown(motionEvent1)
    }

    /**
     * Test onFling for onSwipeRight
     */
    @Test
    fun `Test onFling for onSwipeRight`() {
        whenever(motionEvent1.x).thenReturn(1f)
        whenever(motionEvent2.x).thenReturn(110f)
        gesListener.onFling(motionEvent1, motionEvent2, 2000f, 0f)
    }

    /**
     * Test onFling for onSwipeLeft
     */
    @Test
    fun `Test onFling for onSwipeLeft`() {
        whenever(motionEvent1.x).thenReturn(110f)
        whenever(motionEvent2.x).thenReturn(1f)
        gesListener.onFling(motionEvent1, motionEvent2, 2000f, 0f)
    }

    /**
     * Test onFling for onSwipeDown
     */
    @Test
    fun `Test onFling for onSwipeDown`() {
        whenever(motionEvent1.y).thenReturn(1f)
        whenever(motionEvent2.y).thenReturn(110f)
        gesListener.onFling(motionEvent1, motionEvent2, 0f, 2000f)
    }

    /**
     * Test onFling for onSwipeUp
     */
    @Test
    fun `Test onFling for onSwipeUp`() {
        whenever(motionEvent1.y).thenReturn(110f)
        whenever(motionEvent2.y).thenReturn(1f)
        gesListener.onFling(motionEvent1, motionEvent2, 0f, 2000f)
    }

    /**
     * Test that a failing swipe callback does not propagate out of onFling
     */
    @Test
    fun `Test onFling swallows exceptions from swipe callbacks`() {
        val throwingListener =
            object : OnSwipeTouchListener(context) {
                override fun onSwipeRight() {
                    error("Swipe callback failed")
                }
            }
        whenever(motionEvent1.x).thenReturn(1f)
        whenever(motionEvent2.x).thenReturn(110f)
        throwingListener.GestureListener().onFling(motionEvent1, motionEvent2, 2000f, 0f)
    }

    @Test
    fun `Test onFling triggers the matching direction callbacks`() {
        val listener = RecordingSwipeListener(context)
        val gestures = listener.GestureListener()

        gestures.onFling(event(0f, 500f), event(1000f, 500f), 2000f, 0f)
        gestures.onFling(event(1000f, 500f), event(0f, 500f), -2000f, 0f)
        gestures.onFling(event(500f, 0f), event(500f, 1000f), 0f, 2000f)
        gestures.onFling(event(500f, 1000f), event(500f, 0f), 0f, -2000f)

        assertEquals(listOf("right", "left", "down", "up"), listener.swipes)
    }

    @Test
    fun `Test onFling ignores swipes below the distance threshold`() {
        val listener = RecordingSwipeListener(context)

        listener.GestureListener().onFling(event(0f, 0f), event(10f, 0f), 2000f, 0f)

        assertEquals(emptyList<String>(), listener.swipes)
    }

    @Test
    fun `Test onFling ignores swipes below the velocity threshold`() {
        val listener = RecordingSwipeListener(context)

        listener.GestureListener().onFling(event(0f, 0f), event(1000f, 0f), 500f, 0f)

        assertEquals(emptyList<String>(), listener.swipes)
    }

    private fun event(
        x: Float,
        y: Float,
    ): MotionEvent = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_MOVE, x, y, 0)

    private class RecordingSwipeListener(
        context: Context,
    ) : OnSwipeTouchListener(context) {
        val swipes = mutableListOf<String>()

        override fun onSwipeRight() {
            swipes += "right"
        }

        override fun onSwipeLeft() {
            swipes += "left"
        }

        override fun onSwipeUp() {
            swipes += "up"
        }

        override fun onSwipeDown() {
            swipes += "down"
        }
    }
}
