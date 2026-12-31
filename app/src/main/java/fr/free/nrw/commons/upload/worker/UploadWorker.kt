package fr.free.nrw.commons.upload.worker

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.multidex.BuildConfig
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import dagger.android.ContributesAndroidInjector
import fr.free.nrw.commons.BuildConfig.HOME_URL
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.auth.csrf.CsrfTokenClient
import fr.free.nrw.commons.category.CategoryRedirectResolver
import fr.free.nrw.commons.contributions.ChunkInfo
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.ContributionDao
import fr.free.nrw.commons.customselector.database.UploadedStatus
import fr.free.nrw.commons.customselector.database.UploadedStatusDao
import fr.free.nrw.commons.di.ApplicationlessInjection
import fr.free.nrw.commons.filepicker.PickedFiles
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.nearby.PlacesRepository
import fr.free.nrw.commons.upload.FileUtilsWrapper
import fr.free.nrw.commons.upload.StashUploadResult
import fr.free.nrw.commons.upload.StashUploadState
import fr.free.nrw.commons.upload.UploadClient
import fr.free.nrw.commons.wikidata.WikidataConstants.PENDING_WIKIDATA_PLACE_ID
import fr.free.nrw.commons.wikidata.WikidataEditService
import fr.free.nrw.commons.wikidata.mwapi.MwException
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.Collections
import java.util.Date
import java.util.Random
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import javax.inject.Inject

