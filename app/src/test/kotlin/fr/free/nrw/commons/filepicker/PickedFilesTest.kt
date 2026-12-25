package fr.free.nrw.commons.filepicker

import org.junit.Assert.assertArrayEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream

/**
 * Unit tests for [PickedFiles].
 */
class PickedFilesTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    /**
     * Verifies that streams larger than the copy buffer size are copied completely across chunks.
     */
    @Test
    fun writeToFileCopiesMultiChunkStreamCompletely() {
        val payload = ByteArray(2500) { index -> (index and 0xFF).toByte() }
        val destination = temporaryFolder.newFile("copied.bin")

        PickedFiles.writeToFile(ByteArrayInputStream(payload), destination)

        assertArrayEquals(payload, destination.readBytes())
    }

    /**
     * Verifies that an empty input stream creates a zero-byte destination file.
     */
    @Test
    fun writeToFileWritesEmptyFileForEmptyStream() {
        val destination = temporaryFolder.newFile("empty.bin")

        PickedFiles.writeToFile(ByteArrayInputStream(ByteArray(0)), destination)

        assertArrayEquals(ByteArray(0), destination.readBytes())
    }
}
