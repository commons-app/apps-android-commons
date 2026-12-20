package fr.free.nrw.commons.upload

import android.net.Uri
import android.webkit.URLUtil
import android.widget.ImageView
import coil3.Extras
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.dispose
import coil3.getExtra
import coil3.intercept.Interceptor
import coil3.load
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.error
import coil3.request.fallback
import coil3.request.placeholder
import coil3.size.Dimension
import coil3.size.Size
import kotlinx.coroutines.ensureActive
import timber.log.Timber
import java.io.File
import kotlin.coroutines.coroutineContext

internal fun ImageView.loadUploadItemImage(
    imageSource: String?,
    placeholderResId: Int,
    imageLoader: ImageLoader = SingletonImageLoader.get(context),
) {
    val data = resolveUploadItemImageData(imageSource)
    try {
        load(data, imageLoader) {
            placeholder(placeholderResId)
            error(placeholderResId)
            fallback(placeholderResId)
            extras[uploadItemOomRetryKey] = true
            listener(
                onError = { _, result ->
                    Timber.e(result.throwable, "Unable to load upload item image: %s", imageSource)
                },
            )
        }
    } catch (error: IllegalArgumentException) {
        Timber.e(error, "Unable to start upload item image load: %s", imageSource)
        dispose()
        setImageResource(placeholderResId)
    }
}

internal fun resolveUploadItemImageData(imageSource: String?): Any? =
    imageSource
        ?.takeUnless { it.isBlank() }
        ?.let {
            val uri = Uri.parse(it)
            when {
                URLUtil.isHttpUrl(it) || URLUtil.isHttpsUrl(it) -> it
                !uri.scheme.isNullOrBlank() -> uri
                else -> File(it)
            }
        }

/**
 * Retry within the original request so Coil retains its view lifecycle and cancellation guarantees.
 */
internal object UploadItemOomRetryInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val result = chain.proceed()
        if (!chain.request.getExtra(uploadItemOomRetryKey) ||
            result !is ErrorResult ||
            !isOutOfMemory(result.throwable)
        ) {
            return result
        }

        coroutineContext.ensureActive()
        return chain.withSize(calculateUploadItemFallbackSize(chain.size)).proceed()
    }
}

internal fun calculateUploadItemFallbackSize(size: Size): Size =
    Size(
        fallbackDimension(size.width),
        fallbackDimension(size.height),
    )

private fun fallbackDimension(dimension: Dimension): Int =
    when (dimension) {
        is Dimension.Pixels -> (dimension.px / 2).coerceIn(1, MAX_RETRY_IMAGE_SIZE_PX)
        Dimension.Undefined -> MAX_RETRY_IMAGE_SIZE_PX
    }

private fun isOutOfMemory(error: Throwable?): Boolean {
    var current = error
    while (current != null) {
        if (current is OutOfMemoryError) {
            return true
        }
        val cause = current.cause
        if (cause === current) break
        current = cause
    }
    return false
}

private const val MAX_RETRY_IMAGE_SIZE_PX = 512
internal val uploadItemOomRetryKey = Extras.Key(false)