// Suppressed TooManyFunctions because the upload and its retry after the file is published
// share the steps that save captions, depicts and P18. Network and storage failures must all be
// mapped to recoverable upload states, so the worker-level handlers stay broad.
@Suppress("TooManyFunctions", "TooGenericExceptionCaught")
class UploadWorker(
    private var appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    private var notificationManager: NotificationManagerCompat? = null

    @Inject
    lateinit var wikidataEditService: WikidataEditService

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var contributionDao: ContributionDao

    @Inject
    lateinit var uploadedStatusDao: UploadedStatusDao

    @Inject
    lateinit var uploadClient: UploadClient

    @Inject
    internal lateinit var mediaClient: MediaClient

    @Inject
    lateinit var fileUtilsWrapper: FileUtilsWrapper

    @Inject
    lateinit var placesRepository: PlacesRepository

    @Inject
    lateinit var notificationHelper: UploadNotificationHelper

    @Inject
    lateinit var categoryRedirectResolver: CategoryRedirectResolver

    private val processingUploadsNotificationTag = BuildConfig.APPLICATION_ID + " : upload_tag"

    private val processingUploadsNotificationId = 101

    private val statesToProcess = ArrayList<Int>()

    /** Set when an upload could not reach Commons, so the queue is not sent again while offline */
    private var waitingForConnection = false

    /** False when Android did not let this worker start the foreground service */
    private var inForeground = false

    init {
        ApplicationlessInjection
            .getInstance(appContext)
            .commonsApplicationComponent
            .inject(this)

        statesToProcess.add(Contribution.STATE_QUEUED)
    }

    @dagger.Module
    interface Module {
        @ContributesAndroidInjector
        fun worker(): UploadWorker
    }

    open inner class NotificationUpdateProgressListener(
        private var notificationFinishingTitle: String?,
        var contribution: Contribution?,
    ) {
        /** The last whole percentage shown, so that the same one is not shown and saved again */
        private var lastPercent = -1L

        /** Told each time data is sent, so the upload is not shown as waiting for the internet */
        internal var stallWatcher: UploadStallWatcher? = null

        @SuppressLint("MissingPermission")
        fun onProgress(
            transferred: Long,
            total: Long,
        ) {
            stallWatcher?.dataMoved()
            // This is called each time OkHttp writes a block (every 8 KB), thousands of times for a
            // video, but only 0-100% can be shown. The end is always shown, even when it rounds to
            // the percentage before it.
            val percent = if (total > 0) transferred * PERCENT / total else 0
            if (percent == lastPercent && transferred < total) {
                return
            }
            lastPercent = percent
            notificationHelper.updateProgress(
                transferred,
                total,
                notificationFinishingTitle,
                processingUploadsNotificationTag,
                processingUploadsNotificationId,
            )
            contribution!!.transferred = transferred
            contributionDao.update(contribution!!).blockingAwait()
        }

        open fun onChunkUploaded(
            contribution: Contribution,
            chunkInfo: ChunkInfo?,
        ) {
            contribution.chunkInfo = chunkInfo
            contributionDao.update(contribution).blockingAwait()
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        try {
            withContext(Dispatchers.IO) {
                resumeInterruptedUploads()
            }
            startForegroundService()
            notificationManager = NotificationManagerCompat.from(appContext)
            val processingUploads =
                notificationHelper.getNotificationBuilder(
                    CommonsApplication.NOTIFICATION_CHANNEL_ID_UPLOADS,
                )
            withContext(Dispatchers.IO) {
                uploadQueuedContributions(processingUploads)
            }
            // Trigger WorkManager to process any new contributions that may have been added to the queue
            val updatedContributionQueue =
                withContext(Dispatchers.IO) {
                    contributionDao.getContribution(statesToProcess).blockingGet()
                }
            if (updatedContributionQueue.isNotEmpty()) {
                return Result.retry()
            }

            withContext(Dispatchers.IO) {
                deleteUnusedUploadCopies()
            }
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "UploadWorker encountered an error.")
            return Result.failure()
        } finally {
            if (!inForeground) removeUploadProgressNotification(appContext)
            WorkRequestHelper.markUploadWorkerAsStopped()
        }
    }

    private suspend fun startForegroundService() {
        try {
            setForeground(createForegroundInfo())
            inForeground = true
        } catch (e: IllegalStateException) {
            // Android 12+ does not let a background app start a foreground service,
            // for example when the worker is retried after the app was killed.
            // Keep uploading as normal background work instead of failing.
            if (!isForegroundStartNotAllowed(e)) {
                throw e
            }
            Timber.w(e, "Could not start the foreground service, uploading in the background")
        }
    }

    /**
     * Uploads the queued contributions one by one, oldest first, until the queue is empty
     */
    @SuppressLint("MissingPermission")
    private suspend fun uploadQueuedContributions(processingUploads: NotificationCompat.Builder) {
        var totalUploadsStarted = 0
        // Stop taking new uploads once this worker is stopped. A blocking upload
        // keeps running after the coroutine is cancelled, so without this check
        // a stopped worker could keep looping next to the one replacing it.
        // Stops too when an upload could not reach Commons, the next ones could not either
        while (!isStopped && !waitingForConnection && hasUploadToStart()) {
            /*
            queuedContributions receives the results from a one-shot query.
            This means that once the list has been fetched from the database,
            it does not get updated even if some changes (insertions, deletions, etc.)
            are made to the contribution table afterwards.

            Related issues (fixed):
            https://github.com/commons-app/apps-android-commons/issues/5136
            https://github.com/commons-app/apps-android-commons/issues/5346
             */
            val queuedContributions =
                contributionDao
                    .getContribution(statesToProcess)
                    .blockingGet()
            // Showing initial notification for the number of uploads being processed

            processingUploads.setContentTitle(appContext.getString(R.string.starting_uploads))
            processingUploads.setContentText(
                appContext.resources.getQuantityString(
                    R.plurals.starting_multiple_uploads,
                    queuedContributions.size,
                    queuedContributions.size,
                ),
            )
            notificationManager?.notify(
                processingUploadsNotificationTag,
                processingUploadsNotificationId,
                processingUploads.build(),
            )

            val sortedQueuedContributionsList: List<Contribution> =
                queuedContributions.sortedBy { it.dateUploadStartedInMillis() }

            // The queue can change between the loop check and this query
            var contribution = sortedQueuedContributionsList.firstOrNull() ?: break

            if (contributionDao.getContribution(contribution.pageId) != null) {
                contribution.transferred = 0
                contribution.state = Contribution.STATE_IN_PROGRESS
                contributionDao.saveSynchronous(contribution)
                setProgressAsync(Data.Builder().putInt("progress", totalUploadsStarted).build())
                totalUploadsStarted++
                uploadsInThisProcess.add(contribution.pageId)
                try {
                    uploadContribution(contribution = contribution)
                } finally {
                    uploadsInThisProcess.remove(contribution.pageId)
                }
            }
        }
        // Dismiss the global notification
        notificationManager?.cancel(
            processingUploadsNotificationTag,
            processingUploadsNotificationId,
        )
    }

    /**
     * True when an upload is queued and none is in progress
     */
    private fun hasUploadToStart(): Boolean =
        contributionDao
            .getContribution(statesToProcess)
            .blockingGet()
            .isNotEmpty() &&
            contributionDao
                .getContribution(listOf(Contribution.STATE_IN_PROGRESS))
                .blockingGet()
                .isEmpty()

    /**
     * Create new notification for foreground service
     */
    private fun createForegroundInfo(): ForegroundInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                UploadNotificationHelper.FOREGROUND_NOTIFICATION_ID,
                createNotificationForForegroundService(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(
                UploadNotificationHelper.FOREGROUND_NOTIFICATION_ID,
                createNotificationForForegroundService(),
            )
        }

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo()

    private fun createNotificationForForegroundService(): Notification =
        notificationHelper
            .getNotificationBuilder(
                CommonsApplication.NOTIFICATION_CHANNEL_ID_UPLOADS,
            ).setContentTitle(appContext.getString(R.string.upload_in_progress))
            .build()

    /**
     * Upload the contribution
     * @param contribution
     */
    @SuppressLint("StringFormatInvalid", "CheckResult", "MissingPermission")
    @VisibleForTesting
    internal suspend fun uploadContribution(contribution: Contribution) {
        val uploadedFilename = contribution.uploadedFilename
        if (uploadedFilename != null) {
            retryPublishedUpload(contribution, uploadedFilename)
            return
        }

        if (contribution.localUri == null || contribution.localUri.path == null) {
            Timber.e("""upload: ${contribution.media.filename} failed, file path is null""")
        }

        val media = contribution.media
        val displayTitle = contribution.media.displayTitle

        notificationHelper.showUploadStarted(contribution)

        val filename = media.filename

        val notificationProgressUpdater =
            NotificationUpdateProgressListener(
                appContext.getString(
                    R.string.upload_progress_notification_title_finishing,
                    displayTitle,
                ),
                contribution,
            )

        val resumedFromChunks = contribution.chunkInfo != null
        try {
            // Upload the file to stash
            val stashUploadResult = uploadToStash(filename!!, contribution, notificationProgressUpdater)
            when (stashUploadResult.state) {
                StashUploadState.SUCCESS -> {
                    publishFromStash(contribution, filename, stashUploadResult.fileKey)
                }
                StashUploadState.PAUSED -> {
                    notificationHelper.showPausedNotification(
                        contribution,
                        R.string.upload_paused_notification_subtitle,
                    )
                    contribution.state = Contribution.STATE_PAUSED
                    contributionDao.saveSynchronous(contribution)
                }
                StashUploadState.CANCELLED -> {
                    notificationHelper.showCancelledNotification(contribution)
                }
                else -> {
                    handleFailedStashUpload(contribution, stashUploadResult, resumedFromChunks)
                }
            }
        } catch (exception: Exception) {
            Timber.e(exception)
            Timber.e("Stash upload failed for contribution: $filename")
            if (exception.isConnectionProblem()) {
                waitForConnection(contribution)
                return
            }
            notificationHelper.showFailedNotification(contribution)
            contribution.errorInfo = exception.failureReason()
            contribution.setRetryWait(exception.retryAfterMillis())
            contribution.state = Contribution.STATE_FAILED
            clearChunks(contribution)
        }
    }

    /**
     * Uploads the file to stash, turning an error into a failed result
     */
    private suspend fun uploadToStash(
        filename: String,
        contribution: Contribution,
        notificationProgressUpdater: NotificationUpdateProgressListener,
    ): StashUploadResult {
        val stallWatcher =
            UploadStallWatcher { waiting ->
                notificationHelper.showWaitingForInternet(
                    if (waiting) appContext.getString(R.string.upload_waiting_for_internet) else null,
                )
            }
        notificationProgressUpdater.stallWatcher = stallWatcher
        return coroutineScope {
            // A connection that stops sends no progress, so the time since data last moved is checked here
            val watching =
                launch {
                    while (true) {
                        delay(UploadStallWatcher.CHECK_EVERY_MILLIS)
                        stallWatcher.check()
                    }
                }
            try {
                uploadClient
                    .uploadFileToStash(
                        filename,
                        contribution,
                        notificationProgressUpdater,
                    ).onErrorReturn {
                        return@onErrorReturn StashUploadResult(
                            StashUploadState.FAILED,
                            fileKey = null,
                            errorMessage = it.message,
                            retryAfterMillis = it.retryAfterMillis(),
                        )
                    }.blockingSingle()
            } finally {
                watching.cancel()
            }
        }
    }

    /**
     * Saves captions, depicts and P18 again for a file that an earlier try already put on Commons
     */
    private suspend fun retryPublishedUpload(
        contribution: Contribution,
        uploadedFilename: String,
    ) {
        notificationHelper.showUploadStarted(contribution)
        try {
            // MediaWiki returns the name with underscores, P18 needs it with spaces
            val uniqueFileName = uploadedFilename.replace('_', ' ')
            finishPublishedUpload(contribution, uploadedFilename, uniqueFileName, retrying = true)
        } catch (exception: Exception) {
            Timber.e(exception, "Saving captions and depicts failed for %s", uploadedFilename)
            contribution.state = Contribution.STATE_METADATA_PENDING
            contribution.errorInfo =
                if (contribution.pendingWikidataItem != null) {
                    exception.metadataErrorInfo()
                } else {
                    exception.uploadErrorCode()
                }
            // Wikidata errors keep their code apart from the readable message saved above
            contribution.setRetryWait(
                exception.retryAfterMillis(),
                (exception as? MwException)?.errorCode ?: contribution.errorInfo,
            )
            notificationHelper.showFailedNotification(contribution)
            contributionDao.saveSynchronous(contribution)
        }
    }

    /**
     * Publishes a file that is in the stash, then saves its captions, depicts and P18
     */
    private suspend fun publishFromStash(
        contribution: Contribution,
        filename: String,
        fileKey: String?,
    ) {
        val media = contribution.media
        // If the stash upload succeeds
        Timber.d("Upload to stash success for fileName: $filename")
        Timber.d("Ensure uniqueness of filename")
        val uniqueFileName = findUniqueFileName(filename)

        try {
            // Save the file under the categories that redirect categories point to
            media.categories?.let { categories ->
                media.categories = categoryRedirectResolver.resolve(categories).blockingGet()
            }

            // Upload the file from stash
            val uploadResult =
                uploadClient
                    .uploadFileFromStash(
                        contribution,
                        uniqueFileName,
                        fileKey,
                    ).blockingSingle()

            if (null != uploadResult && uploadResult.isSuccessful()) {
                Timber.d(
                    "Stash Upload success..proceeding to make wikidata edit",
                )

                // Kept until captions and depicts are saved, so a retry does not upload again
                contribution.uploadedFilename = uploadResult.filename
                contributionDao.saveSynchronous(contribution)
                finishPublishedUpload(
                    contribution,
                    uploadResult.filename,
                    uniqueFileName,
                    retrying = false,
                    publishedSha1 = uploadResult.imageInfo?.sha1,
                )
            } else {
                Timber.e("Stash Upload failed")
                notificationHelper.showFailedNotification(contribution)
                contribution.state = Contribution.STATE_FAILED
                contribution.chunkInfo = null
                contribution.retryNotBefore = null
                contributionDao.save(contribution).blockingAwait()
            }
        } catch (exception: Exception) {
            handlePublishFromStashFailure(contribution, filename, exception)
        }
    }

    private fun handlePublishFromStashFailure(
        contribution: Contribution,
        filename: String,
        exception: Exception,
    ) {
        Timber.e(exception)
        Timber.e("Upload from stash failed for contribution : $filename")
        val errorCode = exception.uploadErrorCode()
        val isPublished = contribution.uploadedFilename != null
        // Once the file is on Commons, only captions, depicts, and pending Wikidata item remain
        contribution.state = if (isPublished) Contribution.STATE_METADATA_PENDING else Contribution.STATE_FAILED
        contribution.errorInfo =
            if (isPublished && contribution.pendingWikidataItem != null) {
                exception.metadataErrorInfo()
            } else {
                errorCode
            }
        contribution.setRetryWait(
            exception.retryAfterMillis(),
            (exception as? MwException)?.errorCode ?: contribution.errorInfo,
        )
        notificationHelper.showFailedNotification(contribution)
        contributionDao.saveSynchronous(contribution)
        if (stashErrorCodes.contains(errorCode)) {
            clearChunks(contribution)
        }
    }

    /**
     * Sends a resumed upload again from the first chunk when its chunks can not be used any more,
     * otherwise marks it failed, and logs the user out if the login is no longer valid
     */
    private fun handleFailedStashUpload(
        contribution: Contribution,
        stashUploadResult: StashUploadResult,
        resumedFromChunks: Boolean,
    ) {
        Timber.e("""upload file to stash failed with status: ${stashUploadResult.state}""")
        if (stashUploadResult.errorMessage == NO_CONNECTION) {
            waitForConnection(contribution)
            return
        }

        // The chunks already on the server stay usable after a server problem or a dropped
        // connection, so Retry goes on from the next one. A stash error makes them useless.
        if (stashUploadResult.errorMessage in stashErrorCodes) {
            contribution.chunkInfo = null
        }
        if (restartsFromFirstChunk(resumedFromChunks, stashUploadResult.errorMessage)) {
            // Put it back in the queue without its chunks, so the loop sends it again
            // from the start. It has no chunks now, so this happens only once.
            Timber.w("Resumed upload failed with %s, sending it again", stashUploadResult.errorMessage)
            contribution.state = Contribution.STATE_QUEUED
            contribution.transferred = 0
            contributionDao.saveSynchronous(contribution)
            return
        }
        contribution.state = Contribution.STATE_FAILED
        contribution.errorInfo = stashUploadResult.errorMessage
        contribution.setRetryWait(stashUploadResult.retryAfterMillis)
        notificationHelper.showErrorNotification(contribution)
        contributionDao.saveSynchronous(contribution)
        if (stashUploadResult.errorMessage.equals(
                CsrfTokenClient.INVALID_TOKEN_ERROR_MESSAGE,
            )
        ) {
            Timber.e("Invalid Login, logging out")
            notificationHelper.showInvalidLoginNotification(contribution)
            val username = sessionManager.userName
            var logoutListener =
                CommonsApplication.BaseLogoutListener(
                    appContext,
                    appContext.getString(R.string.invalid_login_message),
                    username,
                )
            CommonsApplication
                .instance
                .clearApplicationData(appContext, logoutListener)
        }
    }

    /**
     * Saves captions, depicts and P18 for a file that is already on Commons. Records publication
     * for the picker first, so a later failure does not leave the original looking unhandled.
     */
    private suspend fun finishPublishedUpload(
        contribution: Contribution,
        filename: String,
        uniqueFileName: String,
        retrying: Boolean,
        publishedSha1: String? = null,
    ) {
        saveIntoUploadedStatus(contribution, publishedSha1, retrying)
        val activeContribution = createPendingWikidataItemIfNeeded(contribution)
        wikidataEditService
            .addDepictionsAndCaptions(filename, activeContribution, retrying)
            .blockingSubscribe()
        if (activeContribution.wikidataPlace == null) {
            Timber.d(
                "WikiDataEdit not required, upload success",
            )
            saveCompletedContribution(activeContribution, filename)
        } else {
            Timber.d(
                "WikiDataEdit required, making wikidata edit",
            )
            makeWikiDataEdit(filename, activeContribution, uniqueFileName)
        }
        notificationHelper.showSuccessNotification(activeContribution)
        if (appContext.contentResolver.persistedUriPermissions.any {
                it.uri == contribution.contentUri
            }
        ) {
            appContext.contentResolver.releasePersistableUriPermission(
                contribution.contentUri!!,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    /**
     * Creates the pending Wikidata place once the photo is already published on Commons,
     * swaps the placeholder depiction ID for the assigned QID, and persists the update
     * immediately so retries after a later P18/P180 error do not create duplicate items.
     */
    private fun createPendingWikidataItemIfNeeded(contribution: Contribution): Contribution {
        val pending = contribution.pendingWikidataItem ?: return contribution
        val newQid = wikidataEditService.createItem(pending.toCreateItemRequest())
        val updatedDepictions =
            contribution.depictedItems
                .map { item ->
                    if (item.id == PENDING_WIKIDATA_PLACE_ID) item.copy(id = newQid) else item
                }.distinctBy { it.id }
        val updated =
            contribution.copy(
                wikidataPlace = pending.toWikidataPlace(newQid),
                depictedItems = updatedDepictions,
                pendingWikidataItem = null,
            )
        contributionDao.saveSynchronous(updated)
        return updated
    }

    /**
     * Saves when this failed upload may be retried automatically, from the error code (by default
     * the one just put in errorInfo) and the wait the server asked for, or clears it if there is
     * nothing to wait for.
     */
    private fun Contribution.setRetryWait(
        retryAfterMillis: Long?,
        errorCode: String? = errorInfo,
    ) {
        retryNotBefore = nextAutomaticRetry(errorCode, retryAfterMillis, retries, System.currentTimeMillis())
    }

    /**
     * Puts an upload that failed only because the phone could not reach Commons back in the queue,
     * with the chunks it already sent, and stops taking uploads. doWork then asks WorkManager to
     * run the worker again, which waits until the phone is online.
     */
    private fun waitForConnection(contribution: Contribution) {
        Timber.w("Could not reach Commons, %s waits in the queue", contribution.media.filename)
        contribution.state = Contribution.STATE_QUEUED
        contributionDao.saveSynchronous(contribution)
        notificationHelper.showPausedNotification(contribution, R.string.upload_waiting_for_connection)
        waitingForConnection = true
    }

    private fun clearChunks(contribution: Contribution) {
        contribution.chunkInfo = null
        contributionDao.saveSynchronous(contribution)
    }

    /**
     * Make the WikiData Edit, if applicable
     */
    private suspend fun makeWikiDataEdit(
        filename: String,
        contribution: Contribution,
        uniqueFileName: String,
    ) {
        val wikiDataPlace = contribution.wikidataPlace
        if (wikiDataPlace != null) {
            if (!contribution.hasInvalidLocation()) {
                var revisionID: Long? = null
                var p18WasSkipped = !wikiDataPlace.imageValue.isNullOrBlank()
                try {
                    if (!p18WasSkipped) {
                        // Only set P18 if the place does not already have a picture
                        // Use uniqueFileName (the space-separated title that was
                        // actually uploaded, after findUniqueFileName's collision
                        // check) rather than uploadResult.filename, which MediaWiki
                        // returns in its underscored canonical form and triggers
                        // Wikidata's "Commons link should be well-formed" warning.
                        // contribution.media.filename must NOT be used here: it is
                        // the pre-upload title, which can differ from the real
                        // uploaded title when findUniqueFileName had to rename the
                        // file to avoid a collision with an existing Commons page.
                        val imageClaim =
                            wikidataEditService.createClaim(
                                wikiDataPlace,
                                uniqueFileName,
                                contribution.media.captions,
                                contribution.mimeType,
                            )
                        revisionID = imageClaim.revisionId
                        p18WasSkipped = imageClaim.skipped
                        if (null != revisionID) {
                            withContext(Dispatchers.IO) {
                                // The place is only cached if Nearby could load its details
                                val place = placesRepository.fetchPlace(wikiDataPlace.id)
                                if (place != null) {
                                    place.name = wikiDataPlace.name
                                    place.pic = HOME_URL + "File:$filename"
                                    placesRepository
                                        .save(place)
                                        .subscribeOn(Schedulers.io())
                                        .blockingAwait()
                                    Timber.d("Updated WikiItem place ${place.name} with image ${place.pic}")
                                }
                            }
                        }
                    }
                    // Always show success notification, whether P18 was set or skipped
                    notificationHelper.showSuccessNotification(contribution)
                } catch (exception: Exception) {
                    Timber.e(exception)
                }

                withContext(Dispatchers.Main) {
                    wikidataEditService.handleImageClaimResult(
                        contribution.wikidataPlace!!,
                        revisionID,
                        p18WasSkipped = p18WasSkipped,
                    )
                }
            } else {
                withContext(Dispatchers.Main) {
                    wikidataEditService.handleImageClaimResult(
                        contribution.wikidataPlace!!,
                        null,
                    )
                }
            }
        }
        saveCompletedContribution(contribution, filename)
    }

    private fun saveCompletedContribution(
        contribution: Contribution,
        filename: String,
    ) {
        val contributionFromUpload =
            mediaClient
                .getMedia("File:$filename")
                .map { media: Media? -> contribution.completeWith(media!!) }
                .blockingGet()
        contributionFromUpload.dateModified = Date()
        contributionDao.deleteAndSaveContribution(contribution, contributionFromUpload)

        // The file is on Commons now, so the app's own copy is not needed any more
        fileUtilsWrapper.deleteUploadFile(contribution.localUriPath)
    }

    /**
     * Saves the source and published hashes so the picker can hide the original image.
     * Older pending uploads can fall back to hashing the local upload copy.
     */
    private suspend fun saveIntoUploadedStatus(
        contribution: Contribution,
        publishedSha1: String?,
        retrying: Boolean,
    ) {
        val imageSha1 = contribution.imageSHA1?.takeIf(String::isNotBlank) ?: return
        if (retrying && uploadedStatusDao.countUploadedBySourceSHA1(imageSha1) > 0) return
        val modifiedSha1 =
            publishedSha1?.takeIf(String::isNotBlank)
                ?: contribution.localUri?.path?.let { path ->
                    runCatching {
                        fileUtilsWrapper.getSHA1(fileUtilsWrapper.getFileInputStream(path))
                    }.onFailure { error ->
                        Timber.w(error, "Could not read the local file, skipping its uploaded status")
                    }.getOrNull()
                }
        if (!modifiedSha1.isNullOrBlank()) {
            uploadedStatusDao.insertUploaded(
                UploadedStatus(
                    imageSha1,
                    modifiedSha1,
                    imageSha1 == modifiedSha1,
                    true,
                ),
            )
        }
    }

    // ForegroundServiceStartNotAllowedException only exists on Android 12 (API 31) and newer
    private fun isForegroundStartNotAllowed(e: IllegalStateException): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException

    /**
     * Puts uploads that are still marked in progress back in the queue, unless this process is
     * still uploading them. Those were left behind by a worker that was killed mid upload (for
     * example with the app process), and the loop in doWork would never start while they stay
     * in progress.
     */
    internal fun resumeInterruptedUploads() {
        contributionDao
            .getContribution(listOf(Contribution.STATE_IN_PROGRESS))
            .blockingGet()
            .filter { it.pageId !in uploadsInThisProcess }
            .forEach {
                it.state = Contribution.STATE_QUEUED
                contributionDao.saveSynchronous(it)
            }
    }

    /**
     * Deletes copies of picked pictures that no upload uses any more, for example when the upload
     * wizard was closed without uploading. Copies from the last day are kept, because they may
     * belong to an upload wizard that is still open.
     */
    internal fun deleteUnusedUploadCopies(copiesDirectory: File = PickedFiles.tempImageDirectory(appContext)) {
        val inUse =
            contributionDao
                .getContribution(
                    listOf(
                        Contribution.STATE_QUEUED,
                        Contribution.STATE_IN_PROGRESS,
                        Contribution.STATE_PAUSED,
                        Contribution.STATE_FAILED,
                        Contribution.STATE_METADATA_PENDING,
                    ),
                ).blockingGet()
                .mapNotNull { it.localUriPath?.canonicalPath }
                .toSet()
        val keepNewerThan = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        copiesDirectory
            .listFiles()
            ?.filter { it.lastModified() < keepNewerThan && it.canonicalPath !in inUse }
            ?.forEach { fileUtilsWrapper.deleteUploadFile(it) }
    }

    internal fun findUniqueFileName(fileName: String): String {
        var sequenceFileName: String? = fileName
        val random = Random()

        // Loops until sequenceFileName does not match any existing file names
        while (mediaClient
                .checkPageExistsUsingTitle(
                    "File:$sequenceFileName",
                ).blockingGet()
        ) {
            val randomHash = (random.nextInt(90000) + 10000).toString()

            sequenceFileName =
                if (fileName.indexOf('.') == -1) {
                    // Append the random hash in parentheses if no file extension is present
                    "$fileName ($randomHash)"
                } else {
                    val regex =
                        Pattern.compile("^(.*)(\\..+?)$")
                    val regexMatcher = regex.matcher(fileName)
                    // Append the random hash in parentheses before the file extension
                    if (regexMatcher.find()) {
                        "${regexMatcher.group(1)} ($randomHash)${regexMatcher.group(2)}"
                    } else {
                        "$fileName ($randomHash)"
                    }
                }
        }
        return sequenceFileName!!
    }

    companion object {
        // Uploads (pageIds) this process is sending right now. Uploads still marked in progress
        // that are not in here were interrupted, so they can go back in the queue.
        internal val uploadsInThisProcess: MutableSet<String> = Collections.synchronizedSet(HashSet())

        private const val PERCENT = 100L
    }
}
