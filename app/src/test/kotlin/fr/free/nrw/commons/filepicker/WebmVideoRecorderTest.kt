package fr.free.nrw.commons.filepicker

import android.app.Activity
import android.content.Intent
import android.util.Size
import android.view.Surface
import androidx.activity.result.ActivityResult
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class WebmVideoRecorderTest {
    @Test
    fun computeOrientationHint_backAndFrontCamera() {
        assertEquals(
            90,
            WebmVideoRecorder.computeOrientationHint(90, Surface.ROTATION_0, false),
        )
        assertEquals(
            0,
            WebmVideoRecorder.computeOrientationHint(90, Surface.ROTATION_90, false),
        )
        assertEquals(
            270,
            WebmVideoRecorder.computeOrientationHint(270, Surface.ROTATION_0, true),
        )
        assertEquals(
            0,
            WebmVideoRecorder.computeOrientationHint(270, Surface.ROTATION_90, true),
        )
    }

    @Test
    fun chooseVideoSize_prefers720pAndCapsAt1080p() {
        val choices = arrayOf(Size(3840, 2160), Size(1920, 1080), Size(1280, 720), Size(640, 480))
        assertEquals(Size(1280, 720), WebmVideoRecorder.chooseVideoSize(choices))

        val without720p = arrayOf(Size(3840, 2160), Size(1920, 1080), Size(640, 480))
        assertEquals(Size(1920, 1080), WebmVideoRecorder.chooseVideoSize(without720p))
    }

    @Test
    fun formatDuration_formatsMinutesAndSeconds() {
        assertEquals("00:00", RecordVideoActivity.formatDuration(0))
        assertEquals("00:09", RecordVideoActivity.formatDuration(9))
        assertEquals("01:05", RecordVideoActivity.formatDuration(65))
    }

    @Test
    fun onVideoRecordedFromCamera_handlesSuccessAndCancel() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val callbacks: FilePicker.Callbacks = mock()
        val tempFile = File.createTempFile("test_video", ".webm")
        tempFile.deleteOnExit()

        val okResult =
            ActivityResult(
                Activity.RESULT_OK,
                Intent().putExtra(RecordVideoActivity.EXTRA_VIDEO_PATH, tempFile.absolutePath),
            )
        RecordVideoActivity.onVideoRecordedFromCamera(okResult, activity, callbacks)

        val filesCaptor = argumentCaptor<List<UploadableFile>>()
        verify(callbacks).onImagesPicked(
            filesCaptor.capture(),
            eq(FilePicker.ImageSource.CAMERA_IMAGE),
            any(),
        )
        assertEquals(
            tempFile.absolutePath,
            filesCaptor.firstValue
                .single()
                .file.absolutePath,
        )

        val cancelResult = ActivityResult(Activity.RESULT_CANCELED, null)
        RecordVideoActivity.onVideoRecordedFromCamera(cancelResult, activity, callbacks)
        verify(callbacks).onCanceled(eq(FilePicker.ImageSource.CAMERA_IMAGE), any())
    }
}
