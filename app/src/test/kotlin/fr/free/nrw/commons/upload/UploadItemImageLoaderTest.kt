package fr.free.nrw.commons.upload

import android.app.Application
import android.content.Context
import android.net.Uri
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import coil3.Image
import coil3.ImageLoader
import coil3.intercept.Interceptor
import coil3.request.Disposable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Size
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import fr.free.nrw.commons.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = Application::class)
class UploadItemImageLoaderTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `null and blank sources use the fallback and replace the old request`() {
        for (source in listOf(null, "   ")) {
            val loader = mock(ImageLoader::class.java)
            `when`(loader.enqueue(any())).thenReturn(mock(Disposable::class.java))
            val view = ImageView(context)

            view.loadUploadItemImage(source, R.drawable.ic_image_black_24dp, loader)

            val request = argumentCaptor<ImageRequest>()
            verify(loader).enqueue(request.capture())
            assertNotNull(request.firstValue.target)
            assertNotNull(request.firstValue.fallback())
        }
    }

    @Test
    fun `source types are retained`() {
        assertEquals("https://example.org/a.jpg", resolveUploadItemImageData("https://example.org/a.jpg"))
        assertEquals(Uri.parse("content://media/7"), resolveUploadItemImageData("content://media/7"))
        assertEquals(Uri.parse("file:///cache/a.jpg"), resolveUploadItemImageData("file:///cache/a.jpg"))
        assertEquals(File("/cache/a.jpg"), resolveUploadItemImageData("/cache/a.jpg"))
    }

    @Test
    fun `nested OOM retries the same request at smaller bounded dimensions`() =
        runBlocking {
            val request = request()
            val error = ErrorResult(null, request, IOException("decode", OutOfMemoryError()))
            val success = SuccessResult(mock(Image::class.java), request)
            val sizes = mutableListOf<Size>()
            val chain =
                TestChain(request, Size(3000, 400), sizes) {
                    if (sizes.size == 1) error else success
                }

            assertSame(success, UploadItemOomRetryInterceptor.intercept(chain))
            assertEquals(listOf(Size(3000, 400), Size(512, 200)), sizes)
        }

    @Test
    fun `undefined dimensions retry at a valid bounded size`() =
        runBlocking {
            val request = request()
            val error = ErrorResult(null, request, OutOfMemoryError())
            val sizes = mutableListOf<Size>()
            val chain = TestChain(request, Size.ORIGINAL, sizes) { error }

            assertSame(error, UploadItemOomRetryInterceptor.intercept(chain))
            assertEquals(listOf(Size.ORIGINAL, Size(512, 512)), sizes)
        }

    @Test
    fun `io or security errors and unmarked requests are not retried`() =
        runBlocking {
            val cases = listOf(true to IOException(), true to SecurityException(), false to OutOfMemoryError())
            for ((marked, throwable) in cases) {
                val request = request(marked)
                val error = ErrorResult(null, request, throwable)
                val sizes = mutableListOf<Size>()
                val chain = TestChain(request, Size(10, 10), sizes) { error }

                assertSame(error, UploadItemOomRetryInterceptor.intercept(chain))
                assertEquals(1, sizes.size)
            }
        }

    @Test
    fun `cancellation before retry is propagated`() {
        var calls = 0
        try {
            runBlocking {
                val request = request()
                val chain =
                    TestChain(request, Size(10, 10), mutableListOf()) {
                        calls++
                        currentCoroutineContext().job.cancel()
                        ErrorResult(null, request, OutOfMemoryError())
                    }
                UploadItemOomRetryInterceptor.intercept(chain)
            }
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            assertEquals(1, calls)
        }
    }

    @Test
    fun `small fallback dimensions remain positive`() {
        assertEquals(Size(1, 1), calculateUploadItemFallbackSize(Size(1, 2)))
    }

    private fun request(marked: Boolean = true): ImageRequest =
        ImageRequest
            .Builder(context)
            .data("content://media/7")
            .apply { extras[uploadItemOomRetryKey] = marked }
            .build()

    private class TestChain(
        override val request: ImageRequest,
        override val size: Size,
        private val sizes: MutableList<Size>,
        private val respond: suspend () -> ImageResult,
    ) : Interceptor.Chain {
        override fun withRequest(request: ImageRequest): Interceptor.Chain = TestChain(request, size, sizes, respond)

        override fun withSize(size: Size): Interceptor.Chain = TestChain(request, size, sizes, respond)

        override suspend fun proceed(): ImageResult {
            sizes.add(size)
            return respond()
        }
    }
}
