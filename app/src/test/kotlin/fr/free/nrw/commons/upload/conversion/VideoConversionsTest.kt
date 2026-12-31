package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.net.Uri
import android.os.Parcel
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.filepicker.PickedFiles
import fr.free.nrw.commons.filepicker.UploadableFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class VideoConversionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test
    fun aRunningConversionGivesItsProgress() {
        val info = workInfo(WorkInfo.State.RUNNING, progress = workDataOf(ConversionWorker.KEY_PROGRESS to 0.45f))

        assertEquals(ConversionState.Converting(0.45f), VideoConversions.toState(info, folder.newFile()))
    }

    @Test
    fun aWaitingConversionIsAtZero() {
        val info = workInfo(WorkInfo.State.ENQUEUED)

        assertEquals(ConversionState.Converting(0f), VideoConversions.toState(info, folder.newFile()))
    }

    @Test
    fun aFinishedConversionIsDone() {
        assertEquals(
            ConversionState.Done,
            VideoConversions.toState(workInfo(WorkInfo.State.SUCCEEDED), folder.newFile()),
        )
    }

    @Test
    fun aFailedConversionSaysWhy() {
        val info =
            workInfo(
                WorkInfo.State.FAILED,
                output = workDataOf(ConversionWorker.KEY_ERROR to ConversionWorker.ERROR_NO_SPACE),
            )

        assertEquals(
            ConversionState.Failed(ConversionWorker.ERROR_NO_SPACE),
            VideoConversions.toState(info, folder.newFile()),
        )
    }

    @Test
    fun aStoppedConversionIsCancelled() {
        assertEquals(
            ConversionState.Cancelled,
            VideoConversions.toState(workInfo(WorkInfo.State.CANCELLED), folder.newFile()),
        )
    }

    @Test
    fun aConversionWorkManagerForgotIsDoneIfTheWebmExists() {
        assertEquals(ConversionState.Done, VideoConversions.toState(null, folder.newFile("video.webm")))
    }

    @Test
    fun aConversionWorkManagerDoesNotKnowYetIsStarting() {
        assertEquals(
            ConversionState.Converting(0f),
            VideoConversions.toState(null, File(folder.root, "not-yet.webm")),
        )
    }

    @Test
    fun aSharedVideoBecomesAWebmToConvert() {
        val video = Uri.parse("content://com.example.files/VID_20261221_135716.mp4")

        val file = PickedFiles.videoToConvert(context, video)

        assertEquals(video, file.contentUri)
        assertTrue(file.convertsFromVideo)
        assertEquals("webm", file.file.extension)
        assertEquals(PickedFiles.tempImageDirectory(context), file.file.parentFile)
        assertFalse(file.file.exists())
    }

    @Test
    fun aVideoToConvertIsStillOneAfterTheScreenIsRotated() {
        val file = PickedFiles.videoToConvert(context, Uri.parse("content://com.example.files/video.mp4"))
        val parcel = Parcel.obtain()
        file.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)

        val restored = UploadableFile.CREATOR.createFromParcel(parcel)

        assertTrue(restored.convertsFromVideo)
        assertEquals(file.file, restored.file)
        parcel.recycle()
    }

    @Test
    fun aDiscardedVideoLosesItsConvertedWebm() {
        val file = UploadableFile(Uri.parse("content://com.example.files/video.mp4"), folder.newFile("video.webm"))
        file.convertsFromVideo = true

        VideoConversions.discard(context, file)

        assertFalse(file.file.exists())
    }

    @Test
    fun discardingLeavesAFileThatIsNotAConvertedVideoAlone() {
        val picture = UploadableFile(Uri.parse("content://com.example.files/photo.jpg"), folder.newFile("photo.jpg"))

        VideoConversions.discard(context, picture)

        assertTrue(picture.file.exists())
    }

    @Test
    fun theTrimIsKeptWhenTheScreenIsRecreated() {
        val file = PickedFiles.videoToConvert(context, Uri.parse("content://com.example.files/video.mp4"))
        file.trim = TrimRange(2_000_000L, 5_000_000L)
        val parcel = Parcel.obtain()
        file.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)

        val restored = UploadableFile.CREATOR.createFromParcel(parcel)

        assertEquals(TrimRange(2_000_000L, 5_000_000L), restored.trim)
        parcel.recycle()
    }

    @Test
    fun anEarlierSuccessWithoutItsWebmIsNotDone() {
        assertEquals(
            ConversionState.Converting(0f),
            VideoConversions.toState(workInfo(WorkInfo.State.SUCCEEDED), File(folder.root, "deleted.webm")),
        )
    }

    private fun workInfo(
        state: WorkInfo.State,
        output: Data = Data.EMPTY,
        progress: Data = Data.EMPTY,
    ) = WorkInfo(UUID.randomUUID(), state, emptySet(), output, progress)
}
