package fr.free.nrw.commons.filepicker

/**
 * Files received from another app, ready to be uploaded.
 *
 * @property files The files that can be uploaded
 * @property skippedCount The number of shared files that were left out because Commons does not
 * accept their format, not counting MP4 and M4A files
 * @property tooLargeCount The number of shared files that were left out because they are larger
 * than Commons accepts
 * @property mp4Count The number of shared MP4 and M4A files, which were left out because Commons
 * does not accept them
 */
data class ExternalImagesResult(
    val files: List<UploadableFile>,
    val skippedCount: Int,
    val tooLargeCount: Int = 0,
    val mp4Count: Int = 0,
)
