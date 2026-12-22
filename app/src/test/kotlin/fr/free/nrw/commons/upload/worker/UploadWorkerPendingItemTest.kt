package fr.free.nrw.commons.upload.worker

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.inOrder
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.db.AppDatabase
import fr.free.nrw.commons.db.Converters
import fr.free.nrw.commons.upload.FileUtilsWrapper
import fr.free.nrw.commons.upload.PendingWikidataItem
import fr.free.nrw.commons.upload.StashUploadResult
import fr.free.nrw.commons.upload.StashUploadState
import fr.free.nrw.commons.upload.UploadClient
import fr.free.nrw.commons.upload.UploadResult
import fr.free.nrw.commons.wikidata.ImageClaimResult
import fr.free.nrw.commons.wikidata.WikidataEditService
import fr.free.nrw.commons.wikidata.mwapi.MwException
import fr.free.nrw.commons.wikidata.mwapi.MwServiceError
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.reactivex.Completable
import io.reactivex.Observable
import io.reactivex.Single
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.Mockito.CALLS_REAL_METHODS
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Verifies post-upload ordering and failure handling for pending new Wikidata items. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class UploadWorkerPendingItemTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val gson = Gson()
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var worker: UploadWorker
    private lateinit var contribution: Contribution
    private val uploadClient = mock<UploadClient>()
    private val wikidataEditService = mock<WikidataEditService>()
    private val publishedMedia = Media(pageId = "1234", filename = "File:Orb_theatre.jpg")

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

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        mockkObject(Converters)
        every { Converters.getGson() } returns gson
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        worker = mock(defaultAnswer = CALLS_REAL_METHODS)
        ReflectionHelpers.setField(worker, "appContext", context)
        worker.uploadClient = uploadClient
        worker.wikidataEditService = wikidataEditService
        worker.contributionDao = database.contributionDao()
        worker.uploadedStatusDao = database.UploadedStatusDao()
        worker.fileUtilsWrapper = FileUtilsWrapper(context)
        worker.notificationHelper = mock()
        worker.mediaClient = mock()
        worker.placesRepository = mock()
        worker.categoryRedirectResolver = mock()
        whenever(worker.placesRepository.save(any())).thenReturn(Completable.complete())
        whenever(worker.placesRepository.fetchPlace(any())).thenReturn(null)
        whenever(worker.categoryRedirectResolver.resolve(any()))
            .thenAnswer { Single.just(it.getArgument<List<String>>(0)) }

        val file = temp.newFile("orb.jpg").apply { writeText("photo bytes") }
        contribution =
            Contribution(
                media = Media(filename = "Orb theatre.jpg", captions = mapOf("en" to "Orb theatre")),
                state = Contribution.STATE_IN_PROGRESS,
                localUri = Uri.fromFile(file),
                contentUri = Uri.parse("content://gallery/orb.jpg"),
                depictedItems = listOf(pendingItem.toPlaceholderDepictedItem()),
                pendingWikidataItem = pendingItem,
                mimeType = "image/jpeg",
            )
        worker.contributionDao.saveSynchronous(contribution)

        whenever(worker.mediaClient.checkPageExistsUsingTitle("File:Orb theatre.jpg"))
            .thenReturn(Single.just(false))
        whenever(worker.mediaClient.getMedia("File:Orb_theatre.jpg"))
            .thenReturn(Single.just(publishedMedia))
        whenever(uploadClient.uploadFileToStash(eq("Orb theatre.jpg"), any(), any()))
            .thenReturn(Observable.just(StashUploadResult(StashUploadState.SUCCESS, "key", null)))
        whenever(uploadClient.uploadFileFromStash(contribution, "Orb theatre.jpg", "key"))
            .thenReturn(Observable.just(UploadResult("Success", "key", 0, "Orb_theatre.jpg")))
        whenever(wikidataEditService.addDepictionsAndCaptions(eq("Orb_theatre.jpg"), any(), any()))
            .thenReturn(Observable.just(true))
        whenever(wikidataEditService.createClaim(any(), any(), any(), any()))
            .thenReturn(ImageClaimResult(revisionId = 99L))
    }

    @After
    fun tearDown() {
        database.close()
        unmockkObject(Converters)
        Dispatchers.resetMain()
    }

    @Test
    fun `creates item after upload succeeds, then runs P180 and P18 with the new QID`() =
        runTest {
            whenever(wikidataEditService.createItem(pendingItem.toCreateItemRequest())).thenReturn("Q555666")

            worker.uploadContribution(contribution)

            val captor = argumentCaptor<Contribution>()
            val order = inOrder(uploadClient, wikidataEditService)
            order.verify(uploadClient).uploadFileFromStash(contribution, "Orb theatre.jpg", "key")
            order.verify(wikidataEditService).createItem(pendingItem.toCreateItemRequest())
            order
                .verify(wikidataEditService)
                .addDepictionsAndCaptions(
                    eq("Orb_theatre.jpg"),
                    captor.capture(),
                    eq(false),
                )
            order.verify(wikidataEditService).createClaim(any(), eq("Orb theatre.jpg"), any(), eq("image/jpeg"))

            val edited = captor.firstValue
            assertNull(edited.pendingWikidataItem)
            assertEquals("Q555666", edited.wikidataPlace?.id)
            assertEquals(listOf("Q555666"), edited.depictedItems.map { it.id })
        }

    @Test
    fun `does not create item when upload to stash fails`() =
        runTest {
            whenever(uploadClient.uploadFileToStash(eq("Orb theatre.jpg"), any(), any()))
                .thenReturn(Observable.just(StashUploadResult(StashUploadState.FAILED, null, "network")))

            worker.uploadContribution(contribution)

            verify(wikidataEditService, never()).createItem(any())
            verify(wikidataEditService, never()).addDepictionsAndCaptions(any(), any(), any())
            verify(wikidataEditService, never()).createClaim(any(), any(), any(), any())
        }

    @Test
    fun `keeps upload and pending item for retry when item creation fails with permissiondenied`() =
        runTest {
            val error =
                gson.fromJson("""{"code":"permissiondenied","text":"Not allowed"}""", MwServiceError::class.java)
            whenever(wikidataEditService.createItem(pendingItem.toCreateItemRequest()))
                .thenThrow(MwException(error, null))

            worker.uploadContribution(contribution)

            verify(wikidataEditService, never()).addDepictionsAndCaptions(any(), any(), any())
            verify(wikidataEditService, never()).createClaim(any(), any(), any(), any())
            val saved = worker.contributionDao.getContribution(contribution.pageId)
            assertNotNull(saved)
            assertEquals(Contribution.STATE_METADATA_PENDING, saved?.state)
            assertEquals("Orb_theatre.jpg", saved?.uploadedFilename)
            assertEquals(pendingItem, saved?.pendingWikidataItem)
            assertEquals("permissiondenied", saved?.errorInfo)
            assertEquals(
                context.getString(R.string.wikidata_item_error_permission_denied),
                uploadErrorMessage(context, saved?.errorInfo),
            )
        }

    @Test
    fun `retry after item already created does not call createItem again`() =
        runTest {
            val alreadyCreated =
                contribution.copy(
                    uploadedFilename = "Orb_theatre.jpg",
                    pendingWikidataItem = null,
                    wikidataPlace = pendingItem.toWikidataPlace("Q555666"),
                    depictedItems = listOf(pendingItem.toPlaceholderDepictedItem().copy(id = "Q555666")),
                )
            worker.contributionDao.saveSynchronous(alreadyCreated)

            worker.uploadContribution(alreadyCreated)

            verify(wikidataEditService, never()).createItem(any())
            verify(wikidataEditService).addDepictionsAndCaptions(eq("Orb_theatre.jpg"), eq(alreadyCreated), eq(true))
            verify(wikidataEditService).createClaim(any(), eq("Orb theatre.jpg"), any(), eq("image/jpeg"))
        }

    @Test
    fun `maps blocked and ratelimited error codes to clear messages`() {
        assertEquals(
            context.getString(R.string.wikidata_item_error_blocked),
            uploadErrorMessage(context, "blocked"),
        )
        assertEquals(
            context.getString(R.string.wikidata_item_error_rate_limited),
            uploadErrorMessage(context, "ratelimited"),
        )
    }
}
