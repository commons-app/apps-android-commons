package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.upload.UploadActivity
import fr.free.nrw.commons.upload.UploadItem
import fr.free.nrw.commons.upload.UploadMediaDetailAdapter
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File

/**
 * Unit tests for [UploadMediaDetailFragment.initializeFragment].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadMediaDetailFragmentInitializeUnitTest {
    private lateinit var fragment: UploadMediaDetailFragment
    private lateinit var layoutInflater: LayoutInflater
    private lateinit var context: Context

    @Mock
    private lateinit var presenter: UploadMediaDetailsContract.UserActionListener

    @Mock
    private lateinit var callback: UploadMediaDetailFragment.UploadMediaDetailFragmentCallback

    @Mock
    private lateinit var uploadMediaDetailAdapter: UploadMediaDetailAdapter

    @Mock
    private lateinit var defaultKvStore: JsonKvStore

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = ApplicationProvider.getApplicationContext()
        OkHttpConnectionFactory.CLIENT = createTestClient()

        val activity = Robolectric.buildActivity(UploadActivity::class.java).create().get()
        layoutInflater = LayoutInflater.from(activity)

        fragment = UploadMediaDetailFragment()
        activity.supportFragmentManager
            .beginTransaction()
            .add(fragment, null)
            .commit()

        Whitebox.setInternalState(fragment, "uploadMediaDetailAdapter", uploadMediaDetailAdapter)
        Whitebox.setInternalState(fragment, "defaultKvStore", defaultKvStore)
        `when`(defaultKvStore.getString("description_language", "")).thenReturn("en")
        `when`(defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("en")
        fragment.recentLanguagesDao = mock()
        Whitebox.setInternalState(fragment, "voiceInputResultLauncher", mock<ActivityResultLauncher<Intent>>())
    }

    @Test
    fun testInitializeFragmentConfiguresButtonsLocationAndEditAlpha() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val root = fragment.onCreateView(layoutInflater, null, null)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.totalNumberOfSteps).thenReturn(5)

        val jpegFile: UploadableFile = mock()
        `when`(jpegFile.hasLocation()).thenReturn(true)
        `when`(jpegFile.getFilePath()).thenReturn(fileWithBytes(".jpg", JPEG_BYTES))
        fragment.uploadableFile = jpegFile
        fragment.indexOfFragment = 0

        fragment.initializeFragment()

        Assert.assertFalse(root.findViewById<View>(R.id.btn_previous).isEnabled)
        Assert.assertEquals(
            context.getString(R.string.edit_location),
            root.findViewById<TextView>(R.id.location_text_view).text.toString(),
        )
        Assert.assertEquals(1.0f, root.findViewById<View>(R.id.ll_edit_image).alpha, 0.01f)
        Assert.assertEquals(View.VISIBLE, root.findViewById<View>(R.id.btn_copy_subsequent_media).visibility)
    }

    @Test
    fun testInitializeFragmentNonJpegLastMediaDisablesEditAlphaAndHidesCopy() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val root = fragment.onCreateView(layoutInflater, null, null)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.totalNumberOfSteps).thenReturn(5)

        val pngFile: UploadableFile = mock()
        `when`(pngFile.hasLocation()).thenReturn(false)
        `when`(pngFile.getFilePath()).thenReturn(fileWithBytes(".png", PNG_BYTES))
        fragment.uploadableFile = pngFile
        fragment.indexOfFragment = 1

        fragment.initializeFragment()

        Assert.assertTrue(root.findViewById<View>(R.id.btn_previous).isEnabled)
        Assert.assertEquals(
            context.getString(R.string.add_location),
            root.findViewById<TextView>(R.id.location_text_view).text.toString(),
        )
        Assert.assertEquals(0.5f, root.findViewById<View>(R.id.ll_edit_image).alpha, 0.01f)
        Assert.assertEquals(View.GONE, root.findViewById<View>(R.id.btn_copy_subsequent_media).visibility)
    }

    @Test
    fun testInitializeFragmentDisablesEditAlphaForNonJpegBytesWithJpgExtension() {
        // PickedFiles defaults the cached file's extension to ".jpg" whenever the source
        // content URI's MIME type can't be resolved, even when the bytes are some other
        // format (see #6622). The ".jpg" extension alone must not enable lossless editing.
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val root = fragment.onCreateView(layoutInflater, null, null)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.totalNumberOfSteps).thenReturn(5)

        val mislabeledFile: UploadableFile = mock()
        `when`(mislabeledFile.hasLocation()).thenReturn(false)
        `when`(mislabeledFile.getFilePath()).thenReturn(fileWithBytes(".jpg", PNG_BYTES))
        fragment.uploadableFile = mislabeledFile
        fragment.indexOfFragment = 0

        fragment.initializeFragment()

        Assert.assertEquals(0.5f, root.findViewById<View>(R.id.ll_edit_image).alpha, 0.01f)
    }

    @Test
    fun testInitializeFragmentHidesEditImageAndLocationForAudio() {
        val root = initializeWithMimeType("audio/ogg")

        Assert.assertEquals(View.GONE, root.findViewById<View>(R.id.ll_container_actions).visibility)
    }

    @Test
    fun testInitializeFragmentShowsEditImageAndLocationForPictures() {
        val root = initializeWithMimeType("image/jpeg")

        Assert.assertEquals(View.VISIBLE, root.findViewById<View>(R.id.ll_container_actions).visibility)
    }

    @Test
    fun testOnImageProcessedShowsFileCardForAudio() {
        val root = initializeWithMimeType("audio/ogg")
        val uploadItem: UploadItem = mock()
        `when`(uploadItem.mimeType).thenReturn("audio/ogg")
        `when`(uploadItem.mediaUri).thenReturn(Uri.parse("/tmp/recording.ogg"))

        fragment.onImageProcessed(uploadItem)

        Assert.assertEquals(View.GONE, root.findViewById<View>(R.id.backgroundImage).visibility)
        Assert.assertEquals(View.VISIBLE, root.findViewById<View>(R.id.ll_file_card).visibility)
    }

    @Test
    fun testOnImageProcessedKeepsPreviewForPictures() {
        val root = initializeWithMimeType("image/jpeg")
        val uploadItem: UploadItem = mock()
        `when`(uploadItem.mimeType).thenReturn("image/jpeg")
        `when`(uploadItem.mediaUri).thenReturn(Uri.parse("/tmp/photo.jpg"))

        fragment.onImageProcessed(uploadItem)

        Assert.assertEquals(View.VISIBLE, root.findViewById<View>(R.id.backgroundImage).visibility)
        Assert.assertEquals(View.GONE, root.findViewById<View>(R.id.ll_file_card).visibility)
    }

    private fun initializeWithMimeType(mimeType: String): View {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val root = fragment.onCreateView(layoutInflater, null, null)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.totalNumberOfSteps).thenReturn(5)

        val file: UploadableFile = mock()
        `when`(file.getFilePath()).thenReturn("/tmp/file")
        `when`(file.getMimeType(fragment.requireContext())).thenReturn(mimeType)
        fragment.uploadableFile = file
        fragment.indexOfFragment = 0

        fragment.initializeFragment()
        return root
    }

    /** Writes [bytes] to a new temp file ending in [suffix] and returns its absolute path. */
    private fun fileWithBytes(
        suffix: String,
        bytes: ByteArray,
    ): String {
        val file = File.createTempFile("UploadMediaDetailFragmentTest", suffix)
        file.deleteOnExit()
        file.writeBytes(bytes)
        return file.absolutePath
    }

    private companion object {
        /** JPEG SOI marker followed by an APP0 marker, enough to satisfy [isJpegFile]. */
        val JPEG_BYTES = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

        /** PNG signature bytes, used as a stand-in for any non-JPEG content. */
        val PNG_BYTES = byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte())
    }
}
