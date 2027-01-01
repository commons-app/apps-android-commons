package fr.free.nrw.commons.upload

import com.google.gson.Gson
import com.google.gson.JsonObject
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.auth.csrf.CsrfTokenClient
import fr.free.nrw.commons.contributions.ChunkInfo
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.ContributionDao
import fr.free.nrw.commons.di.NetworkingModule
import fr.free.nrw.commons.upload.worker.UploadWorker.NotificationUpdateProgressListener
import fr.free.nrw.commons.upload.worker.failureReason
import fr.free.nrw.commons.upload.worker.retryAfterMillis
import fr.free.nrw.commons.utils.TimeProvider
import fr.free.nrw.commons.wikidata.mwapi.MwException
import fr.free.nrw.commons.wikidata.mwapi.MwIOException
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.disposables.CompositeDisposable
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Date
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class UploadClient
    @Inject
    constructor(
        private val uploadInterface: UploadInterface,
        @Named(NetworkingModule.NAMED_COMMONS_CSRF) private val csrfTokenClient: CsrfTokenClient,
        private val pageContentsCreator: PageContentsCreator,
        private val fileUtilsWrapper: FileUtilsWrapper,
        private val gson: Gson,
        private val timeProvider: TimeProvider,
        private val contributionDao: ContributionDao,
    ) {
        private val chunkSize = 512 * 1024 // 512 KB

        // This is maximum duration for which a stash is persisted on MediaWiki
        // https://www.mediawiki.org/wiki/Manual:$wgUploadStashMaxAge
        private val maxChunkAge = 6 * 3600 * 1000 // 6 hours
        private val compositeDisposable = CompositeDisposable()

        /**
         * Upload file to stash in chunks of specified size. Uploading files in chunks will make
         * handling of large files easier. Also, it will be useful in supporting pause/resume of
         * uploads
         */
        @Throws(IOException::class)
        fun uploadFileToStash(
            filename: String,
            contribution: Contribution,
            notificationUpdater: NotificationUpdateProgressListener,
        ): Observable<StashUploadResult> {
            if (contribution.isCompleted()) {
                return Observable.just(
                    StashUploadResult(StashUploadState.SUCCESS, contribution.fileKey, null),
                )
            }

            val file = contribution.localUriPath
            val fileChunks = fileUtilsWrapper.getFileChunks(file, chunkSize)
            val mediaType = fileUtilsWrapper.getMimeType(file)?.toMediaTypeOrNull()

            val chunkInfo = AtomicReference<ChunkInfo?>()
            if (isStashValid(contribution)) {
                chunkInfo.set(contribution.chunkInfo)
                Timber.d(
                    "Chunk: Next Chunk: %s, Total Chunks: %s",
                    contribution.chunkInfo?.indexOfNextChunkToUpload,
                    contribution.chunkInfo?.totalChunks,
                )
            }

            val index = AtomicInteger()
            val failures = AtomicBoolean()
            val error = AtomicReference<Throwable?>()
            // A pause stops a round of chunks. If the pause has already ended when the round
            // stops, another round goes on from the next chunk.
            var result: Observable<StashUploadResult>?
            do {
                index.set(0)
                val stoppedEarly =
                    sendChunks(contribution, failures, fileChunks) { chunkFile ->
                        processChunk(
                            filename,
                            contribution,
                            notificationUpdater,
                            chunkFile,
                            failures,
                            chunkInfo,
                            index,
                            error,
                            mediaType!!,
                            file!!,
                            fileChunks.size,
                        )
                    }
                result = stashResult(contribution, failures, error, chunkInfo, stoppedEarly)
            } while (result == null)
            // The chunks were sent one after the other above, so they are not needed any more.
            // A retry splits the file again.
            fileChunks.forEach { fileUtilsWrapper.deleteUploadFile(it) }

            return result
        }

        /**
         * Sends the chunks in order, and stops at the first one that cannot be sent because the
         * upload was paused, cancelled or failed. Returns true when it stopped before the end.
         */
        private fun sendChunks(
            contribution: Contribution,
            failures: AtomicBoolean,
            fileChunks: List<File>,
            send: (File) -> Unit,
        ): Boolean {
            for (chunkFile in fileChunks) {
                // Going on after a skipped chunk would send the next ones at the wrong place in
                // the file, so the round stops here
                if (contributionDao.getContribution(contribution.pageId) == null ||
                    !canProcess(contributionDao, contribution, failures)
                ) {
                    return true
                }
                send(chunkFile)
            }
            return false
        }

        /**
         * Result of a round of chunks: cancelled, paused, failed or done, or null when a pause
         * stopped the round and has already ended, so the remaining chunks still have to be sent.
         */
        private fun stashResult(
            contribution: Contribution,
            failures: AtomicBoolean,
            error: AtomicReference<Throwable?>,
            chunkInfo: AtomicReference<ChunkInfo?>,
            stoppedEarly: Boolean,
        ): Observable<StashUploadResult>? =
            when {
                contributionDao.getContribution(contribution.pageId) == null -> {
                    Observable.just(StashUploadResult(StashUploadState.CANCELLED, null, "Upload cancelled"))
                }
                contributionDao.getContribution(contribution.pageId).state == Contribution.STATE_PAUSED ||
                    CommonsApplication.isPaused -> {
                    Timber.d("Upload stash paused %s", contribution.pageId)
                    Observable.just(StashUploadResult(StashUploadState.PAUSED, null, null))
                }
                failures.get() -> {
                    Timber.d("Upload stash contains failures %s", contribution.pageId)
                    Observable.just(
                        StashUploadResult(
                            StashUploadState.FAILED,
                            null,
                            error.get()?.failureReason(),
                            error.get()?.retryAfterMillis(),
                        ),
                    )
                }
                // Until its last chunk arrives, the stash only holds the first chunk, so the upload
                // is only done when the last chunk was sent
                chunkInfo.get()?.let { it.indexOfNextChunkToUpload == it.totalChunks } == true -> {
                    Timber.d("Upload stash success %s", contribution.pageId)
                    Observable.just(
                        StashUploadResult(
                            StashUploadState.SUCCESS,
                            chunkInfo.get()?.uploadResult?.filekey,
                            "success",
                        ),
                    )
                }
                stoppedEarly -> null
                else -> {
                    Timber.d("Upload stash failed %s", contribution.pageId)
                    Observable.just(StashUploadResult(StashUploadState.FAILED, null, null))
                }
            }

        private fun processChunk(
            filename: String,
            contribution: Contribution,
            notificationUpdater: NotificationUpdateProgressListener,
            chunkFile: File,
            failures: AtomicBoolean,
            chunkInfo: AtomicReference<ChunkInfo?>,
            index: AtomicInteger,
            error: AtomicReference<Throwable?>,
            mediaType: MediaType,
            file: File,
            totalChunks: Int,
        ) {
            if (shouldSkip(chunkInfo, index)) {
                index.incrementAndGet()
                Timber.d("Chunk: Increment and return: %s", index.get())
                return
            }

            index.getAndIncrement()

            val offset = chunkInfo.get()?.uploadResult?.offset ?: 0
            Timber.d("Chunk: Sending Chunk number: %s, offset: %s", index.get(), offset)

            val filekey = chunkInfo.get()?.uploadResult?.filekey
            val requestBody = chunkFile.asRequestBody(mediaType)
            val listener = { transferred: Long, total: Long ->
                notificationUpdater.onProgress(transferred, total)
            }
            val countingRequestBody = CountingRequestBody(requestBody, listener, offset.toLong(), file.length())

            compositeDisposable.add(
                uploadChunkToStash(
                    filename,
                    file.length(),
                    offset.toLong(),
                    filekey,
                    countingRequestBody,
                ).subscribe(
                    { uploadResult: UploadResult ->
                        Timber.d(
                            "Chunk: Received Chunk number: %s, offset: %s",
                            index.get(),
                            uploadResult.offset,
                        )
                        chunkInfo.set(ChunkInfo(uploadResult, index.get(), totalChunks))
                        notificationUpdater.onChunkUploaded(contribution, chunkInfo.get())
                    },
                    { throwable: Throwable? ->
                        Timber.e(throwable, "Received error in chunk upload")
                        error.set(throwable)
                        failures.set(true)
                    },
                ),
            )
        }

        /**
         * Stash is valid for 6 hours. This function checks the validity of stash
         *
         * @param contribution
         * @return
         */
        private fun isStashValid(contribution: Contribution): Boolean =
            contribution.chunkInfo != null &&
                contribution.dateModified!!.after(
                    Date(
                        timeProvider.currentTimeMillis() - maxChunkAge,
                    ),
                )

        /**
         * Uploads a file chunk to stash
         *
         * @param filename            The name of the file being uploaded
         * @param fileSize            The total size of the file
         * @param offset              The offset returned by the previous chunk upload
         * @param fileKey             The filekey returned by the previous chunk upload
         * @param countingRequestBody Request body with chunk file
         * @return
         */
        @Suppress("TooGenericExceptionCaught")
        fun uploadChunkToStash(
            filename: String?,
            fileSize: Long,
            offset: Long,
            fileKey: String?,
            countingRequestBody: CountingRequestBody,
        ): Observable<UploadResult> =
            try {
                val filePart =
                    MultipartBody.Part.createFormData(
                        "chunk",
                        URLEncoder.encode(filename, "utf-8"),
                        countingRequestBody,
                    )
                uploadInterface
                    .uploadFileToStash(
                        toRequestBody(filename),
                        toRequestBody(fileSize.toString()),
                        toRequestBody(offset.toString()),
                        toRequestBody(fileKey),
                        toRequestBody(csrfTokenClient.getTokenBlocking()),
                        filePart,
                    ).map { uploadResponse: JsonObject? ->
                        val uploadResult = gson.fromJson(uploadResponse, UploadResponse::class.java)
                        if (uploadResult.upload == null) {
                            val exception = gson.fromJson(uploadResponse, MwException::class.java)
                            Timber.e(exception, "Error in uploading chunk to stash")
                            throw IOException(exception.errorCode, exception)
                        }
                        uploadResult.upload
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Eager token and part creation failures are delivered to subscribers, as before.
                Timber.e(e, "Failed to upload chunk to stash")
                Observable.error(e)
            }

        /**
         * Converts string value to request body
         */
        private fun toRequestBody(value: String?): RequestBody? = value?.toRequestBody(MultipartBody.FORM)

        @Suppress("TooGenericExceptionCaught")
        fun uploadFileFromStash(
            contribution: Contribution?,
            uniqueFileName: String?,
            fileKey: String?,
        ): Observable<UploadResult?> =
            try {
                uploadInterface
                    .uploadFileFromStash(
                        csrfTokenClient.getTokenBlocking(),
                        pageContentsCreator.createFrom(contribution),
                        CommonsApplication.DEFAULT_EDIT_SUMMARY,
                        uniqueFileName!!,
                        fileKey!!,
                    ).map { uploadResponse: JsonObject? ->
                        val uploadResult = gson.fromJson(uploadResponse, UploadResponse::class.java)
                        if (uploadResult.upload == null) {
                            val exception = gson.fromJson(uploadResponse, MwException::class.java)
                            Timber.e(exception, "Error in uploading file from stash")
                            throw IOException(exception.errorCode, exception)
                        }
                        uploadResult.upload
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Exception occurred in uploading file from stash")
                Observable.error(e)
            }

        /**
         * Checks if Commons would refuse a file name, because it is on the title blacklist or
         * because it is not a valid title. Commons only checks the title blacklist when publishing,
         * after the whole file has been uploaded.
         *
         * @param fileName Photo.jpg
         */
        fun checkFileName(fileName: String): Single<FileNameCheck> =
            uploadInterface
                // MediaWiki replaces these characters with "-" when uploading, so the same name is checked
                .checkTitleBlacklist("File:" + fileName.replace(ILLEGAL_FILE_NAME_CHARACTERS, "-"))
                .map {
                    if (it.titleblacklist?.result == "blacklisted") FileNameCheck.BLACKLISTED else FileNameCheck.OK
                }.onErrorResumeNext { throwable: Throwable ->
                    // After the characters above are replaced, the upload fails with illegal-filename too
                    if (throwable is MwIOException && throwable.error.code == "invalidtitle") {
                        Single.just(FileNameCheck.INVALID)
                    } else {
                        Single.error(throwable)
                    }
                }
    }

/**
 * Result of [UploadClient.checkFileName]
 */
enum class FileNameCheck {
    OK,
    BLACKLISTED,
    INVALID,
}

// Characters that MediaWiki's wfStripIllegalFilenameChars() replaces with "-" in uploaded file names
internal val ILLEGAL_FILE_NAME_CHARACTERS = Regex("[#<>\\[\\]|{}:/\\\\]")

private fun canProcess(
    contributionDao: ContributionDao,
    contribution: Contribution,
    failures: AtomicBoolean,
): Boolean {
    // As long as the contribution hasn't been paused and there are no errors,
    // we can process the current chunk.
    return !(
        contributionDao.getContribution(contribution.pageId).state == Contribution.STATE_PAUSED ||
            failures.get() ||
            CommonsApplication.isPaused
    )
}

private fun shouldSkip(
    chunkInfo: AtomicReference<ChunkInfo?>,
    index: AtomicInteger,
): Boolean = chunkInfo.get()?.let { index.get() < it.indexOfNextChunkToUpload } ?: false
