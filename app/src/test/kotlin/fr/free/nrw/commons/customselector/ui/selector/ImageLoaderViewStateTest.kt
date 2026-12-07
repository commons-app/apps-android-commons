package fr.free.nrw.commons.customselector.ui.selector

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.customselector.database.NotForUploadStatusDao
import fr.free.nrw.commons.customselector.database.UploadedStatus
import fr.free.nrw.commons.customselector.database.UploadedStatusDao
import fr.free.nrw.commons.customselector.helper.ImageHelper
import fr.free.nrw.commons.customselector.model.Image
import fr.free.nrw.commons.customselector.ui.adapter.ImageAdapter.ImageViewHolder
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.upload.FileUtilsWrapper
import io.reactivex.Single
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Date

/**
 * How queryAndSetView shows a picture of the custom picker for each state of the caches,
 * the database tables and Commons.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@ExperimentalCoroutinesApi
class ImageLoaderViewStateTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val mediaClient = mock<MediaClient>()
    private val uploadedStatusDao = mock<UploadedStatusDao>()
    private val notForUploadStatusDao = mock<NotForUploadStatusDao>()
    private val fileUtilsWrapper = mock<FileUtilsWrapper>()
    private val preferences = mock<SharedPreferences>()
    private val contentResolver = mock<ContentResolver>()
    private val context = mock<Context>()
    private val holder = mock<ImageViewHolder>()
    private val uri = mock<Uri>()
    private val image = Image(1, "test", uri, "test", 0, "test")
    private lateinit var imageLoader: ImageLoader
    private lateinit var mapResult: HashMap<String, ImageLoader.Result>
    private lateinit var mapHolderImage: HashMap<ImageViewHolder, Image>

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        whenever(context.contentResolver).thenReturn(contentResolver)
        whenever(context.getSharedPreferences(ImageHelper.CUSTOM_SELECTOR_PREFERENCE_KEY, 0)).thenReturn(preferences)
        showAlreadyActionedImages(true)
        imageLoader =
            ImageLoader(mediaClient, mock(), fileUtilsWrapper, uploadedStatusDao, notForUploadStatusDao, context)
        // The SHA1s are already known, so no file is read
        Whitebox.getInternalState<HashMap<Uri, String>>(imageLoader, "mapImageSHA1")[uri] = ORIGINAL
        Whitebox.getInternalState<HashMap<Image, String>>(imageLoader, "mapModifiedImageSHA1")[image] = MODIFIED
        mapResult = Whitebox.getInternalState(imageLoader, "mapResult")
        mapHolderImage = Whitebox.getInternalState(imageLoader, "mapHolderImage")
        runBlocking {
            whenever(uploadedStatusDao.getUploadedFromImageSHA1(any())).thenReturn(null)
            whenever(notForUploadStatusDao.find(any())).thenReturn(0)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uploadedInTheTableShowsUploadedWithoutAskingCommons() {
        uploadedStatus(UploadedStatus(ORIGINAL, MODIFIED, true, false, Date()))

        query()

        verify(holder).itemUploaded()
        verify(mediaClient, never()).checkFileExistsUsingSha(any())
    }

    @Test
    fun uploadedIsNotShownWhenHandledPicturesAreHidden() {
        showAlreadyActionedImages(false)
        uploadedStatus(UploadedStatus(ORIGINAL, MODIFIED, false, true, Date()))

        query()

        verify(holder, never()).itemUploaded()
        verify(holder, times(2)).itemNotUploaded()
    }

    @Test
    fun recentNotUploadedEntryIsTrustedWithoutAskingCommons() {
        uploadedStatus(UploadedStatus(ORIGINAL, MODIFIED, false, false, Date()))

        query()

        verify(holder, times(2)).itemNotUploaded()
        verify(mediaClient, never()).checkFileExistsUsingSha(any())
    }

    @Test
    fun oldNotUploadedEntryIsCheckedAgainWithItsModifiedSha1() {
        uploadedStatus(UploadedStatus(ORIGINAL, "saved-modified", false, false, Date(0)))
        onCommons(ORIGINAL, false)
        onCommons("saved-modified", true)

        query()

        verify(holder).itemUploaded()
        assertInserted(UploadedStatus(ORIGINAL, "saved-modified", false, true))
    }

    @Test
    fun originalFoundOnCommonsIsSavedAndShownUploaded() {
        onCommons(ORIGINAL, true)

        query()

        verify(holder).itemUploaded()
        verify(mediaClient, never()).checkFileExistsUsingSha(MODIFIED)
        assertInserted(UploadedStatus(ORIGINAL, MODIFIED, true, false))
        assertEquals(ImageLoader.Result.TRUE, mapResult[ORIGINAL])
    }

    @Test
    fun modifiedFoundOnCommonsIsSavedAndShownUploaded() {
        onCommons(ORIGINAL, false)
        onCommons(MODIFIED, true)

        query()

        verify(holder).itemUploaded()
        assertInserted(UploadedStatus(ORIGINAL, MODIFIED, false, true))
        assertEquals(ImageLoader.Result.FALSE, mapResult[ORIGINAL])
        assertEquals(ImageLoader.Result.TRUE, mapResult[MODIFIED])
    }

    @Test
    fun notOnCommonsIsSavedAndShownNotUploaded() {
        onCommons(ORIGINAL, false)
        onCommons(MODIFIED, false)

        query()

        verify(holder, never()).itemUploaded()
        assertInserted(UploadedStatus(ORIGINAL, MODIFIED, false, false))
    }

    @Test
    fun networkErrorOnTheModifiedSha1SavesNothing() {
        onCommons(ORIGINAL, false)
        whenever(mediaClient.checkFileExistsUsingSha(MODIFIED)).thenReturn(Single.error(IOException("offline")))

        query()

        verify(holder, never()).itemUploaded()
        runBlocking { verify(uploadedStatusDao, never()).insertUploaded(any()) }
        assertEquals(ImageLoader.Result.ERROR, mapResult[MODIFIED])
    }

    @Test
    fun cachedCommonsResultsAreUsedWithoutAskingAgain() {
        mapResult[ORIGINAL] = ImageLoader.Result.FALSE
        mapResult[MODIFIED] = ImageLoader.Result.TRUE

        query()

        verify(holder).itemUploaded()
        verify(mediaClient, never()).checkFileExistsUsingSha(any())
        assertInserted(UploadedStatus(ORIGINAL, MODIFIED, false, true))
    }

    @Test
    fun notForUploadIsShownOnlyWhenHandledPicturesAreShown() {
        uploadedStatus(UploadedStatus(ORIGINAL, MODIFIED, false, false, Date()))
        runBlocking { whenever(notForUploadStatusDao.find(ORIGINAL)).thenReturn(1) }

        query()
        verify(holder).itemNotForUpload()

        showAlreadyActionedImages(false)
        query()
        verify(holder).itemNotForUpload()
        verify(holder, times(3)).itemForUpload()
    }

    @Test
    fun pictureInTheUploadQueueIsShownUploading() {
        uploadedStatus(UploadedStatus(ORIGINAL, MODIFIED, false, false, Date()))
        val other = Contribution(media = Media(), contentUri = mock())
        val same = Contribution(media = Media(), contentUri = uri)

        query(listOf(other, same))

        verify(holder).itemUploading()
        // Once for the reset and once for the other picture
        verify(holder, times(2)).itemNotUploading()
    }

    @Test
    fun pictureNotInTheUploadQueueIsShownNotUploading() {
        uploadedStatus(UploadedStatus(ORIGINAL, MODIFIED, false, false, Date()))

        query(listOf(Contribution(media = Media(), contentUri = mock())))

        verify(holder, never()).itemUploading()
        verify(holder, times(2)).itemNotUploading()
    }

    @Test
    fun holderBoundToAnotherPictureMeanwhileIsLeftAlone() {
        val other = Image(2, "other", mock(), "other", 0, "other")
        runBlocking {
            whenever(uploadedStatusDao.getUploadedFromImageSHA1(any())).thenAnswer {
                mapHolderImage[holder] = other
                UploadedStatus(ORIGINAL, MODIFIED, true, false, Date())
            }
        }

        query()

        verify(holder, never()).itemUploaded()
        runBlocking { verify(notForUploadStatusDao, never()).find(any()) }
    }

    @Test
    fun pictureThatCanNotBeReadIsLeftAlone() {
        Whitebox.getInternalState<HashMap<Uri, String>>(imageLoader, "mapImageSHA1").clear()
        whenever(contentResolver.openInputStream(uri)).thenThrow(FileNotFoundException())

        query()

        runBlocking { verify(uploadedStatusDao, never()).getUploadedFromImageSHA1(any()) }
        verify(holder, times(1)).itemNotUploaded()
    }

    private fun query(uploading: List<Contribution> = emptyList()) {
        imageLoader.queryAndSetView(holder, image, dispatcher, dispatcher, uploading)
    }

    private fun showAlreadyActionedImages(show: Boolean) {
        whenever(preferences.getBoolean(ImageHelper.SHOW_ALREADY_ACTIONED_IMAGES_PREFERENCE_KEY, true)).thenReturn(show)
    }

    private fun uploadedStatus(status: UploadedStatus) {
        runBlocking { whenever(uploadedStatusDao.getUploadedFromImageSHA1(ORIGINAL)).thenReturn(status) }
    }

    private fun onCommons(
        sha1: String,
        exists: Boolean,
    ) {
        whenever(mediaClient.checkFileExistsUsingSha(sha1)).thenReturn(Single.just(exists))
    }

    private fun assertInserted(expected: UploadedStatus) {
        val captor = argumentCaptor<UploadedStatus>()
        runBlocking { verify(uploadedStatusDao).insertUploaded(captor.capture()) }
        val saved = captor.firstValue
        assertEquals(
            listOf(expected.imageSHA1, expected.modifiedImageSHA1, expected.imageResult, expected.modifiedImageResult),
            listOf(saved.imageSHA1, saved.modifiedImageSHA1, saved.imageResult, saved.modifiedImageResult),
        )
    }

    private companion object {
        const val ORIGINAL = "original-sha1"
        const val MODIFIED = "modified-sha1"
    }
}
