package fr.free.nrw.commons.upload

import android.content.Context
import android.net.Uri
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.repository.DefaultUploadDepictionOperations
import fr.free.nrw.commons.upload.depicts.DepictsSelectionHandler
import fr.free.nrw.commons.upload.depicts.DepictsSession
import fr.free.nrw.commons.upload.structure.depictions.DepictModel
import fr.free.nrw.commons.wikidata.WikidataConstants.PENDING_WIKIDATA_PLACE_ID
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests prefill and placeholder depiction logic for a pending new Wikidata place. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class PendingWikidataItemPrefillTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val pendingItem =
        PendingWikidataItem(
            label = "Orb theatre",
            description = "theatre in Shibuya",
            languageCode = "en",
            instanceOfQid = "Q24354",
            instanceOfLabel = "musical theater",
            latitude = 35.658,
            longitude = 139.7016,
        )

    @Test
    fun `UploadMediaDetail prefills caption, description, and language from pending item`() {
        val detail = UploadMediaDetail(pendingItem)
        assertEquals("Orb theatre", detail.captionText)
        assertEquals("theatre in Shibuya", detail.descriptionText)
        assertEquals("en", detail.languageCode)
    }

    @Test
    fun `UploadModel prefills first upload detail and clears pending item on cleanUp`() {
        val context: Context = mock()
        val model =
            UploadModel(
                UploadModelLicenseDependencies(emptyList(), mock(), emptyMap()),
                UploadModelServiceDependencies(context, mock(), mock(), mock()),
            )
        model.pendingWikidataItem = pendingItem

        val file: UploadableFile = mock()
        whenever(file.getFilePath()).thenReturn("/tmp/orb.jpg")
        whenever(file.getMimeType(context)).thenReturn("image/jpeg")
        whenever(file.contentUri).thenReturn(Uri.parse("content://media/1"))

        val item = model.preProcessImage(file, null, null, null).blockingFirst()
        assertEquals("Orb theatre", item.uploadMediaDetails[0].captionText)
        assertEquals("theatre in Shibuya", item.uploadMediaDetails[0].descriptionText)
        assertEquals("en", item.uploadMediaDetails[0].languageCode)

        model.cleanUp()
        assertEquals(null, model.pendingWikidataItem)
    }

    @Test
    fun `getPlaceDepictions returns locked placeholder without sending placeholder id to Wikidata`() {
        val depictModel: DepictModel = mock()
        val model =
            UploadModel(
                UploadModelLicenseDependencies(emptyList(), mock(), emptyMap()),
                UploadModelServiceDependencies(mock(), mock(), mock(), mock()),
            )
        model.pendingWikidataItem = pendingItem
        whenever(depictModel.getPlaceDepictions(emptyList())).thenReturn(Single.just(emptyList()))

        val ops = DefaultUploadDepictionOperations(depictModel, model)
        val result = ops.getPlaceDepictions().blockingGet()

        assertEquals(1, result.size)
        assertEquals(PENDING_WIKIDATA_PLACE_ID, result[0].id)
        assertEquals("Orb theatre", result[0].name)
        assertEquals("theatre in Shibuya", result[0].description)
        assertTrue(result[0].isSelected)
        verify(depictModel).getPlaceDepictions(emptyList())
        verify(depictModel, never()).getPlaceDepictions(listOf(PENDING_WIKIDATA_PLACE_ID))
    }

    @Test
    fun `selectPlaceDepictions publishes placeholder even when depictedItems is initially null`() {
        val repository = mock<fr.free.nrw.commons.repository.UploadRepository>()
        val placeholder = pendingItem.toPlaceholderDepictedItem()
        whenever(repository.getPlaceDepictions()).thenReturn(Single.just(listOf(placeholder)))

        val session = DepictsSession()
        val handler = DepictsSelectionHandler(repository, session, Schedulers.trampoline(), Schedulers.trampoline())

        handler.selectPlaceDepictions()

        assertEquals(listOf(placeholder), session.depictedItems.value)
        verify(repository).onDepictItemClicked(placeholder, null)
    }
}
