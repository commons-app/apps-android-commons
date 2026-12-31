package fr.free.nrw.commons.upload

import android.content.Context
import com.nhaarman.mockitokotlin2.whenever
import depictedItem
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import media
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import java.io.IOException

class UploadModelUnitTest {
    private lateinit var uploadModel: UploadModel

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        val licenseDependencies =
            UploadModelLicenseDependencies(
                listOf(),
                mock(JsonKvStore::class.java),
                mapOf(),
            )
        val serviceDependencies =
            UploadModelServiceDependencies(
                mock(Context::class.java),
                mock(SessionManager::class.java),
                mock(FileProcessor::class.java),
                mock(ImageProcessingService::class.java),
            )
        uploadModel = UploadModel(licenseDependencies, serviceDependencies)
    }

    @Test
    fun redactionFailureEmitsErrorWithoutAddingUploadItem() {
        val file = mock(UploadableFile::class.java)
        whenever(file.getFilePath()).thenReturn("photo.png")
        val failure = IOException("EXIF redaction failed")
        whenever(uploadModel.fileProcessor.processFileCoordinates(null, "photo.png", null))
            .thenAnswer { throw failure }

        uploadModel
            .preProcessImage(file, null, null, null)
            .test()
            .assertError(failure)
            .assertNoValues()

        assertEquals(0, uploadModel.items.size)
    }

    @Ignore
    @Test
    fun `Test onDepictItemClicked when DepictedItem is selected`() {
        uploadModel.onDepictItemClicked(
            DepictedItem(
                "Test",
                "Test",
                "test",
                listOf(),
                listOf(),
                true,
                "depictionId",
            ),
            media(filename = "File:Example.jpg"),
        )
    }

    @Ignore
    @Test
    fun `Test onDepictItemClicked when DepictedItem is not selected`() {
        uploadModel.onDepictItemClicked(
            DepictedItem(
                "Test",
                "Test",
                "test",
                listOf(),
                listOf(),
                false,
                "depictionId",
            ),
            media(filename = "File:Example.jpg"),
        )
    }

    @Ignore
    @Test
    fun `Test onDepictItemClicked when DepictedItem is not selected and not included in media`() {
        uploadModel.onDepictItemClicked(
            DepictedItem(
                "Test",
                "Test",
                "test",
                listOf(),
                listOf(),
                false,
                "id",
            ),
            media(filename = "File:Example.jpg"),
        )
    }

    @Ignore
    @Test
    fun `Test onDepictItemClicked when media is null and DepictedItem is not selected`() {
        uploadModel.onDepictItemClicked(
            DepictedItem(
                "Test",
                "Test",
                "test",
                listOf(),
                listOf(),
                false,
                "id",
            ),
            null,
        )
    }

    @Ignore
    @Test
    fun `Test onDepictItemClicked when media is not null and DepictedItem is selected`() {
        uploadModel.onDepictItemClicked(
            DepictedItem(
                "Test",
                "Test",
                "test",
                listOf(),
                listOf(),
                true,
                "id",
            ),
            media(filename = "File:Example.jpg"),
        )
    }

    @Ignore
    @Test
    fun `Test onDepictItemClicked when media is null and DepictedItem is selected`() {
        uploadModel.onDepictItemClicked(
            DepictedItem(
                "Test",
                "Test",
                "test",
                listOf(),
                listOf(),
                true,
                "id",
            ),
            null,
        )
    }

    @Ignore
    @Test
    fun testGetSelectedExistingDepictions() {
        uploadModel.selectedExistingDepictions
    }

    @Ignore
    @Test
    fun testSetSelectedExistingDepictions() {
        uploadModel.selectedExistingDepictions = mutableListOf("")
    }

    @Test
    fun `location of creation is empty by default and cleared by cleanUp`() {
        assertNull(uploadModel.selectedLocationOfCreation)

        uploadModel.selectedLocationOfCreation = depictedItem(id = "Q12439")
        assertEquals("Q12439", uploadModel.selectedLocationOfCreation?.id)

        uploadModel.cleanUp()
        assertNull(uploadModel.selectedLocationOfCreation)
    }

    @Test
    fun `onDepictItemClicked does not add duplicate DepictedItem when selected repeatedly`() {
        val first = DepictedItem("Flower", "desc", null, emptyList(), emptyList(), true, "Q506")
        val second = DepictedItem("Flower", "desc", null, emptyList(), emptyList(), true, "Q506")

        uploadModel.onDepictItemClicked(first, null)
        uploadModel.onDepictItemClicked(second, null)

        org.junit.Assert.assertEquals(1, uploadModel.selectedDepictions.size)
        org.junit.Assert.assertEquals("Q506", uploadModel.selectedDepictions.first().id)
    }

    @Test
    fun `onDepictItemClicked removes DepictedItem by id even when name differs`() {
        val selected = DepictedItem("Flower", "desc", null, emptyList(), emptyList(), true, "Q506")
        val deselected = DepictedItem("Blume", "desc", null, emptyList(), emptyList(), false, "Q506")

        uploadModel.onDepictItemClicked(selected, null)
        uploadModel.onDepictItemClicked(deselected, null)

        org.junit.Assert.assertTrue(uploadModel.selectedDepictions.isEmpty())
    }

    @Test
    fun `onDepictItemClicked does not duplicate existing or new depictions for media`() {
        val mediaWithDepiction =
            media(filename = "File:Example.jpg").apply {
                depictionIds = listOf("Q100")
            }
        uploadModel.selectedExistingDepictions = mutableListOf("Q100")

        val existingItem = DepictedItem("Existing", "desc", null, emptyList(), emptyList(), true, "Q100")
        val newItem = DepictedItem("New", "desc", null, emptyList(), emptyList(), true, "Q200")

        uploadModel.onDepictItemClicked(existingItem, mediaWithDepiction)
        uploadModel.onDepictItemClicked(newItem, mediaWithDepiction)
        uploadModel.onDepictItemClicked(newItem, mediaWithDepiction)

        org.junit.Assert.assertEquals(listOf("Q100"), uploadModel.selectedExistingDepictions)
        org.junit.Assert.assertEquals(listOf("Q200"), uploadModel.selectedDepictions.map { it.id })
    }

    @Test
    fun `selecting an existing media depiction adds it to selectedExistingDepictions once`() {
        val mediaWithDepiction = media(filename = "File:Example.jpg", depictionIds = listOf("Q100"))
        val existingItem =
            DepictedItem("Existing", "desc", null, emptyList(), emptyList(), true, "Q100")

        uploadModel.onDepictItemClicked(existingItem, mediaWithDepiction)
        uploadModel.onDepictItemClicked(existingItem, mediaWithDepiction)

        org.junit.Assert.assertEquals(listOf("Q100"), uploadModel.selectedExistingDepictions)
        org.junit.Assert.assertTrue(uploadModel.selectedDepictions.isEmpty())
    }

    @Test
    fun `deselecting an existing media depiction removes it from selectedExistingDepictions`() {
        val mediaWithDepiction = media(filename = "File:Example.jpg", depictionIds = listOf("Q100"))
        uploadModel.selectedExistingDepictions = mutableListOf("Q100")
        val existingItem =
            DepictedItem("Existing", "desc", null, emptyList(), emptyList(), false, "Q100")

        uploadModel.onDepictItemClicked(existingItem, mediaWithDepiction)

        org.junit.Assert.assertTrue(uploadModel.selectedExistingDepictions.isEmpty())
    }

    @Test
    fun `deselecting a new media depiction removes it from selectedDepictions`() {
        val mediaWithoutDepiction = media(filename = "File:Example.jpg", depictionIds = emptyList())
        val newItem = DepictedItem("New", "desc", null, emptyList(), emptyList(), true, "Q200")
        uploadModel.onDepictItemClicked(newItem, mediaWithoutDepiction)

        val deselected =
            DepictedItem("New", "desc", null, emptyList(), emptyList(), false, "Q200")
        uploadModel.onDepictItemClicked(deselected, mediaWithoutDepiction)

        org.junit.Assert.assertTrue(uploadModel.selectedDepictions.isEmpty())
        org.junit.Assert.assertTrue(uploadModel.selectedExistingDepictions.isEmpty())
    }

    @Test
    fun `selecting a new media depiction does not duplicate it in selectedDepictions`() {
        val mediaWithoutDepiction = media(filename = "File:Example.jpg", depictionIds = emptyList())
        val newItem = DepictedItem("New", "desc", null, emptyList(), emptyList(), true, "Q200")

        uploadModel.onDepictItemClicked(newItem, mediaWithoutDepiction)
        uploadModel.onDepictItemClicked(newItem, mediaWithoutDepiction)

        org.junit.Assert.assertEquals(1, uploadModel.selectedDepictions.size)
        org.junit.Assert.assertEquals("Q200", uploadModel.selectedDepictions.first().id)
    }
}
