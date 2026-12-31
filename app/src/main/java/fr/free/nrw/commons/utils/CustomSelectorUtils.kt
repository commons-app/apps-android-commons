package fr.free.nrw.commons.utils

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import fr.free.nrw.commons.customselector.model.Image
import fr.free.nrw.commons.customselector.ui.selector.ImageLoader
import fr.free.nrw.commons.filepicker.PickedFiles
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.upload.FileProcessor
import fr.free.nrw.commons.upload.FileUtilsWrapper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.rx2.await
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Util Class for Custom Selector
 */
object CustomSelectorUtils {
    /**
     * Get image sha1 from uri, used to retrieve the original image sha1.
     */
    suspend fun getImageSHA1(
        uri: Uri,
        ioDispatcher: CoroutineDispatcher,
        fileUtilsWrapper: FileUtilsWrapper,
        contentResolver: ContentResolver,
    ): String =
        withContext(ioDispatcher) {
            try {
                val result = fileUtilsWrapper.getSHA1(contentResolver.openInputStream(uri))
                result
            } catch (e: FileNotFoundException) {
                e.printStackTrace()
                ""
            }
        }

    /**
     * Generates modified SHA1 of an image
     */
    suspend fun generateModifiedSHA1(
        image: Image,
        defaultDispatcher: CoroutineDispatcher,
        context: Context,
        fileProcessor: FileProcessor,
        fileUtilsWrapper: FileUtilsWrapper,
    ): String? =
        withContext(defaultDispatcher) {
            try {
                val copy = PickedFiles.pickedExistingPicture(context, image.uri).file
                try {
                    val exif =
                        try {
                            ExifInterface(copy)
                        } catch (e: IOException) {
                            Timber.e(e)
                            null
                        }
                    fileProcessor.redactExifTags(exif, fileProcessor.getExifTagsToRedact(), copy.path)
                    fileUtilsWrapper.getFileInputStream(copy.path).use { fileUtilsWrapper.getSHA1(it) }
                } finally {
                    copy.delete()
                }
            } catch (e: IOException) {
                Timber.w(e, "Could not prepare the modified image for duplicate checking")
                null
            }
        }

    /**
     * Query SHA1, return result if previously queried, otherwise start a new query.
     *
     * @return true if the image exists on Commons, false otherwise.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun checkWhetherFileExistsOnCommonsUsingSHA1(
        sha1: String,
        ioDispatcher: CoroutineDispatcher,
        mediaClient: MediaClient,
    ): ImageLoader.Result =
        withContext(ioDispatcher) {
            var result: ImageLoader.Result = ImageLoader.Result.FALSE
            try {
                if (mediaClient.checkFileExistsUsingSha(sha1).await()) {
                    result = ImageLoader.Result.TRUE
                }
            } catch (e: IOException) {
                // Covers UnknownHostException, ConnectException and other network/IO failures.
                Timber.e(e, "Network Connection Error")
                result = ImageLoader.Result.ERROR
            } catch (e: Exception) {
                // Other failures, such as MwException or a missing API response, must not escape
                // into ImageLoader's MainScope, where they would crash the custom selector.
                Timber.e(e, "Unexpected error while checking whether the file exists")
                result = ImageLoader.Result.ERROR
            }
            result
        }
}
