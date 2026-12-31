package fr.free.nrw.commons.upload

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.net.Uri
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.kvstore.JsonKvStore
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = Application::class)
class UploadControllerTest {
    private val sessionManager = mock<SessionManager>()
    private val context = mock<Context>()
    private val store = mock<JsonKvStore>()
    private val contentResolver = mock<ContentResolver>()

    private lateinit var uploadController: UploadController

    @Before
    fun setup() {
        uploadController = UploadController(sessionManager, context, store)
    }

    @Ignore
    @Test
    fun startUpload() {
        val contribution = mock<Contribution>()
        val media = mock<Media>()
        whenever(contribution.media).thenReturn(media)
        whenever(media.author).thenReturn("Creator")
        whenever(context.contentResolver).thenReturn(contentResolver)
        uploadController.prepareMedia(contribution)
    }

    @Test
    fun `keeps already known data length without querying the content resolver`() {
        val contribution = mock<Contribution>()
        whenever(contribution.dataLength).thenReturn(2048L)

        assertEquals(2048L, invokeResolveDataLength(contribution))

        verify(contentResolver, never()).openAssetFileDescriptor(any(), any())
    }

    @Test
    fun `returns the stored length when the local uri is missing`() {
        val contribution = mock<Contribution>()
        whenever(contribution.dataLength).thenReturn(0L)
        whenever(contribution.localUri).thenReturn(null)

        assertEquals(0L, invokeResolveDataLength(contribution))

        verify(contentResolver, never()).openAssetFileDescriptor(any(), any())
    }

    @Test
    fun `reads the length from the asset file descriptor when available`() {
        val descriptor = mock<AssetFileDescriptor>()
        whenever(descriptor.length).thenReturn(4096L)
        whenever(contentResolver.openAssetFileDescriptor(any(), any())).thenReturn(descriptor)

        assertEquals(4096L, invokeResolveDataLength(contributionWithFile("/storage/photo.jpg")))
    }

    @Test
    fun `counts stream bytes when the descriptor length is unknown`() {
        val descriptor = mock<AssetFileDescriptor>()
        whenever(descriptor.length).thenReturn(-1L)
        whenever(contentResolver.openAssetFileDescriptor(any(), any())).thenReturn(descriptor)
        whenever(contentResolver.openInputStream(any()))
            .thenReturn(ByteArrayInputStream("hello".toByteArray()))

        assertEquals(5L, invokeResolveDataLength(contributionWithFile("/storage/photo.jpg")))
    }

    @Test
    fun `returns the stored length when no asset file descriptor can be opened`() {
        whenever(contentResolver.openAssetFileDescriptor(any(), any())).thenReturn(null)

        assertEquals(0L, invokeResolveDataLength(contributionWithFile("/storage/photo.jpg")))
    }

    @Test
    fun `returns the stored length when opening the file throws`() {
        whenever(contentResolver.openAssetFileDescriptor(any(), any()))
            .thenThrow(FileNotFoundException("permission denied"))

        assertEquals(0L, invokeResolveDataLength(contributionWithFile("/storage/photo.jpg")))
    }

    private fun contributionWithFile(path: String): Contribution {
        val contribution = mock<Contribution>()
        whenever(contribution.dataLength).thenReturn(0L)
        whenever(contribution.localUri).thenReturn(Uri.fromFile(File(path)))
        return contribution
    }

    private fun invokeResolveDataLength(contribution: Contribution): Long {
        val method =
            UploadController::class.java.getDeclaredMethod(
                "resolveDataLength",
                ContentResolver::class.java,
                Contribution::class.java,
            )
        method.isAccessible = true
        return method.invoke(uploadController, contentResolver, contribution) as Long
    }
}
