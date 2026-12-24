package fr.free.nrw.commons.upload.conversion

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import fr.free.nrw.commons.TestCommonsApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class ConversionWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun failsWithoutAVideo() {
        val result = run(workDataOf(ConversionWorker.KEY_TARGET to File(context.cacheDir, "a.webm").path))

        assertFailedWith(ConversionWorker.ERROR_BAD_INPUT, result)
    }

    @Test
    fun failsWithoutATargetFile() {
        val result = run(workDataOf(ConversionWorker.KEY_SOURCE to "content://media/external/video/media/1"))

        assertFailedWith(ConversionWorker.ERROR_BAD_INPUT, result)
    }

    @Test
    fun failsBeforeAndroid10WithoutWritingAFile() {
        val target = File(context.cacheDir, "old-phone.webm")

        val result =
            run(
                workDataOf(
                    ConversionWorker.KEY_SOURCE to "content://media/external/video/media/1",
                    ConversionWorker.KEY_TARGET to target.path,
                ),
            )

        assertFailedWith(ConversionWorker.ERROR_NOT_SUPPORTED, result)
        assertTrue(!target.exists())
    }

    @Test
    fun eachConversionHasItsOwnNotification() {
        val first = UUID.fromString("1b4e28ba-2fa1-11d2-883f-0016d3cca427")
        val second = UUID.fromString("6fa459ea-ee8a-3ca4-894e-db77e160355e")

        assertNotEquals(ConversionWorker.notificationIdOf(first), ConversionWorker.notificationIdOf(second))
        assertEquals(ConversionWorker.notificationIdOf(first), ConversionWorker.notificationIdOf(first))
    }

    @Test
    fun eachTargetFileHasItsOwnWork() {
        val first = ConversionWorker.workName(File("/a/one.webm"))
        val second = ConversionWorker.workName(File("/a/two.webm"))

        assertTrue(first != second)
    }

    private fun run(input: Data): ListenableWorker.Result =
        runBlocking {
            TestListenableWorkerBuilder<ConversionWorker>(context)
                .setInputData(input)
                .build()
                .doWork()
        }

    private fun assertFailedWith(
        error: String,
        result: ListenableWorker.Result,
    ) {
        assertTrue(result is ListenableWorker.Result.Failure)
        assertEquals(error, result.outputData.getString(ConversionWorker.KEY_ERROR))
    }
}
