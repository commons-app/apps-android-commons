package fr.free.nrw.commons.contributions

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import coil3.asImage
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = Application::class)
class SetWallpaperWorkerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun missingOrBlankUrlFailsAndReplacesProgress() {
        for (url in listOf(null, " ")) {
            val worker = worker(url)

            assertEquals(ListenableWorker.Result.failure(), runBlocking { worker.doWork() })
            assertEquals("Setting Wallpaper Failed", notificationTitle())
        }
    }

    @Test
    fun imageErrorFailsWithoutApplyingWallpaper() {
        val worker = worker()
        var applied = false
        worker.loadImage = { ErrorResult(null, it, IOException("fetch failed")) }
        worker.applyWallpaper = { applied = true }

        assertEquals(ListenableWorker.Result.failure(), runBlocking { worker.doWork() })
        assertFalse(applied)
        assertEquals("Setting Wallpaper Failed", notificationTitle())
    }

    @Test
    fun successfulDownloadAndApplicationSucceeds() {
        val worker = worker()
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        var applied: Bitmap? = null
        worker.loadImage = { SuccessResult(bitmap.asImage(), it) }
        worker.applyWallpaper = { applied = it }

        assertEquals(ListenableWorker.Result.success(), runBlocking { worker.doWork() })
        assertSame(bitmap, applied)
        assertEquals("Wallpaper Set", notificationTitle())
    }

    @Test
    fun wallpaperApplicationFailureFails() {
        val worker = worker()
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        worker.loadImage = { SuccessResult(bitmap.asImage(), it) }
        worker.applyWallpaper = { throw SecurityException("not allowed") }

        assertEquals(ListenableWorker.Result.failure(), runBlocking { worker.doWork() })
        assertEquals("Setting Wallpaper Failed", notificationTitle())
    }

    @Test
    fun cancellationDuringDownloadIsPropagatedAndClearsProgress() {
        val worker = worker()
        var applied = false
        worker.loadImage = { throw CancellationException("stopped") }
        worker.applyWallpaper = { applied = true }

        try {
            runBlocking { worker.doWork() }
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            assertFalse(applied)
            assertNull(notification())
        }
    }

    @Test
    fun cancellationDuringWallpaperApplicationIsPropagated() {
        val worker = worker()
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        worker.loadImage = { SuccessResult(bitmap.asImage(), it) }
        worker.applyWallpaper = { throw CancellationException("stopped") }

        try {
            runBlocking { worker.doWork() }
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            assertNull(notification())
        }
    }

    private fun worker(url: String? = "https://example.org/a.jpg"): SetWallpaperWorker =
        TestListenableWorkerBuilder<SetWallpaperWorker>(context)
            .setInputData(Data.Builder().putString("imageUrl", url).build())
            .build()

    private fun notification(): Notification? =
        shadowOf(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotification(1)

    private fun notificationTitle(): String? = notification()?.extras?.getString(Notification.EXTRA_TITLE)
}
