package fr.free.nrw.commons.upload

import android.net.Uri
import android.os.Parcel
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.filepicker.PickedFiles
import fr.free.nrw.commons.filepicker.UploadableFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UploadSourceChecksumTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun replacingOriginalDoesNotMarkReplacementAsUploaded() {
        checkSource { it.writeText("replacement") }
    }

    @Test
    fun deletingOriginalDoesNotPreventSubmission() {
        checkSource { assertTrue(it.delete()) }
    }

    private fun checkSource(changeSource: (File) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        val model =
            UploadModel(
                UploadModelLicenseDependencies(emptyList(), mock(), emptyMap()),
                UploadModelServiceDependencies(context, mock(), mock(), mock()),
            )
        val original = folder.newFile("source.jpg").apply { writeText("original") }
        val expected = FileUtils.getSHA1(original.inputStream())
        val picked = PickedFiles.pickedExistingPicture(context, Uri.fromFile(original))
        try {
            val parcel = Parcel.obtain()
            val restored =
                try {
                    picked.writeToParcel(parcel, 0)
                    parcel.setDataPosition(0)
                    UploadableFile.CREATOR.createFromParcel(parcel)
                } finally {
                    parcel.recycle()
                }
            whenever(model.fileProcessor.processFileCoordinates(null, restored.file.path, null))
                .thenReturn(mock())
            val item = model.preProcessImage(restored, null, null, null).blockingFirst()
            item.uploadMediaDetails[0] = UploadMediaDetail(languageCode = "en", captionText = "Original")
            // Editing changes the prepared file independently of the provider's original.
            restored.file.writeText("edited")
            changeSource(original)

            val contribution = model.buildContributions().blockingFirst()

            assertEquals(expected, contribution.imageSHA1)
            assertEquals("edited", contribution.localUriPath?.readText())
        } finally {
            picked.file.delete()
        }
    }
}
