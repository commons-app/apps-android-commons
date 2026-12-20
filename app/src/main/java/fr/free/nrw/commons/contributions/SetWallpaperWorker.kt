/**
 * Suppressed TooGenericExceptionCaught because WallpaperManager.setBitmap can fail with
 * IOException or with runtime exceptions such as SecurityException. These failures must be
 * reported through a notification instead of escaping the image-loading callback.
 */
@file:Suppress("TooGenericExceptionCaught")

package fr.free.nrw.commons.contributions

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import fr.free.nrw.commons.R
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import timber.log.Timber
import kotlin.coroutines.cancellation.CancellationException

class SetWallpaperWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    internal var loadImage: suspend (ImageRequest) -> ImageResult = {
        SingletonImageLoader.get(applicationContext).execute(it)
    }

    internal var applyWallpaper: (Bitmap) -> Unit = {
        WallpaperManager.getInstance(applicationContext).setBitmap(it)
    }

    override suspend fun doWork(): Result {
        val context = applicationContext
        createNotificationChannel(context)
        showProgressNotification(context)

        val imageUrl = inputData.getString("imageUrl")
        if (imageUrl.isNullOrBlank()) {
            showNotification(context, "Setting Wallpaper Failed", "Failed to download image.")
            return Result.failure()
        }

        return try {
            val request =
                ImageRequest
                    .Builder(context)
                    .data(imageUrl)
                    .allowHardware(false)
                    .build()
            val result = loadImage(request)
            currentCoroutineContext().ensureActive()
            if (isStopped) {
                throw CancellationException("Setting wallpaper work was cancelled")
            }
            if (result is SuccessResult) {
                val bitmap = result.image.toBitmap()
                currentCoroutineContext().ensureActive()
                if (setWallpaper(context, bitmap)) {
                    Result.success()
                } else {
                    Result.failure()
                }
            } else {
                Timber.d("Error getting bitmap from image url %s", imageUrl)
                showNotification(context, "Setting Wallpaper Failed", "Failed to download image.")
                Result.failure()
            }
        } catch (e: CancellationException) {
            Timber.d("Setting wallpaper work cancelled")
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
            throw e
        } catch (e: OutOfMemoryError) {
            Timber.e(e, "Out of memory while setting wallpaper")
            showNotification(context, "Setting Wallpaper Failed", "Failed to download image.")
            Result.failure()
        } catch (e: Exception) {
            Timber.e(e, "Error getting bitmap from image url %s", imageUrl)
            showNotification(context, "Setting Wallpaper Failed", "Failed to download image.")
            Result.failure()
        }
    }

    private fun setWallpaper(
        context: Context,
        bitmap: Bitmap,
    ): Boolean =
        try {
            applyWallpaper(bitmap)
            if (isStopped) {
                throw CancellationException("Setting wallpaper work was cancelled")
            }
            showNotification(context, "Wallpaper Set", "Wallpaper has been updated successfully.")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            Timber.e(e, "Out of memory setting wallpaper")
            showNotification(context, "Setting Wallpaper Failed", " " + e.localizedMessage)
            false
        } catch (e: Exception) {
            Timber.e(e, "Error setting wallpaper")
            showNotification(context, "Setting Wallpaper Failed", " " + e.localizedMessage)
            false
        }

    private fun showProgressNotification(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder =
            NotificationCompat
                .Builder(context, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.commons_logo)
                .setContentTitle("Setting Wallpaper")
                .setContentText("Please wait...")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(true)
                .setProgress(0, 0, true)
        notificationManager.notify(NOTIFICATION_ID, builder.build())
    }

    private fun showNotification(
        context: Context,
        title: String,
        content: String,
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder =
            NotificationCompat
                .Builder(context, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.commons_logo)
                .setContentTitle(title)
                .setContentText(content)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(false)
        notificationManager.notify(NOTIFICATION_ID, builder.build())
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name: CharSequence = "Wallpaper Setting"
            val description = "Notifications for wallpaper setting progress"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(NOTIFICATION_CHANNEL_ID, name, importance)
            channel.description = description
            val notificationManager =
                context.getSystemService(
                    NotificationManager::class.java,
                )
            notificationManager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "set_wallpaper_channel"
        private const val NOTIFICATION_ID = 1
    }
}
