package fr.free.nrw.commons.actions

import android.os.Looper
import androidx.fragment.app.FragmentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class HCaptchaSolverTest {
    private class Shown(
        val activity: FragmentActivity,
        val onSolved: (String?) -> Unit,
        val onClosed: () -> Unit,
    )

    private val solver = HCaptchaSolver()
    private val shown = mutableListOf<Shown>()

    init {
        solver.opener =
            CaptchaOpener { activity, _, onSolved, onClosed ->
                shown.add(Shown(activity, onSolved, onClosed))
                val hide: () -> Unit = {}
                hide
            }
    }

    private fun newActivity(): FragmentActivity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()

    /** Runs [HCaptchaSolver.solve] off the main thread, the way the edit code calls it. */
    private fun startSolve(): Pair<Thread, AtomicReference<String?>> {
        val result = AtomicReference<String?>("not set")
        val worker = thread { result.set(solver.solve("site-key")) }
        return worker to result
    }

    private fun waitForShown(count: Int) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (shown.size >= count) return
            Thread.sleep(10)
        }
        assertTrue("CAPTCHA was not shown $count time(s)", shown.size >= count)
    }

    @Test
    fun `background work gets no token right away when the app is not open`() {
        val result = AtomicReference<String?>("not set")
        val worker = thread { result.set(solver.whileAppIsOpen.solve("site-key")) }
        worker.join(5_000)

        assertNull(result.get())
        assertTrue(shown.isEmpty())
    }

    @Test
    fun `background work shows the CAPTCHA while the app is open`() {
        val screen = newActivity()
        solver.onActivityStarted(screen)
        solver.onActivityResumed(screen)

        val result = AtomicReference<String?>("not set")
        val worker = thread { result.set(solver.whileAppIsOpen.solve("site-key")) }
        waitForShown(1)
        shown.single().onSolved("token-1")
        worker.join(5_000)

        assertEquals("token-1", result.get())
    }

    @Test
    fun `solved CAPTCHA returns its token`() {
        val screen = newActivity()
        solver.onActivityResumed(screen)

        val (worker, result) = startSolve()
        waitForShown(1)
        shown.single().onSolved("token-1")
        worker.join(5_000)

        assertEquals("token-1", result.get())
    }

    @Test
    fun `CAPTCHA closed by the user returns no token`() {
        val screen = newActivity()
        solver.onActivityResumed(screen)

        val (worker, result) = startSolve()
        waitForShown(1)
        shown.single().onClosed()
        worker.join(5_000)

        assertNull(result.get())
        assertEquals(1, shown.size)
    }

    @Test
    fun `CAPTCHA moves to the next screen when the edit screen finishes while it is open`() {
        // Coordinates edits: the picker shows the CAPTCHA and finishes as soon as the user taps check
        val picker = newActivity()
        solver.onActivityResumed(picker)

        val (worker, result) = startSolve()
        waitForShown(1)
        assertSame(picker, shown.single().activity)

        picker.finish()
        solver.onActivityPaused(picker)
        // The SDK reports the dialog closed when its screen goes away
        shown.single().onClosed()
        solver.onActivityDestroyed(picker)
        waitForShown(1)
        assertTrue("solve must keep waiting, not return null", worker.isAlive)
        assertEquals(1, shown.size)

        val nextScreen = newActivity()
        solver.onActivityResumed(nextScreen)
        waitForShown(2)
        assertSame(nextScreen, shown[1].activity)

        shown[1].onSolved("token-2")
        worker.join(5_000)
        assertEquals("token-2", result.get())
    }

    @Test
    fun `CAPTCHA waits for the next screen when no screen is open yet`() {
        val (worker, result) = startSolve()
        repeat(20) { shadowOf(Looper.getMainLooper()).idle() }
        assertTrue(shown.isEmpty())

        val screen = newActivity()
        solver.onActivityResumed(screen)
        waitForShown(1)
        shown.single().onSolved("token-3")
        worker.join(5_000)

        assertEquals("token-3", result.get())
    }
}
