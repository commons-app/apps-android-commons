package fr.free.nrw.commons.upload.worker

import android.app.Application
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.impl.utils.futures.SettableFuture
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.doAnswer
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.auth.csrf.CsrfTokenClient
import fr.free.nrw.commons.category.CategoryRedirectResolver
import fr.free.nrw.commons.contributions.ChunkInfo
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.ContributionDao
import fr.free.nrw.commons.db.AppDatabase
import fr.free.nrw.commons.di.ApplicationlessInjection
import fr.free.nrw.commons.di.CommonsApplicationComponent
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.PlacesRepository
import fr.free.nrw.commons.upload.FileUtilsWrapper
import fr.free.nrw.commons.upload.StashUploadResult
import fr.free.nrw.commons.upload.StashUploadState
import fr.free.nrw.commons.upload.UploadClient
import fr.free.nrw.commons.upload.UploadResult
import fr.free.nrw.commons.upload.WikidataPlace
import fr.free.nrw.commons.wikidata.ImageClaimResult
import fr.free.nrw.commons.wikidata.WikidataEditService
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.reactivex.Completable
import io.reactivex.Maybe
import io.reactivex.Observable
import io.reactivex.Single
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Date

/**
 * What the worker does with a queued upload for each result of the stash upload and the publish.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = Application::class)
class UploadWorkerUploadFlowTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var dao: ContributionDao
    private val uploadClient = mock<UploadClient>()
    private val wikidataEditService = mock<WikidataEditService>()
    private val mediaClient = mock<MediaClient>()
    private val notifications = mock<UploadNotificationHelper>()
    private val placesRepository = mock<PlacesRepository>()
    private val application = mock<CommonsApplication>()
    private val fileUtils = mock<FileUtilsWrapper>()
    private val sessionManager = mock<SessionManager>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = database.contributionDao()
        whenever(notifications.getNotificationBuilder(any())).thenAnswer {
            NotificationCompat.Builder(context, "test").setSmallIcon(android.R.drawable.stat_notify_error)
        }
        val redirects = mock<CategoryRedirectResolver>()
        whenever(redirects.resolve(any())).thenAnswer { Single.just(it.getArgument<List<String>>(0)) }
        whenever(mediaClient.checkPageExistsUsingTitle(any())).thenReturn(Single.just(false))
        whenever(mediaClient.findFileUploadedBy(any(), any())).thenReturn(Maybe.empty())
        whenever(fileUtils.getSHA1(anyOrNull())).thenReturn(FILE_SHA1)
        whenever(sessionManager.userName).thenReturn(USER_NAME)
        whenever(mediaClient.getMedia(any())).thenReturn(Single.just(Media(pageId = DONE_PAGE_ID, filename = FILENAME)))
        whenever(wikidataEditService.addDepictionsAndCaptions(any(), any(), anyOrNull())).thenReturn(
            Observable.just(true),
        )
        val component = mock<CommonsApplicationComponent>()
        // The database converters read Gson through the application
        whenever(component.gson()).thenReturn(Gson())
        // Other tests leave CommonsApplication mocked by mockk, so a plain field write is not enough
        mockkObject(CommonsApplication)
        every { CommonsApplication.instance } returns application
        doAnswer { call ->
            val worker = call.getArgument<UploadWorker>(0)
            worker.contributionDao = dao
            worker.uploadClient = uploadClient
            worker.wikidataEditService = wikidataEditService
            worker.notificationHelper = notifications
            worker.sessionManager = sessionManager
            worker.uploadedStatusDao = mock()
            worker.mediaClient = mediaClient
            worker.fileUtilsWrapper = fileUtils
            worker.placesRepository = placesRepository
            worker.categoryRedirectResolver = redirects
            null
        }.whenever(component).inject(any<UploadWorker>())
        val injection = mock<ApplicationlessInjection>()
        whenever(injection.commonsApplicationComponent).thenReturn(component)
        Whitebox.setInternalState(ApplicationlessInjection::class.java, "_instance", injection)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkObject(CommonsApplication)
        Whitebox.setInternalState(ApplicationlessInjection::class.java, "_instance", null as ApplicationlessInjection?)
        WorkRequestHelper.markUploadWorkerAsStopped()
        database.close()
    }

    @Test
    fun emptyQueueSucceedsWithoutUploading() {
        assertEquals(ListenableWorker.Result.success(), runWorker())

        verify(uploadClient, never()).uploadFileToStash(any(), any(), any())
    }

    @Test
    fun publishedUploadIsSavedAsCompleted() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        whenever(uploadClient.uploadFileFromStash(any(), any(), any())).thenReturn(
            Observable.just(UploadResult("Success", "key", 0, FILENAME)),
        )
        dao.saveSynchronous(queued())

        assertEquals(ListenableWorker.Result.success(), runWorker())

        assertEquals(Contribution.STATE_COMPLETED, dao.getContribution(DONE_PAGE_ID).state)
        assertNull(dao.getContribution(PAGE_ID))
        verify(wikidataEditService).addDepictionsAndCaptions(eq(FILENAME), any(), eq(false))
        verify(notifications).showSuccessNotification(any())
    }

    @Test
    fun unsuccessfulPublishMarksTheUploadFailed() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        whenever(uploadClient.uploadFileFromStash(any(), any(), any())).thenReturn(
            Observable.just(UploadResult("Warning", "key", 0, FILENAME)),
        )
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_FAILED, saved.state)
        assertNull(saved.chunkInfo)
        verify(notifications).showFailedNotification(any())
    }

    @Test
    fun publishErrorMarksTheUploadFailedWithItsCode() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        whenever(uploadClient.uploadFileFromStash(any(), any(), any())).thenReturn(
            Observable.error(RuntimeException("stashfailed")),
        )
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_FAILED, saved.state)
        assertEquals("stashfailed", saved.errorInfo)
        // A stash error makes the saved chunks useless
        assertNull(saved.chunkInfo)
        verify(notifications).showFailedNotification(any())
    }

    @Test
    fun publishErrorAfterTheFileIsOnCommonsLeavesOnlyMetadataToRetry() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        whenever(uploadClient.uploadFileFromStash(any(), any(), any())).thenReturn(
            Observable.just(UploadResult("Success", "key", 0, FILENAME)),
        )
        whenever(wikidataEditService.addDepictionsAndCaptions(any(), any(), anyOrNull())).thenReturn(
            Observable.error(RuntimeException("no captions")),
        )
        dao.saveSynchronous(queued())

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_METADATA_PENDING, saved.state)
        assertEquals(FILENAME, saved.uploadedFilename)
        assertEquals("no captions", saved.errorInfo)
    }

    @Test
    fun publishWhoseAnswerIsLostButReachedCommonsSavesItsCaptionsAndDepicts() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        // Commons published the file, but the connection dropped before its answer came back
        whenever(uploadClient.uploadFileFromStash(any(), any(), any())).thenReturn(
            Observable.error(SocketTimeoutException("timeout")),
        )
        whenever(mediaClient.findFileUploadedBy(FILE_SHA1, USER_NAME)).thenReturn(Maybe.just(FILENAME))
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        assertEquals(Contribution.STATE_COMPLETED, dao.getContribution(DONE_PAGE_ID).state)
        assertNull(dao.getContribution(PAGE_ID))
        verify(wikidataEditService).addDepictionsAndCaptions(eq(FILENAME), any(), eq(false))
        verify(notifications, never()).showFailedNotification(any())
        verify(notifications).showSuccessNotification(any())
    }

    @Test
    fun publishWhoseAnswerIsLostAndDidNotReachCommonsIsMarkedFailed() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        whenever(uploadClient.uploadFileFromStash(any(), any(), any())).thenReturn(
            Observable.error(SocketTimeoutException("timeout")),
        )
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_FAILED, saved.state)
        assertNull(saved.uploadedFilename)
        verify(wikidataEditService, never()).addDepictionsAndCaptions(any(), any(), anyOrNull())
        verify(notifications).showFailedNotification(any())
    }

    @Test
    fun pausedStashUploadIsSavedAsPaused() {
        stashReturns(StashUploadResult(StashUploadState.PAUSED, null, null))
        dao.saveSynchronous(queued())

        assertEquals(ListenableWorker.Result.success(), runWorker())

        assertEquals(Contribution.STATE_PAUSED, dao.getContribution(PAGE_ID).state)
        verify(notifications).showPausedNotification(any(), eq(R.string.upload_paused_notification_subtitle))
    }

    @Test
    fun cancelledStashUploadOnlyShowsTheCancelledNotification() {
        stashReturns(StashUploadResult(StashUploadState.CANCELLED, null, null))
        dao.saveSynchronous(queued())

        runWorker()

        assertEquals(Contribution.STATE_IN_PROGRESS, dao.getContribution(PAGE_ID).state)
        verify(notifications).showCancelledNotification(any())
        verify(notifications, never()).showFailedNotification(any())
    }

    @Test
    fun failedStashUploadIsSavedAsFailed() {
        stashReturns(StashUploadResult(StashUploadState.FAILED, null, "some error"))
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_FAILED, saved.state)
        assertEquals("some error", saved.errorInfo)
        // Kept, so that Retry goes on from the next chunk
        assertEquals(CHUNKS.indexOfNextChunkToUpload, saved.chunkInfo?.indexOfNextChunkToUpload)
        verify(notifications).showErrorNotification(any())
        verify(application, never()).clearApplicationData(any(), any())
    }

    @Test
    fun uploadThatGoesOnFromItsChunksKeepsHowFarItGot() {
        stashReturns(StashUploadResult(StashUploadState.PAUSED, null, null))
        dao.saveSynchronous(queued(chunkInfo = CHUNKS, transferred = SENT))

        runWorker()

        assertEquals(SENT, dao.getContribution(PAGE_ID).transferred)
    }

    @Test
    fun uploadThatStartsFromTheBeginningStartsAt0() {
        stashReturns(StashUploadResult(StashUploadState.PAUSED, null, null))
        dao.saveSynchronous(queued(transferred = SENT))

        runWorker()

        assertEquals(0L, dao.getContribution(PAGE_ID).transferred)
    }

    @Test
    fun serverErrorKeepsTheSentChunksSoRetryContinues() {
        stashReturns(StashUploadResult(StashUploadState.FAILED, null, "Unsuccessful response: HTTP 503"))
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_FAILED, saved.state)
        // The chunks already on the server are still there, so Retry goes on from the next one
        assertEquals(CHUNKS.indexOfNextChunkToUpload, saved.chunkInfo?.indexOfNextChunkToUpload)
        assertEquals(CHUNKS.uploadResult?.filekey, saved.chunkInfo?.uploadResult?.filekey)
    }

    @Test
    fun stashErrorDropsTheSentChunks() {
        // The chunks were saved while this upload was being sent, then the stash failed
        whenever(uploadClient.uploadFileToStash(any(), any(), any())).thenAnswer {
            it.getArgument<Contribution>(1).chunkInfo = CHUNKS
            Observable.just(StashUploadResult(StashUploadState.FAILED, null, "stashfailed"))
        }
        dao.saveSynchronous(queued())

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_FAILED, saved.state)
        assertNull(saved.chunkInfo)
    }

    @Test
    fun invalidTokenLogsTheUserOut() {
        stashReturns(StashUploadResult(StashUploadState.FAILED, null, CsrfTokenClient.INVALID_TOKEN_ERROR_MESSAGE))
        dao.saveSynchronous(queued())

        runWorker()

        assertEquals(Contribution.STATE_FAILED, dao.getContribution(PAGE_ID).state)
        verify(notifications).showInvalidLoginNotification(any())
        verify(application).clearApplicationData(any(), any())
    }

    @Test
    fun resumedUploadWithStashErrorIsSentAgainFromTheFirstChunk() {
        whenever(uploadClient.uploadFileToStash(any(), any(), any())).thenReturn(
            Observable.just(StashUploadResult(StashUploadState.FAILED, null, "stashfailed")),
            Observable.just(StashUploadResult(StashUploadState.PAUSED, null, null)),
        )
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        verify(uploadClient, times(2)).uploadFileToStash(any(), any(), any())
        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_PAUSED, saved.state)
        assertNull(saved.chunkInfo)
    }

    @Test
    fun stashUploadThatThrowsMarksTheUploadFailed() {
        whenever(uploadClient.uploadFileToStash(any(), any(), any())).thenThrow(RuntimeException("crashed"))
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        runWorker()

        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_FAILED, saved.state)
        assertEquals("crashed", saved.errorInfo)
        assertNull(saved.chunkInfo)
        verify(notifications).showFailedNotification(any())
    }

    @Test
    @Config(sdk = [33])
    fun progressNotificationIsRemovedWhenTheUploadRanWithoutTheForegroundService() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        whenever(uploadClient.uploadFileFromStash(any(), any(), any())).thenReturn(
            Observable.just(UploadResult("Success", "key", 0, FILENAME)),
        )
        dao.saveSynchronous(queued())
        // The progress of the upload, posted by the notification helper while it uploads
        val notificationManager = NotificationManagerCompat.from(context)
        notificationManager.notify(
            UploadNotificationHelper.FOREGROUND_NOTIFICATION_ID,
            NotificationCompat.Builder(context, "test").setSmallIcon(android.R.drawable.stat_sys_upload).build(),
        )

        // Android does not let a closed app start a foreground service, like when an upload
        // continues by itself once the internet is back
        val notAllowed =
            ForegroundUpdater { _, _, _ ->
                SettableFuture.create<Void>().apply {
                    setException(ForegroundServiceStartNotAllowedException("app is in the background"))
                }
            }
        val result =
            runBlocking {
                TestListenableWorkerBuilder<UploadWorker>(context)
                    .setForegroundUpdater(notAllowed)
                    .build()
                    .doWork()
            }

        assertEquals(ListenableWorker.Result.success(), result)
        // No foreground service will take it away, so the worker has to
        assertNull(shadowOf(context.getSystemService(NotificationManager::class.java)).getNotification(1))
    }

    @Test
    fun noConnectionKeepsTheUploadQueuedUntilTheInternetIsBack() {
        stashReturns(StashUploadResult(StashUploadState.FAILED, null, NO_CONNECTION))
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        // WorkManager runs the worker again once the phone is online
        assertEquals(ListenableWorker.Result.retry(), runWorker())

        // Not sent again and again while there is no internet
        verify(uploadClient, times(1)).uploadFileToStash(any(), any(), any())
        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_QUEUED, saved.state)
        // Kept, so that it goes on from the next chunk
        assertEquals(CHUNKS.indexOfNextChunkToUpload, saved.chunkInfo?.indexOfNextChunkToUpload)
        verify(notifications).showPausedNotification(any(), eq(R.string.upload_waiting_for_connection))
        verify(notifications, never()).showErrorNotification(any())
    }

    @Test
    fun stashUploadThatThrowsBecauseOfNoConnectionStaysQueued() {
        whenever(uploadClient.uploadFileToStash(any(), any(), any())).thenThrow(
            RuntimeException(UnknownHostException("Unable to resolve host \"commons.wikimedia.org\"")),
        )
        dao.saveSynchronous(queued(chunkInfo = CHUNKS))

        assertEquals(ListenableWorker.Result.retry(), runWorker())

        verify(uploadClient, times(1)).uploadFileToStash(any(), any(), any())
        val saved = dao.getContribution(PAGE_ID)
        assertEquals(Contribution.STATE_QUEUED, saved.state)
        assertEquals(CHUNKS.indexOfNextChunkToUpload, saved.chunkInfo?.indexOfNextChunkToUpload)
        verify(notifications).showPausedNotification(any(), eq(R.string.upload_waiting_for_connection))
        verify(notifications, never()).showFailedNotification(any())
    }

    @Test
    fun uploadAlreadyOnCommonsOnlySavesItsMetadata() {
        dao.saveSynchronous(queued(uploadedFilename = "Flow_test.jpg"))

        assertEquals(ListenableWorker.Result.success(), runWorker())

        verify(uploadClient, never()).uploadFileToStash(any(), any(), any())
        verify(wikidataEditService).addDepictionsAndCaptions(any(), any(), anyOrNull())
        assertEquals(Contribution.STATE_COMPLETED, dao.getContribution(DONE_PAGE_ID).state)
        assertTrue(dao.getContribution(listOf(Contribution.STATE_QUEUED)).blockingGet().isEmpty())
    }

    @Test
    fun invalidLocationSkipsTheWikidataClaimAndReportsTheResult() {
        successfulPublish()
        dao.saveSynchronous(
            queued().copy(
                wikidataPlace = WikidataPlace("Q100", "Test Place", null, ""),
                hasInvalidLocation = 1,
            ),
        )

        runWorker()

        verify(wikidataEditService, never()).createClaim(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        verify(wikidataEditService).handleImageClaimResult(any(), anyOrNull(), eq(false))
    }

    @Test
    fun placeThatAlreadyHasAnImageSkipsTheClaimAndReportsSkipped() {
        successfulPublish()
        dao.saveSynchronous(
            queued().copy(
                wikidataPlace = WikidataPlace("Q101", "Pictured Place", "existing.jpg", ""),
            ),
        )

        runWorker()

        verify(wikidataEditService, never()).createClaim(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        verify(wikidataEditService).handleImageClaimResult(any(), anyOrNull(), eq(true))
    }

    @Test
    fun successfulClaimCachesThePlaceImageAndReportsTheRevision() {
        successfulPublish()
        whenever(wikidataEditService.createClaim(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()))
            .thenReturn(ImageClaimResult(revisionId = 42L, skipped = false))
        val nearbyPlace = mock<Place>()
        whenever(placesRepository.fetchPlace("Q102")).thenReturn(nearbyPlace)
        whenever(placesRepository.save(any())).thenReturn(Completable.complete())
        dao.saveSynchronous(
            queued().copy(
                wikidataPlace = WikidataPlace("Q102", "Cache Place", null, ""),
            ),
        )

        runWorker()

        verify(placesRepository).save(any())
        verify(wikidataEditService).handleImageClaimResult(any(), eq(42L), eq(false))
    }

    private fun successfulPublish() {
        stashReturns(StashUploadResult(StashUploadState.SUCCESS, "key", null))
        whenever(uploadClient.uploadFileFromStash(any(), any(), any()))
            .thenReturn(Observable.just(UploadResult("Success", "key", 0, FILENAME)))
    }

    private fun stashReturns(result: StashUploadResult) {
        whenever(uploadClient.uploadFileToStash(any(), any(), any())).thenReturn(Observable.just(result))
    }

    private fun runWorker(): ListenableWorker.Result =
        runBlocking { TestListenableWorkerBuilder<UploadWorker>(context).build().doWork() }

    private fun queued(
        uploadedFilename: String? = null,
        chunkInfo: ChunkInfo? = null,
        transferred: Long = 0,
    ) = Contribution(
        media = Media(pageId = PAGE_ID, filename = FILENAME),
        pageId = PAGE_ID,
        state = Contribution.STATE_QUEUED,
        localUri = Uri.parse("file:///flow-test.jpg"),
        dateUploadStarted = Date(0),
        chunkInfo = chunkInfo,
        transferred = transferred,
    ).apply { this.uploadedFilename = uploadedFilename }

    private companion object {
        const val PAGE_ID = "flow-test"
        const val SENT = 24_000_000L
        const val DONE_PAGE_ID = "flow-test-done"
        const val FILENAME = "Flow test.jpg"
        const val FILE_SHA1 = "0123456789abcdef0123456789abcdef01234567"
        const val USER_NAME = "Flow tester"
        val CHUNKS = ChunkInfo(UploadResult("Continue", "key", 10, FILENAME), 2, 4)
    }
}
