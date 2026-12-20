package fr.free.nrw.commons.settings.sync

import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.customselector.database.NotForUploadStatus
import fr.free.nrw.commons.customselector.database.NotForUploadStatusDao
import fr.free.nrw.commons.customselector.database.UploadedStatus
import fr.free.nrw.commons.customselector.database.UploadedStatusDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureChecksumsBackupTest {
    private val uploadedStatusDao: UploadedStatusDao = mock()
    private val notForUploadStatusDao: NotForUploadStatusDao = mock()
    private val backup = PictureChecksumsBackup(uploadedStatusDao, notForUploadStatusDao)

    @Test
    fun collect_keepsSecondChecksumOnlyWhenCommonsHasADifferentFile() =
        runBlocking {
            whenever(notForUploadStatusDao.getAll()).thenReturn(listOf(NotForUploadStatus("skip")))
            whenever(uploadedStatusDao.getAllUploaded()).thenReturn(
                listOf(
                    UploadedStatus("edited", "published", false, true),
                    UploadedStatus("same", "same", true, true),
                    UploadedStatus("original", "local", true, false),
                ),
            )

            assertEquals(
                PictureChecksumsData(
                    notForUpload = listOf("skip"),
                    uploaded = listOf("edited:published", "same", "original"),
                ),
                backup.collect(1000),
            )
        }

    @Test
    fun collect_overTheSizeLimit_keepsNotForUploadFirstThenNewestUploads() =
        runBlocking {
            whenever(notForUploadStatusDao.getAll()).thenReturn(listOf(NotForUploadStatus("skip")))
            whenever(uploadedStatusDao.getAllUploaded()).thenReturn(
                listOf(
                    UploadedStatus("new1", "new1", true, true),
                    UploadedStatus("old1", "old1", true, true),
                ),
            )

            // Each entry takes 20 bytes, so only two of the three fit.
            assertEquals(
                PictureChecksumsData(notForUpload = listOf("skip"), uploaded = listOf("new1")),
                backup.collect(50),
            )
        }

    @Test
    fun restore_addsBothListsToTheDatabaseOldestFirst() =
        runBlocking {
            whenever(uploadedStatusDao.countUploadedBySourceSHA1(any())).thenReturn(0)

            backup.restore(
                PictureChecksumsData(notForUpload = listOf("skip"), uploaded = listOf("edited:published", "same")),
            )

            verify(notForUploadStatusDao).insert(NotForUploadStatus("skip"))
            val restored = argumentCaptor<UploadedStatus>()
            verify(uploadedStatusDao, times(2)).insertUploaded(restored.capture())
            assertEquals(
                listOf(
                    listOf("same", "same", true, true),
                    listOf("edited", "published", false, true),
                ),
                restored.allValues.map {
                    listOf(it.imageSHA1, it.modifiedImageSHA1, it.imageResult, it.modifiedImageResult)
                },
            )
        }

    @Test
    fun restore_keepsTheRowAlreadyOnTheDevice() =
        runBlocking {
            whenever(uploadedStatusDao.countUploadedBySourceSHA1("same")).thenReturn(1)

            backup.restore(PictureChecksumsData(uploaded = listOf("same")))

            verify(uploadedStatusDao, never()).insertUploaded(any())
        }
}
