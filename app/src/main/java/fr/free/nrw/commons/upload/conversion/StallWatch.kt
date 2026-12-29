package fr.free.nrw.commons.upload.conversion

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

/** How long a conversion may go without moving before it is stopped. */
internal const val STALL_LIMIT_MS = 120_000L

// How long after that the guard steps in, if the conversion did not stop by itself
private const val UNBLOCK_GRACE_MS = 15_000L
private const val STALL_CHECK_MS = 5_000L

/** Thrown when a conversion stopped moving, so that it fails instead of hanging. */
class ConversionStalledException(
    cause: Throwable? = null,
) : IOException("The conversion stopped moving", cause)

/**
 * Notices when a conversion stops moving. Only time when the phone is awake counts, so a phone
 * that goes to sleep is not taken for a stalled conversion.
 */
internal class StallWatch(
    private val limitMs: Long = STALL_LIMIT_MS,
    private val now: () -> Long = SystemClock::uptimeMillis,
) {
    @Volatile
    private var lastMoveMs = now()

    /** Call each time the conversion moves on. */
    fun moved() {
        lastMoveMs = now()
    }

    /** Whether the conversion has not moved for the limit, plus [extraMs]. */
    fun isStalled(extraMs: Long = 0): Boolean = now() - lastMoveMs >= limitMs + extraMs
}

/**
 * Runs [work], which must call [StallWatch.moved] as it goes and stop by itself once
 * [StallWatch.isStalled]. If it is still running a while after that, it is stuck in a call that
 * never returns, so [unblock] is called from another thread to make that call fail, and this
 * throws [ConversionStalledException].
 */
internal suspend fun runWatched(
    watch: StallWatch,
    unblock: () -> Unit,
    graceMs: Long = UNBLOCK_GRACE_MS,
    checkEveryMs: Long = STALL_CHECK_MS,
    work: CoroutineScope.() -> Unit,
) = coroutineScope {
    val unblocked = AtomicBoolean(false)
    val guard =
        launch(Dispatchers.Default) {
            while (!watch.isStalled(graceMs)) {
                delay(checkEveryMs)
            }
            unblocked.set(true)
            unblock()
        }
    try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ConversionStalledException) {
        throw e
    } catch (
        @Suppress("TooGenericExceptionCaught") e: Exception,
    ) {
        // Once unblocked, any error is the stuck call failing
        throw if (unblocked.get()) ConversionStalledException(e) else e
    } finally {
        guard.cancel()
    }
}
