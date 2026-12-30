package fr.free.nrw.commons.upload

import android.content.Context
import android.net.Uri
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.Contribution.Companion.STATE_FAILED
import fr.free.nrw.commons.contributions.Contribution.Companion.STATE_METADATA_PENDING
import fr.free.nrw.commons.contributions.Contribution.Companion.STATE_PAUSED
import fr.free.nrw.commons.contributions.Contribution.Companion.STATE_QUEUED
import fr.free.nrw.commons.contributions.ContributionsRepository
import fr.free.nrw.commons.repository.UploadRepository
import fr.free.nrw.commons.upload.worker.WorkRequestHelper
import fr.free.nrw.commons.utils.ImageUtils.IMAGE_DUPLICATE
import fr.free.nrw.commons.utils.ImageUtils.IMAGE_OK
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import io.mockk.verify
import io.reactivex.Completable
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

/**
 * The unit test class for PendingUploadsPresenter
 */
class PendingUploadsPresenterTest {
    private val contributionsRepository: ContributionsRepository = mockk()
    private val uploadRepository: UploadRepository = mockk()
    private val context: Context = mockk(relaxed = true)
    private lateinit var presenter: PendingUploadsPresenter

    @Before
    fun setUp() {
        // Starting the upload worker needs a real WorkManager, which is not available here
        mockkObject(WorkRequestHelper)
        every { WorkRequestHelper.makeOneTimeWorkRequest(any(), any()) } just Runs
        every { uploadRepository.checkDuplicateImage(any(), any()) } returns Single.just(IMAGE_OK)
        every { contributionsRepository.save(any<Contribution>()) } returns Completable.complete()
        presenter =
            PendingUploadsPresenter(
                mockk(relaxed = true),
                mockk(relaxed = true),
                contributionsRepository,
                uploadRepository,
                Schedulers.trampoline(),
            )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    /**
     * Test that retrying all failed uploads queues every failed upload stored in the database,
     * not only the ones loaded in the list on the screen
     */
    @Test
    fun testRestartFailedUploadsQueuesEveryFailedUpload() {
        val failedContributions = List(40) { failedContribution() }
        every {
            contributionsRepository.getAllContributionsWithStates(listOf(STATE_FAILED))
        } returns Single.just(failedContributions)

        presenter.restartUploadsWithState(STATE_FAILED, context)

        failedContributions.forEach { assertEquals(STATE_QUEUED, it.state) }
        verify(exactly = 40) { contributionsRepository.save(any<Contribution>()) }
    }

    /**
     * Test that resuming queues every paused upload stored in the database, not only the ones
     * loaded in the list on the screen
     */
    @Test
    fun testRestartPausedUploadsQueuesEveryPausedUpload() {
        val pausedContributions = List(40) { failedContribution().apply { state = STATE_PAUSED } }
        every {
            contributionsRepository.getAllContributionsWithStates(listOf(STATE_PAUSED))
        } returns Single.just(pausedContributions)

        presenter.restartUploadsWithState(STATE_PAUSED, context)

        pausedContributions.forEach { assertEquals(STATE_QUEUED, it.state) }
        verify(exactly = 40) { contributionsRepository.save(any<Contribution>()) }
    }

    /**
     * Test that retrying one failed upload queues that upload
     */
    @Test
    fun testRestartUploadQueuesTheGivenUpload() {
        val contribution = failedContribution()

        presenter.restartUpload(contribution, context)

        assertEquals(STATE_QUEUED, contribution.state)
        verify(exactly = 1) { contributionsRepository.save(contribution) }
    }

    /**
     * Test that retrying an upload whose file is already on Commons queues it again, instead of
     * deleting it as a duplicate of that file
     */
    @Test
    fun testRestartUploadKeepsAnUploadAlreadyOnCommons() {
        every { uploadRepository.checkDuplicateImage(any(), any()) } returns Single.just(IMAGE_DUPLICATE)
        every { contributionsRepository.deleteContributionFromDB(any()) } returns Completable.complete()
        val single = metadataPendingContribution()
        val all = List(2) { metadataPendingContribution() }

        presenter.restartUpload(single, context)
        presenter.restartUploads(all, 0, context)

        (all + single).forEach { assertEquals(STATE_QUEUED, it.state) }
        verify(exactly = 0) { contributionsRepository.deleteContributionFromDB(any()) }
    }

    /**
     * Test that retrying an upload while Commons cannot be reached says so, and leaves the upload
     * failed so it can be retried later
     */
    @Test
    fun testRestartUploadThatCannotReachCommonsSaysSo() {
        every { uploadRepository.checkDuplicateImage(any(), any()) } returns
            Single.error(UnknownHostException("commons.wikimedia.org"))
        val contribution = failedContribution()
        var cannotConnect = 0

        presenter.restartUpload(contribution, context) { cannotConnect++ }

        assertEquals(1, cannotConnect)
        assertEquals(STATE_FAILED, contribution.state)
        verify(exactly = 0) { contributionsRepository.save(any<Contribution>()) }
    }

    /**
     * Test that retrying all uploads while Commons cannot be reached says so once, instead of
     * once per upload
     */
    @Test
    fun testRestartUploadsThatCannotReachCommonsSaysSoOnce() {
        every { uploadRepository.checkDuplicateImage(any(), any()) } returns
            Single.error(UnknownHostException("commons.wikimedia.org"))
        val contributions = List(3) { failedContribution() }
        var cannotConnect = 0

        presenter.restartUploads(contributions, 0, context) { cannotConnect++ }

        assertEquals(1, cannotConnect)
        contributions.forEach { assertEquals(STATE_FAILED, it.state) }
        verify(exactly = 0) { contributionsRepository.save(any<Contribution>()) }
    }

    /**
     * Test that an error that is not about the connection does not show the connection message
     */
    @Test
    fun testRestartUploadWithOtherErrorDoesNotBlameTheConnection() {
        every { uploadRepository.checkDuplicateImage(any(), any()) } returns
            Single.error(IOException("The file could not be read"))
        var cannotConnect = 0

        presenter.restartUpload(failedContribution(), context) { cannotConnect++ }
        presenter.restartUploads(List(2) { failedContribution() }, 0, context) { cannotConnect++ }

        assertEquals(0, cannotConnect)
    }

    private fun metadataPendingContribution() =
        failedContribution().apply {
            state = STATE_METADATA_PENDING
            uploadedFilename = "Example.jpg"
        }

    private fun failedContribution() =
        Contribution(
            media = Media(),
            state = STATE_FAILED,
            localUri = mockk<Uri>(),
            contentUri = mockk<Uri>(),
        )
}
