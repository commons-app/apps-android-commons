package fr.free.nrw.commons.upload.worker

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.atLeast
import com.nhaarman.mockitokotlin2.doAnswer
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.ContributionDao
import fr.free.nrw.commons.db.AppDatabase
import fr.free.nrw.commons.di.ApplicationlessInjection
import fr.free.nrw.commons.di.CommonsApplicationComponent
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

/**
 * How often the upload progress is shown and saved while a file is sent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = Application::class)
class UploadWorkerProgressTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var dao: ContributionDao
    private val notifications = mock<UploadNotificationHelper>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = database.contributionDao()
        val component = mock<CommonsApplicationComponent>()
        // The database converters read Gson through the application
        whenever(component.gson()).thenReturn(Gson())
        mockkObject(CommonsApplication)
        every { CommonsApplication.instance } returns mock()
        doAnswer { call ->
            val worker = call.getArgument<UploadWorker>(0)
            worker.contributionDao = dao
            worker.notificationHelper = notifications
            null
        }.whenever(component).inject(any<UploadWorker>())
        val injection = mock<ApplicationlessInjection>()
        whenever(injection.commonsApplicationComponent).thenReturn(component)
        Whitebox.setInternalState(ApplicationlessInjection::class.java, "_instance", injection)
    }

    @After
    fun tearDown() {
        unmockkObject(CommonsApplication)
        Whitebox.setInternalState(ApplicationlessInjection::class.java, "_instance", null as ApplicationlessInjection?)
        database.close()
    }

    @Test
    fun progressIsShownAndSavedOnlyWhenThePercentageChanges() {
        val saved = mutableListOf<Long>()
        val shown = sendInBlocks(FILE_SIZE) { saved += dao.getContribution(PAGE_ID).transferred }

        // 512 blocks of 8 KB, but only 0% to 100% can be shown
        assertTrue("progress was shown ${shown.size} times", shown.size <= PERCENTAGES)
        assertEquals(FILE_SIZE, shown.last())
        // After every block the database holds the last progress shown, and nothing else
        assertEquals(shown, saved.distinct())
    }

    @Test
    fun theEndIsAlwaysShownEvenWithinTheLastPercent() {
        // 99.9% and 100% round to the same whole percentage as the block before them
        val shown = sendInBlocks(BIG_FILE_SIZE)

        assertEquals(BIG_FILE_SIZE, shown.last())
        assertEquals(BIG_FILE_SIZE, dao.getContribution(PAGE_ID).transferred)
    }

    @Test
    fun progressAfterAStallSaysTheUploadIsMovingAgain() {
        val contribution = queued(FILE_SIZE)
        dao.saveSynchronous(contribution)
        val worker = TestListenableWorkerBuilder<UploadWorker>(context).build()
        val listener = worker.NotificationUpdateProgressListener("Finishing", contribution)
        var now = 0L
        val changes = mutableListOf<Boolean>()
        listener.stallWatcher = UploadStallWatcher(now = { now }) { waiting -> changes += waiting }

        now = 30_000
        listener.stallWatcher!!.check()
        listener.onProgress(BLOCK, FILE_SIZE)

        assertEquals(listOf(true, false), changes)
    }

    /** Reports the progress after every 8 KB block, as OkHttp does, and returns what was shown. */
    private fun sendInBlocks(
        total: Long,
        afterEachBlock: () -> Unit = {},
    ): List<Long> {
        val contribution = queued(total)
        dao.saveSynchronous(contribution)
        val worker = TestListenableWorkerBuilder<UploadWorker>(context).build()
        val listener = worker.NotificationUpdateProgressListener("Finishing", contribution)

        var sent = 0L
        while (sent < total) {
            sent = minOf(sent + BLOCK, total)
            listener.onProgress(sent, total)
            afterEachBlock()
        }

        val transferred = argumentCaptor<Long>()
        verify(notifications, atLeast(0))
            .updateProgress(transferred.capture(), any(), anyOrNull(), anyOrNull(), anyOrNull())
        return transferred.allValues
    }

    private fun queued(total: Long) =
        Contribution(
            media = Media(pageId = PAGE_ID, filename = "Progress test.webm"),
            pageId = PAGE_ID,
            state = Contribution.STATE_IN_PROGRESS,
            localUri = Uri.parse("file:///progress-test.webm"),
            dateUploadStarted = Date(0),
        ).apply { dataLength = total }

    private companion object {
        const val PAGE_ID = "progress-test"
        const val BLOCK = 8L * 1024
        const val FILE_SIZE = 4L * 1024 * 1024
        const val BIG_FILE_SIZE = 60L * 1024 * 1024
        const val PERCENTAGES = 101
    }
}
