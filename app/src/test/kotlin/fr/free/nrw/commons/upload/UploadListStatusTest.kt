package fr.free.nrw.commons.upload

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.ChunkInfo
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.upload.worker.NO_CONNECTION
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class UploadListStatusTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun oneUploadLeftSaysFileInTheSingular() {
        assertEquals("1 file uploading", uploadsLeftText(context, 1))
    }

    @Test
    fun severalUploadsLeftSayFilesInThePlural() {
        assertEquals("3 files uploading", uploadsLeftText(context, 3))
    }

    @Test
    fun uploadingShowsThePercentAndHowMuchIsSent() {
        val uploading = upload(Contribution.STATE_IN_PROGRESS, transferred = 18_000_000)

        assertEquals("Uploading · 45% · 18 MB of 40 MB", pendingStatusText(context, uploading))
    }

    @Test
    fun uploadThatHasNotSentAnythingYetSaysUploading() {
        assertEquals("Uploading", pendingStatusText(context, upload(Contribution.STATE_IN_PROGRESS)))
    }

    @Test
    fun queuedUploadSaysQueued() {
        assertEquals("Queued", pendingStatusText(context, upload(Contribution.STATE_QUEUED)))
    }

    @Test
    fun pausedUploadWithSentChunksSaysItContinuesFromThere() {
        val paused = upload(Contribution.STATE_PAUSED, transferred = 24_000_000, chunkInfo = CHUNKS)

        assertEquals("Paused · 60% · continues from here", pendingStatusText(context, paused))
    }

    @Test
    fun pausedUploadWithNothingKeptSaysPaused() {
        // Without the sent chunks it starts again from the beginning
        val paused = upload(Contribution.STATE_PAUSED, transferred = 24_000_000)

        assertEquals("Paused", pendingStatusText(context, paused))
    }

    @Test
    fun uploadWaitingForItsCaptionsSaysSo() {
        assertEquals(
            context.getString(R.string.upload_metadata_pending),
            pendingStatusText(context, upload(Contribution.STATE_METADATA_PENDING)),
        )
    }

    @Test
    fun failedUploadThatKeptItsPartSaysWhereRetryContinuesFrom() {
        val failed = failedUpload(errorInfo = NO_CONNECTION, chunkInfo = CHUNKS)

        assertEquals(
            context.getString(R.string.upload_failed_no_connection) +
                "\nStopped at 45% · Retry continues from there",
            failedStatusText(context, failed),
        )
    }

    @Test
    fun failedUploadWithoutItsPartOnlySaysWhy() {
        val failed = failedUpload(errorInfo = NO_CONNECTION, chunkInfo = null)

        assertEquals(context.getString(R.string.upload_failed_no_connection), failedStatusText(context, failed))
    }

    @Test
    fun failedUploadWithoutAReasonSaysFailed() {
        // Retry starts this one again from the beginning, so there is no "Stopped at" line
        val failed = failedUpload(errorInfo = null, chunkInfo = CHUNKS)

        assertEquals("Failed", failedStatusText(context, failed))
    }

    @Test
    fun queuedUploadThatKeptItsPartKeepsItsPercent() {
        // After Resume the upload waits as queued before it goes on from 60%
        val queued = upload(Contribution.STATE_QUEUED, transferred = 24_000_000, chunkInfo = CHUNKS)

        assertEquals(60, savedPartPercent(queued))
    }

    @Test
    fun uploadWithoutItsPartHasNoSavedPercent() {
        val queued = upload(Contribution.STATE_QUEUED, transferred = 24_000_000)

        assertEquals(null, savedPartPercent(queued))
    }

    @Test
    fun percentStaysBetween0And100() {
        assertEquals(0, uploadedPercent(10, 0))
        assertEquals(100, uploadedPercent(50, 40))
        assertEquals(45, uploadedPercent(18, 40))
    }

    private fun upload(
        state: Int,
        transferred: Long = 0,
        chunkInfo: ChunkInfo? = null,
    ) = Contribution(
        media = Media(filename = "Status test.webm"),
        state = state,
        transferred = transferred,
        chunkInfo = chunkInfo,
    ).apply { dataLength = 40_000_000 }

    private fun failedUpload(
        errorInfo: String?,
        chunkInfo: ChunkInfo?,
    ) = upload(Contribution.STATE_FAILED, transferred = 18_000_000, chunkInfo = chunkInfo)
        .apply { this.errorInfo = errorInfo }

    private companion object {
        val CHUNKS = ChunkInfo(null, 6, 10)
    }
}
