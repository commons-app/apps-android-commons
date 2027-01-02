package fr.free.nrw.commons.upload.worker

import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.upload.FileUtilsWrapper
import fr.free.nrw.commons.upload.UploadResult
import timber.log.Timber

/**
 * Publishing a file can fail after Commons published it, when the connection drops before its
 * answer comes back. This asks Commons whether that happened.
 */
internal class LostPublishAnswerCheck(
    private val fileUtils: FileUtilsWrapper,
    private val mediaClient: MediaClient,
) {
    /**
     * Returns a successful result for the file this user put on Commons with this upload, or null
     * if it is not on Commons or Commons can not be asked
     *
     * @param error why publishing failed
     * @param fileKey the stash key the file was published from
     * @param userName the user who is uploading
     */
    fun publishedAnyway(
        error: Exception,
        contribution: Contribution,
        fileKey: String?,
        userName: String?,
    ): UploadResult? {
        val path = contribution.localUri?.path
        // When Commons answered with an error, it did not publish the file
        val name =
            if (error.isConnectionProblem() && path != null && userName != null) {
                findOnCommons(path, userName)
            } else {
                null
            }
        name?.let { Timber.w(error, "The answer was lost, but %s is on Commons", it) }
        return name?.let { UploadResult("Success", fileKey.orEmpty(), 0, it) }
    }

    private fun findOnCommons(
        path: String,
        userName: String,
    ): String? =
        runCatching {
            // The stash has the local copy, which can differ from the file the user picked
            val sha1 = fileUtils.getSHA1(fileUtils.getFileInputStream(path))
            if (sha1.isBlank()) null else mediaClient.findFileUploadedBy(sha1, userName).blockingGet()
        }.onFailure { checkError ->
            Timber.w(checkError, "Could not check whether the file reached Commons")
        }.getOrNull()
}
