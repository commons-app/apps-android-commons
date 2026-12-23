package fr.free.nrw.commons.upload.conversion

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.R
import java.util.UUID

private const val PERCENT = 100

/**
 * The notification of a video conversion: its progress and a Cancel button that cancels the work.
 *
 * @param workId gives the id of the conversion work, for the Cancel button
 */
internal class ConversionNotification(
    private val context: Context,
    private val notificationId: Int,
    private val workId: () -> UUID,
) {
    /** The notification of a conversion that is [percent] done. */
    fun build(percent: Int): Notification =
        NotificationCompat
            .Builder(context, CommonsApplication.NOTIFICATION_CHANNEL_ID_UPLOADS)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(context.getString(R.string.conversion_in_progress))
            .setProgress(PERCENT, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                0,
                context.getString(R.string.cancel),
                WorkManager.getInstance(context).createCancelPendingIntent(workId()),
            ).build()

    /**
     * Runs the conversion as a foreground service of type media processing (Android 15+), made
     * for converting media, or data sync before that, as uploads do.
     */
    fun foregroundInfo(percent: Int): ForegroundInfo =
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                ForegroundInfo(
                    notificationId,
                    build(percent),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
                )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ForegroundInfo(
                    notificationId,
                    build(percent),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            else -> ForegroundInfo(notificationId, build(percent))
        }
}
