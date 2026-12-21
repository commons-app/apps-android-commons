package fr.free.nrw.commons.customselector.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import java.util.Calendar

/**
 * UploadedStatusDao for Custom Selector.
 */
@Dao
abstract class UploadedStatusDao {
    /**
     * Insert into uploaded status.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(uploadedStatus: UploadedStatus)

    /**
     * Update uploaded status entry.
     */
    @Update
    abstract suspend fun update(uploadedStatus: UploadedStatus)

    /**
     * Query all pictures confirmed to be on Commons, newest first.
     */
    @Query(
        "SELECT * FROM uploaded_table WHERE imageResult = 1 OR modifiedImageResult = 1 " +
            "ORDER BY lastUpdated DESC",
    )
    abstract suspend fun getAllUploaded(): List<UploadedStatus>

    /**
     * Query uploaded status with image sha1.
     */
    @Query("SELECT * FROM uploaded_table WHERE imageSHA1 = (:imageSHA1) ")
    abstract suspend fun getFromImageSHA1(imageSHA1: String): UploadedStatus?

    /**
     * Query uploaded status with modified image sha1.
     */
    @Query("SELECT * FROM uploaded_table WHERE modifiedImageSHA1 = (:modifiedImageSHA1) ")
    abstract suspend fun getFromModifiedImageSHA1(modifiedImageSHA1: String): UploadedStatus?

    /**
     * Records an upload or lookup result. A negative lookup that finishes after the upload
     * must not overwrite the confirmed publication.
     */
    @Transaction
    open suspend fun insertUploaded(uploadedStatus: UploadedStatus) {
        val foundUpload = uploadedStatus.imageResult || uploadedStatus.modifiedImageResult
        if (
            !foundUpload &&
            (
                countUploadedBySourceSHA1(uploadedStatus.imageSHA1) > 0 ||
                    findByModifiedImageSHA1(uploadedStatus.modifiedImageSHA1, true) > 0
            )
        ) {
            return
        }
        uploadedStatus.lastUpdated = Calendar.getInstance().time
        insert(withoutConfirmedConflict(uploadedStatus) ?: return)
    }

    /**
     * modifiedImageSHA1 is unique and inserts use REPLACE, so saving a source that shares its
     * published hash with another confirmed source would delete that source's row and make the
     * original actionable again. In that case the new source is stored under its own hash instead.
     * Returns null when no safe row exists, because the other source already covers the hash.
     */
    private suspend fun withoutConfirmedConflict(uploadedStatus: UploadedStatus): UploadedStatus? {
        val existing = getFromModifiedImageSHA1(uploadedStatus.modifiedImageSHA1)
        val takenByOtherSource =
            existing != null &&
                existing.imageSHA1 != uploadedStatus.imageSHA1 &&
                (existing.imageResult || existing.modifiedImageResult)
        if (!takenByOtherSource) return uploadedStatus
        val ownHash = uploadedStatus.imageSHA1
        return if (getFromModifiedImageSHA1(ownHash) == null) {
            uploadedStatus.copy(modifiedImageSHA1 = ownHash)
        } else {
            null
        }
    }

    /**
     * Counts confirmed uploads of the source image, including edited versions.
     */
    @Query(
        "SELECT COUNT(*) FROM uploaded_table WHERE imageSHA1 = :imageSHA1 " +
            "AND (imageResult = 1 OR modifiedImageResult = 1)",
    )
    abstract suspend fun countUploadedBySourceSHA1(imageSHA1: String): Int

    /**
     * Check whether the modifiedImageSHA1 is present in database
     */
    @Query(
        "SELECT COUNT() FROM uploaded_table WHERE modifiedImage" +
            "SHA1 = (:modifiedImageSHA1) AND modifiedImageResult = " +
            "(:modifiedImageResult) ",
    )
    abstract suspend fun findByModifiedImageSHA1(
        modifiedImageSHA1: String,
        modifiedImageResult: Boolean,
    ): Int

    /**
     * Asynchronous image sha1 query.
     */
    suspend fun getUploadedFromImageSHA1(imageSHA1: String): UploadedStatus? = getFromImageSHA1(imageSHA1)
}
