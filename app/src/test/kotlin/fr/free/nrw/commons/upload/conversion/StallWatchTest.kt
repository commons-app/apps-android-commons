package fr.free.nrw.commons.upload.conversion

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class StallWatchTest {
    private var nowMs = 1_000L
    private val watch = StallWatch(limitMs = 100, now = { nowMs })

    @Test
    fun isNotStalledBeforeTheLimit() {
        nowMs += 99

        assertFalse(watch.isStalled())
    }

    @Test
    fun isStalledOnceNothingMovedForTheLimit() {
        nowMs += 100

        assertTrue(watch.isStalled())
    }

    @Test
    fun movingStartsTheWaitAgain() {
        nowMs += 90
        watch.moved()
        nowMs += 90

        assertFalse(watch.isStalled())
    }

    @Test
    fun extraTimeIsAddedToTheLimit() {
        nowMs += 120

        assertTrue(watch.isStalled())
        assertFalse(watch.isStalled(extraMs = 50))
    }

    @Test
    fun workThatKeepsMovingFinishesWithoutBeingUnblocked() {
        val realWatch = StallWatch(limitMs = 200, now = ::realTimeMs)
        val unblocks = AtomicInteger()

        runBlocking {
            runWatched(realWatch, unblock = { unblocks.incrementAndGet() }, graceMs = 0, checkEveryMs = 5) {
                repeat(20) {
                    realWatch.moved()
                    Thread.sleep(5)
                }
            }
        }

        assertEquals(0, unblocks.get())
    }

    @Test
    fun workStuckInACallThatNeverReturnsIsUnblockedAndFailsAsStalled() {
        // Like a frame waiting forever for room in the video encoder: only stopping the encoder
        // from another thread makes the wait end, with an error
        val realWatch = StallWatch(limitMs = 50, now = ::realTimeMs)
        val stuck = CountDownLatch(1)
        var error: Throwable? = null

        runBlocking {
            try {
                runWatched(realWatch, unblock = { stuck.countDown() }, graceMs = 0, checkEveryMs = 5) {
                    val ended = stuck.await(10, TimeUnit.SECONDS)
                    throw IllegalStateException(if (ended) "encoder stopped" else "never unblocked")
                }
            } catch (e: ConversionStalledException) {
                error = e
            }
        }

        assertTrue(error is ConversionStalledException)
        // The stuck call ended because it was unblocked, not because the test gave up waiting
        assertTrue(messages(error).contains("encoder stopped"))
    }

    @Test
    fun otherErrorsArePassedOnUnchanged() {
        val failure = IOException("bad file")
        var error: Throwable? = null

        runBlocking {
            try {
                runWatched(StallWatch(limitMs = 10_000, now = ::realTimeMs), unblock = {}) { throw failure }
            } catch (e: IOException) {
                error = e
            }
        }

        // Coroutines may pass on a copy of the error, so compare what it says
        assertTrue(error is IOException)
        assertFalse(error is ConversionStalledException)
        assertEquals("bad file", error?.message)
    }

    // Unit tests have no phone, so Android's clock always says 0: use the computer's clock
    private fun realTimeMs(): Long = System.nanoTime() / 1_000_000

    // The messages of the error and of everything that caused it
    private fun messages(error: Throwable?): List<String?> =
        generateSequence(error) { it.cause }
            .map { it.message }
            .toList()
}
