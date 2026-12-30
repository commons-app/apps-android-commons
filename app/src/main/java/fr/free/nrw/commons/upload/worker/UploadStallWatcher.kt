package fr.free.nrw.commons.upload.worker

import android.annotation.SuppressLint
import android.os.SystemClock

/**
 * Tells when an upload is waiting for the internet: no data has moved for [STALL_AFTER_MILLIS].
 *
 * A connection that stops sends no progress at all, and the upload only fails when the network
 * timeout runs out, about 2 minutes later. Until then the upload looks frozen, so the user is
 * told that it is waiting instead.
 *
 * @param now the current time, in milliseconds
 * @param onWaitingChanged called with true when the upload starts waiting, and with false when data
 * moves again
 */
internal class UploadStallWatcher(
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val onWaitingChanged: (Boolean) -> Unit,
) {
    private var lastMoved = now()
    private var waiting = false

    /** To be called each time data is sent. */
    @Synchronized
    fun dataMoved() {
        lastMoved = now()
        if (waiting) {
            waiting = false
            onWaitingChanged(false)
        }
    }

    /** To be called every few seconds while the upload runs. */
    @Synchronized
    fun check() {
        if (!waiting && now() - lastMoved >= STALL_AFTER_MILLIS) {
            waiting = true
            onWaitingChanged(true)
        }
    }

    companion object {
        /** No data for this long means the upload is waiting for the internet */
        const val STALL_AFTER_MILLIS = 30_000L

        /** How often [check] is called */
        const val CHECK_EVERY_MILLIS = 5_000L
    }
}

/**
 * Shows [text] under the title of the upload progress notification, or removes it when null.
 */
@SuppressLint("MissingPermission")
internal fun UploadNotificationHelper.showWaitingForInternet(text: String?) {
    currentNotification.setContentText(text)
    notificationManager.notify(
        UploadNotificationHelper.FOREGROUND_NOTIFICATION_ID,
        currentNotification.build(),
    )
}
