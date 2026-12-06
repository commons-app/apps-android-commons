package fr.free.nrw.commons.upload

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UploadItemTest {
    /** An in-app edit replaces the content Uri but the picked original must stay known. */
    @Test
    fun originalContentUriSurvivesEditing() {
        val original = Uri.parse("content://media/external/images/media/1")
        val edited = Uri.parse("file:///cache/edited.jpg")
        val item = UploadItem(original, "image/jpeg", null, null, -1L, "", original, "")

        item.setContentAndMediaUri(edited)

        assertEquals(edited, item.contentUri)
        assertEquals(original, item.originalContentUri)
    }
}
