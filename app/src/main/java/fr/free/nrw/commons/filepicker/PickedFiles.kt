package fr.free.nrw.commons.filepicker

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import fr.free.nrw.commons.filepicker.Constants.Companion.DEFAULT_FOLDER_NAME
import fr.free.nrw.commons.upload.FileUtils
import fr.free.nrw.commons.utils.RandomAccessFileExifWriter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * PickedFiles.
 * Process the upload items.
 */
object PickedFiles : Constants {
    private const val COPY_BUFFER_SIZE_BYTES = 1024
    private const val HEIC_JPEG_QUALITY = 95

    /**
     * tempImageDirectory
     * @return directory for the copies of pictures to upload, where exif changes are made.
     * It is not in the cache folder, because Android deletes cache files when storage is low,
     * and these copies are needed until the upload is done.
     */
    @JvmStatic
    fun tempImageDirectory(context: Context): File {
        val privateTempDir = File(context.noBackupFilesDir, DEFAULT_FOLDER_NAME)
        if (!privateTempDir.exists()) privateTempDir.mkdirs()
        return privateTempDir
    }

    /**
     * writeToFile
     * Writes inputStream data to the destination file.
     */
    @JvmStatic
    @Throws(IOException::class)
    internal fun writeToFile(
        inputStream: InputStream,
        file: File,
    ): String {
        val digest = MessageDigest.getInstance("SHA-1")
        inputStream.use { input ->
            FileOutputStream(file).use { output ->
                val buffer = ByteArray(COPY_BUFFER_SIZE_BYTES)
                var length: Int
                while (input.read(buffer).also { length = it } > 0) {
                    output.write(buffer, 0, length)
                    digest.update(buffer, 0, length)
                }
            }
        }
        return FileUtils.formatSha1(digest.digest())
    }

    /**
     * singleFileList
     * Converts a single uploadableFile to list of uploadableFile.
     */
    @JvmStatic
    fun singleFileList(file: UploadableFile): List<UploadableFile> = listOf(file)

    /**
     * Prepares a shared phone video (MP4) to be converted to WebM. Nothing is copied: the video
     * is read straight from [videoUri], and the WebM is written next to the other upload copies,
     * so the same cleanup removes it.
     */
    @JvmStatic
    fun videoToConvert(
        context: Context,
        videoUri: Uri,
    ): UploadableFile =
        UploadableFile(videoUri, File(tempImageDirectory(context), "${UUID.randomUUID()}.webm")).apply {
            convertsFromVideo = true
        }

    /**
     * pickedExistingPicture
     * Convert the image into uploadable file.
     */
    @Throws(IOException::class, SecurityException::class)
    @JvmStatic
    fun pickedExistingPicture(
        context: Context,
        photoUri: Uri,
    ): UploadableFile {
        val directory = tempImageDirectory(context)
        val ext = getMimeType(context, photoUri)
        val isHeic = ext.equals("heic", true) || ext.equals("heif", true)
        val photoFile = File(directory, "${UUID.randomUUID()}.${if (isHeic) "jpg" else ext}")

        if (isHeic && Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw IOException("HEIC not supported on this Android version")
        }

        // Hash exactly the bytes we copy. The provider may replace or delete the URI before submission.
        val source = if (isHeic) File.createTempFile("original", ".heic", context.cacheDir) else photoFile
        try {
            val stream =
                context.contentResolver.openInputStream(photoUri) ?: throw IOException("Cannot open selected file")
            val sourceSha1 = writeToFile(stream, source)
            if (isHeic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val exif = ExifInterface(source)
                HeicApi28.transcodeToJpeg(source, photoFile)
                copyExif(exif, photoFile)
            }
            return UploadableFile(photoUri, photoFile, sourceSha1).apply {
                hasUnsupportedFormat = isHeic
            }
        } finally {
            if (isHeic) source.delete()
        }
    }

    private fun copyExif(
        src: ExifInterface,
        dstFile: File,
    ) {
        RandomAccessFileExifWriter.copyExif(src, dstFile)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private object HeicApi28 {
        fun transcodeToJpeg(
            source: File,
            outFile: File,
        ) {
            val src = android.graphics.ImageDecoder.createSource(source)
            val bmp = android.graphics.ImageDecoder.decodeBitmap(src)
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, HEIC_JPEG_QUALITY, it) }
        }
    }

    /**
     * getCameraPictureLocation
     */
    @Throws(IOException::class)
    @JvmStatic
    fun getCameraPicturesLocation(context: Context): File {
        val dir = tempImageDirectory(context)
        return File.createTempFile(UUID.randomUUID().toString(), ".jpg", dir)
    }

    /**
     * To find out the extension of the required object in a given uri
     */
    @JvmStatic
    private fun getMimeType(
        context: Context,
        uri: Uri,
    ): String {
        return if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            context.contentResolver
                .getType(uri)
                ?.let { MimeTypeMapWrapper.getExtensionFromMimeType(it) }
        } else {
            MimeTypeMap.getFileExtensionFromUrl(
                Uri.fromFile(uri.path?.let { File(it) }).toString(),
            )
        } ?: "jpg" // Default to jpg if unable to determine type
    }

    /**
     * GetUriToFile
     * @param file get uri of file
     * @return uri of requested file.
     */
    @JvmStatic
    fun getUriToFile(
        context: Context,
        file: File,
    ): Uri {
        val packageName = context.applicationContext.packageName
        val authority = "$packageName.provider"
        return FileProvider.getUriForFile(context, authority, file)
    }
}
