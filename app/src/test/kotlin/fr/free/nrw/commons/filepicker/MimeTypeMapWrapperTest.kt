package fr.free.nrw.commons.filepicker

import org.junit.Assert.assertEquals
import org.junit.Test

class MimeTypeMapWrapperTest {
    @Test
    fun audioFilesGetAnExtensionCommonsAccepts() {
        assertEquals("ogg", MimeTypeMapWrapper.getExtensionFromMimeType("audio/ogg"))
        // Android would give "ogx" here
        assertEquals("ogg", MimeTypeMapWrapper.getExtensionFromMimeType("application/ogg"))
        assertEquals("flac", MimeTypeMapWrapper.getExtensionFromMimeType("audio/flac"))
        assertEquals("flac", MimeTypeMapWrapper.getExtensionFromMimeType("application/x-flac"))
        assertEquals("wav", MimeTypeMapWrapper.getExtensionFromMimeType("audio/x-wav"))
        assertEquals("wav", MimeTypeMapWrapper.getExtensionFromMimeType("audio/wav"))
        assertEquals("mid", MimeTypeMapWrapper.getExtensionFromMimeType("audio/midi"))
    }

    @Test
    fun videoFilesGetAnExtensionCommonsAccepts() {
        assertEquals("ogv", MimeTypeMapWrapper.getExtensionFromMimeType("video/ogg"))
        assertEquals("webm", MimeTypeMapWrapper.getExtensionFromMimeType("video/webm"))
        assertEquals("mpg", MimeTypeMapWrapper.getExtensionFromMimeType("video/mpeg"))
    }
}
