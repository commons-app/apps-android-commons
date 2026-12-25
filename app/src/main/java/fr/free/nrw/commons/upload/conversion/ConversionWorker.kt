package fr.free.nrw.commons.upload.conversion

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/**
 * Converts a video to WebM with [WebmConverter] in the background, with its progress and a Cancel
 * button in a notification, so that it goes on when the user leaves the app.
 *
 * It takes [KEY_SOURCE] (the video's Uri) and [KEY_TARGET] (the path of the WebM to write), and
 * reports [KEY_PROGRESS] from 0 to 1. When it fails, [KEY_ERROR] tells why. When it fails or is
 * cancelled, no WebM is left behind.
 * [KEY_TRIM_START_US] and [KEY_TRIM_END_US] are optional, WebM is written to a per-work file and
 * renamed when complete.
 */
class ConversionWorker(
    private val appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    private val notifications = NotificationManagerCompat.from(appContext)
    private val notificationId = notificationIdOf(id)
    private val notice = ConversionNotification(appContext, notificationId) { id }

    override suspend fun doWork(): Result {
        val source = inputData.getString(KEY_SOURCE)?.toUri()
        val target = inputData.getString(KEY_TARGET)?.let(::File)
        val trim =
            inputData.getLong(KEY_TRIM_END_US, -1).takeIf { it >= 0 }?.let { endUs ->
                TrimRange(inputData.getLong(KEY_TRIM_START_US, 0), endUs)
            }
        val problem = findProblem(source, target, trim)
        if (problem != null || source == null || target == null) {
            return failed(problem ?: ERROR_BAD_INPUT)
        }
        return convert(source, target, trim)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = notice.foregroundInfo(0)

    private fun findProblem(
        source: Uri?,
        target: File?,
        trim: TrimRange?,
    ): String? =
        when {
            source == null || target == null -> ERROR_BAD_INPUT
            trim != null && !trim.isLongEnough -> ERROR_BAD_INPUT
            !WebmConverter.isSupported() -> ERROR_NOT_SUPPORTED
            !hasRoomFor(estimatedWebmBytes(appContext, source, trim), freeBytes(target)) -> ERROR_NO_SPACE
            else -> null
        }

    private suspend fun convert(
        source: Uri,
        target: File,
        trim: TrimRange?,
    ): Result {
        startForeground()
        val part = File("${target.path}.$id.part")
        return try {
            WebmConverter(appContext).convert(source, part, trim, ::showProgress)
            if (!part.renameTo(target)) {
                throw IOException("Could not rename the converted video")
            }
            Result.success(workDataOf(KEY_TARGET to target.absolutePath))
        } catch (e: CancellationException) {
            // A cancellation is an IllegalStateException too: let it stop the work
            throw e
        } catch (e: IOException) {
            conversionFailed(e)
        } catch (e: IllegalStateException) {
            // MediaCodec errors are IllegalStateExceptions
            conversionFailed(e)
        } catch (e: IllegalArgumentException) {
            conversionFailed(e)
        } finally {
            // Nothing is left to delete once the file was renamed
            part.delete()
            notifications.cancel(notificationId)
        }
    }

    private suspend fun startForeground() {
        try {
            setForeground(notice.foregroundInfo(0))
        } catch (e: IllegalStateException) {
            // Android 12+ does not let a background app start a foreground service, for example
            // when the work is retried after the app was killed. Convert as normal background work.
            if (!isForegroundStartNotAllowed(e)) {
                throw e
            }
            Timber.w(e, "Could not start the foreground service, converting in the background")
        }
    }

    @SuppressLint("MissingPermission")
    private fun showProgress(progress: Float) {
        setProgressAsync(workDataOf(KEY_PROGRESS to progress))
        if (notifications.areNotificationsEnabled()) {
            notifications.notify(notificationId, notice.build((progress * PERCENT).toInt()))
        }
    }

    private fun conversionFailed(e: Exception): Result {
        Timber.e(e, "Could not convert the video to WebM")
        return failed(ERROR_FAILED)
    }

    private fun failed(error: String): Result = Result.failure(workDataOf(KEY_ERROR to error))

    private fun freeBytes(target: File): Long {
        val folder = target.absoluteFile.parentFile ?: return 0
        folder.mkdirs()
        return folder.usableSpace
    }

    private fun isForegroundStartNotAllowed(e: IllegalStateException): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException

    companion object {
        /** The Uri of the video to convert. */
        const val KEY_SOURCE = "source"

        /** The path of the WebM file to write. */
        const val KEY_TARGET = "target"

        /** Where the part to keep starts, in microseconds. */
        const val KEY_TRIM_START_US = "trim_start_us"

        /** Where the part to keep ends, in microseconds. Without it the whole video is converted. */
        const val KEY_TRIM_END_US = "trim_end_us"

        /** How much is converted, from 0 to 1. */
        const val KEY_PROGRESS = "progress"

        /** Why the conversion failed: one of the ERROR_ values. */
        const val KEY_ERROR = "error"

        const val ERROR_BAD_INPUT = "bad_input"
        const val ERROR_NOT_SUPPORTED = "not_supported"
        const val ERROR_NO_SPACE = "no_space"
        const val ERROR_FAILED = "failed"

        private const val PERCENT = 100

        /**
         * Starts converting [source] into [target] in the background, keeping only [trim] of it
         * (or all of it when [trim] is null). By default it replaces any conversion still writing
         * [target]; with [ExistingWorkPolicy.KEEP] it leaves one that is still running. Follow it
         * with [WorkManager.getWorkInfoByIdFlow].
         */
        fun enqueue(
            context: Context,
            source: Uri,
            target: File,
            policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE,
            trim: TrimRange? = null,
        ): UUID {
            val input =
                Data
                    .Builder()
                    .putString(KEY_SOURCE, source.toString())
                    .putString(KEY_TARGET, target.absolutePath)
            trim?.let {
                input.putLong(KEY_TRIM_START_US, it.startUs).putLong(KEY_TRIM_END_US, it.endUs)
            }
            val request =
                OneTimeWorkRequestBuilder<ConversionWorker>()
                    .setInputData(input.build())
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(workName(target), policy, request)
            return request.id
        }

        internal fun workName(target: File): String = "convert_to_webm:${target.absolutePath}"

        /**
         * The notification of the conversion [workId]. Each conversion has its own, so that videos
         * converted at the same time each show their progress, with a Cancel that stops only them.
         */
        internal fun notificationIdOf(workId: UUID): Int = workId.hashCode()
    }
}
