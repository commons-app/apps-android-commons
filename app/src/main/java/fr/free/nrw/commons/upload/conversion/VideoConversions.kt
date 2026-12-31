package fr.free.nrw.commons.upload.conversion

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import fr.free.nrw.commons.filepicker.UploadableFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

/** Where the conversion of a phone video to WebM is. */
sealed interface ConversionState {
    /** Still converting; [fraction] goes from 0 to 1. */
    data class Converting(
        val fraction: Float,
    ) : ConversionState

    /** The WebM is ready to upload. */
    data object Done : ConversionState

    /** The video could not be converted, [error] is one of the ConversionWorker.ERROR_ values. */
    data class Failed(
        val error: String?,
    ) : ConversionState

    /** The user stopped the conversion. */
    data object Cancelled : ConversionState
}

/**
 * Starts, follows and stops the conversion of the phone videos being uploaded, so that the upload
 * screen doesn't deal with WorkManager itself. Each conversion is found by the WebM it writes.
 */
object VideoConversions {
    /**
     * Starts converting [file] if it is a phone video. A conversion that is already running, for
     * example after the screen was rotated, goes on instead of starting again.
     */
    fun start(
        context: Context,
        file: UploadableFile,
    ) {
        if (file.convertsFromVideo) {
            ConversionWorker.enqueue(context, file.contentUri, file.file, ExistingWorkPolicy.KEEP, file.trim)
        }
    }

    /**
     * Converts [file] again after its trim changed. The earlier WebM is deleted first, so it is
     * not taken for the new one.
     */
    fun restart(
        context: Context,
        file: UploadableFile,
    ) {
        if (file.convertsFromVideo) {
            file.file.delete()
            ConversionWorker.enqueue(context, file.contentUri, file.file, ExistingWorkPolicy.REPLACE, file.trim)
        }
    }

    /** Stops converting [file]. The worker deletes the half-made WebM. */
    fun cancel(
        context: Context,
        file: UploadableFile,
    ) {
        if (file.convertsFromVideo) {
            WorkManager.getInstance(context).cancelUniqueWork(ConversionWorker.workName(file.file))
        }
    }

    /**
     * Stops converting [file] and deletes its WebM, for a video that won't be uploaded, so that
     * converted videos don't pile up in the app's storage.
     */
    fun discard(
        context: Context,
        file: UploadableFile,
    ) {
        if (file.convertsFromVideo) {
            cancel(context, file)
            file.file.delete()
        }
    }

    /** Follows the conversion that writes [target]. */
    fun state(
        context: Context,
        target: File,
    ): Flow<ConversionState> =
        WorkManager
            .getInstance(context)
            .getWorkInfosForUniqueWorkFlow(ConversionWorker.workName(target))
            .map { infos -> toState(infos.lastOrNull(), target) }
            .distinctUntilChanged()

    /**
     * Reads the state of a conversion. When WorkManager knows nothing about it yet (just after it
     * was started) it counts as starting, and when WorkManager has forgotten a finished one, the
     * WebM shows whether it was converted.
     */
    internal fun toState(
        info: WorkInfo?,
        target: File,
    ): ConversionState =
        when (info?.state) {
            null -> if (target.exists()) ConversionState.Done else ConversionState.Converting(0f)
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED, WorkInfo.State.RUNNING ->
                ConversionState.Converting(info.progress.getFloat(ConversionWorker.KEY_PROGRESS, 0f))
            WorkInfo.State.SUCCEEDED ->
                if (target.exists()) ConversionState.Done else ConversionState.Converting(0f)
            WorkInfo.State.FAILED -> ConversionState.Failed(info.outputData.getString(ConversionWorker.KEY_ERROR))
            WorkInfo.State.CANCELLED -> ConversionState.Cancelled
        }
}
