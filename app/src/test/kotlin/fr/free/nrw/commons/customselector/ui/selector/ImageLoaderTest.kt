package fr.free.nrw.commons.customselector.ui.selector

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.TestUtility.setFinalStatic
import fr.free.nrw.commons.customselector.database.NotForUploadStatusDao
import fr.free.nrw.commons.customselector.database.UploadedStatus
import fr.free.nrw.commons.customselector.database.UploadedStatusDao
import fr.free.nrw.commons.customselector.model.Image
import fr.free.nrw.commons.customselector.ui.adapter.ImageAdapter
import fr.free.nrw.commons.filepicker.PickedFiles
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.upload.FileProcessor
import fr.free.nrw.commons.upload.FileUtilsWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.BeforeAll
import org.junit.runner.RunWith
import org.mockito.BDDMockito
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito
import org.mockito.Mockito.mockStatic
import org.mockito.MockitoAnnotations
import org.powermock.core.classloader.annotations.PrepareForTest
import org.powermock.reflect.Whitebox
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Calendar
import java.util.Date

/**
 * Image Loader Test.
 */
@RunWith(RobolectricTestRunner::class)
@PrepareForTest(PickedFiles::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@ExperimentalCoroutinesApi
class ImageLoaderTest {
    @Mock
    private lateinit var uri: Uri

    @Mock
    private lateinit var mediaClient: MediaClient

    @Mock
    private lateinit var fileProcessor: FileProcessor

    @Mock
    private lateinit var fileUtilsWrapper: FileUtilsWrapper

    @Mock
    private lateinit var uploadedStatusDao: UploadedStatusDao

    @Mock
    private lateinit var notForUploadStatusDao: NotForUploadStatusDao

    @Mock
    private lateinit var holder: ImageAdapter.ImageViewHolder

    @Mock
    private lateinit var context: Context

    @Mock
    private lateinit var uploadableFile: UploadableFile

    @Mock
    private lateinit var inputStream: FileInputStream

    @Mock
    private lateinit var contentResolver: ContentResolver

    @ExperimentalCoroutinesApi
    private val testDispacher = StandardTestDispatcher()

    private lateinit var imageLoader: ImageLoader
    private var mapImageSHA1: HashMap<Uri, String> = HashMap()
    private var mapHolderImage: HashMap<ImageAdapter.ImageViewHolder, Image> = HashMap()
    private var mapResult: HashMap<String, ImageLoader.Result> = HashMap()
    private var mapModifiedImageSHA1: HashMap<Image, String> = HashMap()
    private lateinit var image: Image
    private lateinit var uploadedStatus: UploadedStatus
    private lateinit var mockedPickedFiles: MockedStatic<PickedFiles>

    /**
     * Setup before test.
     */
    @Before
    @BeforeAll
    @ExperimentalCoroutinesApi
    fun setup() {
        Dispatchers.setMain(testDispacher)
        MockitoAnnotations.initMocks(this)

        imageLoader =
            ImageLoader(
                mediaClient,
                fileProcessor,
                fileUtilsWrapper,
                uploadedStatusDao,
                notForUploadStatusDao,
                context,
            )
        uploadedStatus =
            UploadedStatus(
                "testSha1",
                "testSha1",
                false,
                false,
                Calendar.getInstance().time,
            )
        image = Image(1, "test", uri, "test", 0, "test")

        Whitebox.setInternalState(imageLoader, "mapImageSHA1", mapImageSHA1)
        Whitebox.setInternalState(imageLoader, "mapHolderImage", mapHolderImage)
        Whitebox.setInternalState(imageLoader, "mapModifiedImageSHA1", mapModifiedImageSHA1)
        Whitebox.setInternalState(imageLoader, "mapResult", mapResult)
        setFinalStatic(
            ImageLoader::class.java.getDeclaredField("context"),
            context,
        )
        whenever(contentResolver.openInputStream(uri)).thenReturn(inputStream)
        whenever(context.contentResolver).thenReturn(contentResolver)
        whenever(fileUtilsWrapper.getSHA1(inputStream)).thenReturn("testSha1")
        mockedPickedFiles = mockStatic(PickedFiles::class.java)
    }

    /**
     * Reset Dispatchers.
     */
    @After
    @ExperimentalCoroutinesApi
    fun tearDown() {
        Dispatchers.resetMain()
        mockedPickedFiles.close()
    }

    /**
     * Test queryAndSetView with upload Status as null.
     */
    @Test
    fun testQueryAndSetViewUploadedStatusNull() =
        TestScope(testDispacher).runTest {
            whenever(uploadedStatusDao.getUploadedFromImageSHA1(any())).thenReturn(null)
            whenever(notForUploadStatusDao.find(any())).thenReturn(0)
            mapModifiedImageSHA1[image] = "testSha1"
            mapImageSHA1[uri] = "testSha1"
            whenever(context.getSharedPreferences("custom_selector", 0))
                .thenReturn(Mockito.mock(SharedPreferences::class.java))

            mapResult["testSha1"] = ImageLoader.Result.TRUE
            imageLoader.queryAndSetView(holder, image, testDispacher, testDispacher, ArrayList())

            mapResult["testSha1"] = ImageLoader.Result.FALSE
            imageLoader.queryAndSetView(holder, image, testDispacher, testDispacher, ArrayList())
        }

    /**
     * Test queryAndSetView with upload Status not null (ie retrieved from table)
     */
    @Test
    fun testQueryAndSetViewUploadedStatusNotNull() =
        TestScope(testDispacher).runTest {
            whenever(uploadedStatusDao.getUploadedFromImageSHA1(any())).thenReturn(uploadedStatus)
            whenever(notForUploadStatusDao.find(any())).thenReturn(0)
            whenever(context.getSharedPreferences("custom_selector", 0))
                .thenReturn(Mockito.mock(SharedPreferences::class.java))
            imageLoader.queryAndSetView(holder, image, testDispacher, testDispacher, ArrayList())
        }

    /**
     * Test nextActionableImage
     */
    @Test
    fun testNextActionableImage() =
        TestScope(testDispacher).runTest {
            mapImageSHA1[uri] = "sourceHash"
            mapModifiedImageSHA1[image] = "modifiedHash"
            whenever(notForUploadStatusDao.find(any())).thenReturn(0)
            whenever(uploadedStatusDao.countUploadedBySourceSHA1("sourceHash")).thenReturn(0)
            whenever(uploadedStatusDao.findByModifiedImageSHA1(any(), any())).thenReturn(0)
            mapResult["sourceHash"] = ImageLoader.Result.FALSE
            mapResult["modifiedHash"] = ImageLoader.Result.FALSE

            suspend fun nextIndex() =
                imageLoader.nextActionableImage(listOf(image), testDispacher, testDispacher, 0, emptyList())

            Assert.assertEquals(0, nextIndex())

            whenever(notForUploadStatusDao.find(any())).thenReturn(1)
            Assert.assertEquals(-1, nextIndex())

            whenever(notForUploadStatusDao.find(any())).thenReturn(0)
            whenever(uploadedStatusDao.countUploadedBySourceSHA1("sourceHash")).thenReturn(1)
            Assert.assertEquals(-1, nextIndex())

            whenever(uploadedStatusDao.countUploadedBySourceSHA1("sourceHash")).thenReturn(0)
            whenever(uploadedStatusDao.findByModifiedImageSHA1("modifiedHash", true)).thenReturn(1)
            Assert.assertEquals(-1, nextIndex())
        }

    @Test
    @ExperimentalCoroutinesApi
    fun redactionFailureDeletesCopyAndAllowsRetry() =
        TestScope(testDispacher).runTest {
            val copy = File.createTempFile("picker", ".png")
            whenever(PickedFiles.pickedExistingPicture(context, image.uri)).thenReturn(UploadableFile(uri, copy))
            val tags = fileProcessor.getExifTagsToRedact()
            Mockito
                .doAnswer { throw IOException("Redaction failed") }
                .doNothing()
                .`when`(fileProcessor)
                .redactExifTags(anyOrNull(), eq(tags), eq(copy.path))

            Assert.assertNull(imageLoader.getSHA1(image, testDispacher))
            Assert.assertFalse(copy.exists())
            Mockito.verifyNoInteractions(fileUtilsWrapper)

            whenever(fileUtilsWrapper.getFileInputStream(copy.path)).thenReturn(inputStream)
            whenever(fileUtilsWrapper.getSHA1(inputStream)).thenReturn("retry")
            Assert.assertEquals("retry", imageLoader.getSHA1(image, testDispacher))
        }

    /**
     * Test nextActionableImage skips an image that is on Commons although the tables do not know it
     * yet, and keeps the answer in the uploaded status table.
     */
    @Test
    fun testNextActionableImageSkipsImageFoundOnCommons() =
        TestScope(testDispacher).runTest {
            mapImageSHA1[uri] = "sourceHash"
            mapModifiedImageSHA1[image] = "modifiedHash"
            whenever(notForUploadStatusDao.find(any())).thenReturn(0)
            whenever(uploadedStatusDao.countUploadedBySourceSHA1(any())).thenReturn(0)
            whenever(uploadedStatusDao.findByModifiedImageSHA1(any(), any())).thenReturn(0)
            whenever(uploadedStatusDao.getUploadedFromImageSHA1(any())).thenReturn(null)
            mapResult["sourceHash"] = ImageLoader.Result.TRUE

            Assert.assertEquals(
                -1,
                imageLoader.nextActionableImage(listOf(image), testDispacher, testDispacher, 0, emptyList()),
            )
            verify(uploadedStatusDao).insertUploaded(any())
        }

    /**
     * Test nextActionableImage trusts a recent "not on Commons" answer and does not ask again.
     */
    @Test
    fun testNextActionableImageTrustsRecentNotFoundAnswer() =
        TestScope(testDispacher).runTest {
            mapImageSHA1[uri] = "sourceHash"
            mapModifiedImageSHA1[image] = "modifiedHash"
            whenever(notForUploadStatusDao.find(any())).thenReturn(0)
            whenever(uploadedStatusDao.countUploadedBySourceSHA1(any())).thenReturn(0)
            whenever(uploadedStatusDao.findByModifiedImageSHA1(any(), any())).thenReturn(0)
            whenever(uploadedStatusDao.getUploadedFromImageSHA1("sourceHash")).thenReturn(uploadedStatus)
            mapResult["sourceHash"] = ImageLoader.Result.TRUE

            Assert.assertEquals(
                0,
                imageLoader.nextActionableImage(listOf(image), testDispacher, testDispacher, 0, emptyList()),
            )
            verify(uploadedStatusDao, never()).insertUploaded(any())
        }

    /**
     * Test getSha1
     */
    @Test
    @ExperimentalCoroutinesApi
    fun testGetSha1() =
        TestScope(testDispacher).runTest {
            BDDMockito
                .given(PickedFiles.pickedExistingPicture(context, image.uri))
                .willReturn(UploadableFile(uri, File("ABC")))

            whenever(fileUtilsWrapper.getFileInputStream("ABC")).thenReturn(inputStream)
            whenever(fileUtilsWrapper.getSHA1(inputStream)).thenReturn("testSha1")

            Assert.assertEquals("testSha1", imageLoader.getSHA1(image, testDispacher))
            whenever(PickedFiles.pickedExistingPicture(context, Uri.parse("test"))).thenReturn(
                uploadableFile,
            )

            mapModifiedImageSHA1[image] = "testSha2"
            Assert.assertEquals("testSha2", imageLoader.getSHA1(image, testDispacher))
        }

    /**
     * Test getResultFromUploadedStatus.
     */
    @Test
    fun testGetResultFromUploadedStatus() {
        val func =
            imageLoader.javaClass.getDeclaredMethod(
                "getResultFromUploadedStatus",
                UploadedStatus::class.java,
            )
        func.isAccessible = true

        // test Result.INVALID
        uploadedStatus.lastUpdated = Date(0)
        Assert.assertEquals(
            ImageLoader.Result.INVALID,
            imageLoader.getResultFromUploadedStatus(uploadedStatus),
        )

        // test Result.TRUE
        uploadedStatus.imageResult = true
        Assert.assertEquals(
            ImageLoader.Result.TRUE,
            imageLoader.getResultFromUploadedStatus(uploadedStatus),
        )
    }
}
