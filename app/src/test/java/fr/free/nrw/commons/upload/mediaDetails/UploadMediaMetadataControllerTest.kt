package fr.free.nrw.commons.upload.mediaDetails

import fr.free.nrw.commons.upload.UploadMediaDetail
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadMediaMetadataControllerTest {
    @Test
    fun `restored caption is kept over recreated upload item`() {
        val restored = listOf(UploadMediaDetail("en", "description", "caption"))

        assertTrue(shouldKeepRestoredDetails(true, restored))
    }

    @Test
    fun `restored description without caption is kept`() {
        val restored = listOf(UploadMediaDetail("en", "description", ""))

        assertTrue(shouldKeepRestoredDetails(true, restored))
    }

    @Test
    fun `blank restored details do not block presenter details`() {
        val restored = listOf(UploadMediaDetail("en", "", ""))

        assertFalse(shouldKeepRestoredDetails(true, restored))
    }

    @Test
    fun `details are not kept when nothing was restored`() {
        val current = listOf(UploadMediaDetail("en", "description", "caption"))

        assertFalse(shouldKeepRestoredDetails(false, current))
    }
}
