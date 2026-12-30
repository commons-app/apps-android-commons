package fr.free.nrw.commons.upload.worker

import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Saved as the reason of a failed upload when the phone could not reach the server, for example
 * with no internet, so the user gets a clear message instead of the text of the exception.
 */
internal const val NO_CONNECTION = "no-connection"

/**
 * Returns true when this error, or one that caused it, means the phone could not reach the server:
 * the server name could not be looked up, the connection failed or dropped, or it took too long.
 */
internal fun Throwable.isConnectionProblem(): Boolean =
    generateSequence(this) { it.cause }.any {
        it is UnknownHostException || it is SocketException || it is SocketTimeoutException
    }

/**
 * Returns the reason to save for a failed upload: [NO_CONNECTION], or the message of the error.
 */
internal fun Throwable.failureReason(): String? = if (isConnectionProblem()) NO_CONNECTION else message
