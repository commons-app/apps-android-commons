package fr.free.nrw.commons.settings.sync

import fr.free.nrw.commons.customselector.database.NotForUploadStatus
import fr.free.nrw.commons.customselector.database.NotForUploadStatusDao
import fr.free.nrw.commons.customselector.database.UploadedStatus
import fr.free.nrw.commons.customselector.database.UploadedStatusDao
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the checksums of uploaded and "not for upload" pictures for the settings backup,
 * and puts them back into the database on restore.
 */
@Singleton
class PictureChecksumsBackup
    @Inject
    constructor(
        private val uploadedStatusDao: UploadedStatusDao,
        private val notForUploadStatusDao: NotForUploadStatusDao,
    ) {
        /**
         * Collects the checksums, keeping them within [maxBytes] of JSON so that a large
         * collection cannot push the backup page over the wiki's size limit.
         * "Not for upload" entries go first, as only the user knows them, then the newest uploads.
         */
        suspend fun collect(maxBytes: Int): PictureChecksumsData {
            var bytesLeft = maxBytes

            fun fits(entries: List<String>): List<String> {
                val kept =
                    entries.takeWhile { entry ->
                        bytesLeft -= entry.length + JSON_BYTES_PER_ENTRY
                        bytesLeft >= 0
                    }
                if (kept.size < entries.size) {
                    Timber.w("Backup page is full, leaving out %d checksums", entries.size - kept.size)
                }
                return kept
            }

            val notForUpload = fits(notForUploadStatusDao.getAll().map { it.imageSHA1 })
            val uploaded = fits(uploadedStatusDao.getAllUploaded().map { it.toEntry() })
            return PictureChecksumsData(notForUpload, uploaded)
        }

        /**
         * Adds the backed up checksums to the ones already on this device.
         */
        suspend fun restore(checksums: PictureChecksumsData) {
            checksums.notForUpload.forEach { sha1 ->
                notForUploadStatusDao.insert(NotForUploadStatus(sha1))
            }
            // Oldest first, so the newest upload also gets the newest lastUpdated here
            checksums.uploaded.asReversed().forEach { entry ->
                val imageSHA1 = entry.substringBefore(SEPARATOR)
                val modifiedImageSHA1 = entry.substringAfter(SEPARATOR)
                if (uploadedStatusDao.countUploadedBySourceSHA1(imageSHA1) == 0) {
                    uploadedStatusDao.insertUploaded(
                        UploadedStatus(
                            imageSHA1,
                            modifiedImageSHA1,
                            imageSHA1 == modifiedImageSHA1,
                            true,
                        ),
                    )
                }
            }
        }

        private fun UploadedStatus.toEntry(): String =
            if (imageResult || imageSHA1 == modifiedImageSHA1) {
                imageSHA1
            } else {
                "$imageSHA1$SEPARATOR$modifiedImageSHA1"
            }

        private companion object {
            const val SEPARATOR = ':'

            /**
             * MediaWiki pretty-prints JSON pages, so each entry is stored on its own line:
             * 12 spaces of indent, two quotes, a comma and a newline.
             */
            const val JSON_BYTES_PER_ENTRY = 16
        }
    }
