package fr.free.nrw.commons.upload.worker

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * When an upload is said to be waiting for the internet: no data has moved for a while.
 */
class UploadStallWatcherTest {
    private var now = 0L
    private val changes = mutableListOf<Boolean>()
    private val watcher = UploadStallWatcher(now = { now }) { waiting -> changes += waiting }

    @Test
    fun saysWaitingWhenNoDataMovedFor30Seconds() {
        now = 29_000
        watcher.check()
        assertEquals(emptyList<Boolean>(), changes)

        now = 30_000
        watcher.check()
        assertEquals(listOf(true), changes)
    }

    @Test
    fun saysWaitingOnlyOnceWhileStillStalled() {
        now = 30_000
        watcher.check()
        now = 60_000
        watcher.check()

        assertEquals(listOf(true), changes)
    }

    @Test
    fun saysUploadingAgainWhenDataMoves() {
        now = 30_000
        watcher.check()

        now = 31_000
        watcher.dataMoved()

        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun dataMovingKeepsTheUploadFromWaiting() {
        now = 20_000
        watcher.dataMoved()
        now = 45_000
        watcher.check()
        // Data moved only once while uploading normally, so nothing changed
        watcher.dataMoved()

        assertEquals(emptyList<Boolean>(), changes)
    }
}
