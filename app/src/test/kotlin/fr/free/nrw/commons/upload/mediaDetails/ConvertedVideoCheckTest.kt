package fr.free.nrw.commons.upload.mediaDetails

import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.upload.UploadActivity
import fr.free.nrw.commons.upload.UploadMediaDetailAdapter
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File

/**
 * A shared phone video is checked (for example whether it is already on Commons) only once its
 * WebM is complete, because Commons keeps the checksum of the WebM, not of the phone video.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ConvertedVideoCheckTest {
    @Mock
    private lateinit var presenter: UploadMediaDetailsContract.UserActionListener

    @Mock
    private lateinit var callback: UploadMediaDetailFragment.UploadMediaDetailFragmentCallback

    private lateinit var activity: UploadActivity
    private lateinit var fragment: UploadMediaDetailFragment
    private lateinit var view: View

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        activity = Robolectric.buildActivity(UploadActivity::class.java).create().get()
        view = LayoutInflater.from(activity).inflate(R.layout.fragment_upload_media_detail_fragment, null)
        fragment = UploadMediaDetailFragment()
        activity.supportFragmentManager
            .beginTransaction()
            .add(fragment, null)
            .commit()
    }

    @Test
    fun aVideoBeingConvertedIsNotCheckedBeforeItsWebmIsComplete() {
        val video = UploadableFile(Uri.parse("content://com.example.files/video.mp4"), File("video.webm"))
        video.convertsFromVideo = true

        openPageFor(video)

        verify(presenter, never()).getImageQuality(any(), anyOrNull(), any())
    }

    @Test
    fun aPictureIsCheckedWhenItsPageOpens() {
        openPageFor(UploadableFile(Uri.parse("content://com.example.files/photo.jpg"), File("photo.jpg")))

        verify(presenter).getImageQuality(0, null, activity)
    }

    private fun openPageFor(file: UploadableFile) {
        shadowOf(Looper.getMainLooper()).idle()
        fragment.presenter = presenter
        fragment.uploadableFile = file
        Whitebox.setInternalState(fragment, "fragmentCallback", callback)
        val adapter = Mockito.mock(UploadMediaDetailAdapter::class.java)
        Whitebox.setInternalState(fragment, "uploadMediaDetailAdapter", adapter)
        Whitebox.setInternalState(fragment, "defaultKvStore", Mockito.mock(JsonKvStore::class.java))
        `when`(callback.getIndexInViewFlipper(fragment)).thenReturn(0)
        `when`(presenter.getImageQuality(0, null, activity)).thenReturn(true)

        fragment.onViewCreated(view, null)
    }
}
