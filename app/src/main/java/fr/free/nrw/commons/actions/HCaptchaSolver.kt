package fr.free.nrw.commons.actions

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.fragment.app.FragmentActivity
import com.hcaptcha.sdk.HCaptcha
import com.hcaptcha.sdk.HCaptchaConfig
import com.hcaptcha.sdk.HCaptchaTheme
import timber.log.Timber
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shows hCaptcha over the screen the user is on, through Wikimedia's hCaptcha hosts,
 * the same way the Wikipedia app does.
 */
@Singleton
class HCaptchaSolver
    @Inject
    constructor() :
    CaptchaSolver,
        Application.ActivityLifecycleCallbacks {
        // Only touched on the main thread
        private var resumedActivity: WeakReference<FragmentActivity>? = null
        private val waitingForScreen = mutableListOf<(FragmentActivity) -> Unit>()

        private val mainHandler = Handler(Looper.getMainLooper())

        override fun solve(siteKey: String): String? {
            // Waiting on the main thread would freeze the screen the CAPTCHA has to be shown on
            if (Looper.myLooper() == Looper.getMainLooper()) {
                return null
            }
            val token = AtomicReference<String?>()
            val done = CountDownLatch(1)
            // Main thread only, like the fields
            var shown: HCaptcha? = null
            val show: (FragmentActivity) -> Unit = { activity ->
                val hCaptcha = HCaptcha.getClient(activity).setup(config(activity, siteKey))
                hCaptcha
                    .addOnSuccessListener {
                        token.set(it.tokenResult)
                        done.countDown()
                    }.addOnFailureListener {
                        Timber.w("hCaptcha closed or failed: %s (%d)", it.message, it.statusCode)
                        done.countDown()
                    }
                hCaptcha.verifyWithHCaptcha()
                shown = hCaptcha
            }
            mainHandler.post {
                // Edit screens often close right after submitting, then it shows on the next one
                val activity = resumedActivity?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
                if (activity != null) show(activity) else waitingForScreen.add(show)
            }
            try {
                if (!done.await(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                    Timber.e("hCaptcha was not solved in time")
                }
            } catch (e: InterruptedException) {
                // The edit was cancelled, e.g. its screen was closed
                Thread.currentThread().interrupt()
            }
            if (done.count > 0) {
                // Nobody waits for this CAPTCHA anymore, so don't leave it on screen or queued
                mainHandler.post {
                    waitingForScreen.remove(show)
                    shown?.reset()
                }
            }
            return token.get()
        }

        private fun config(
            activity: Activity,
            siteKey: String,
        ): HCaptchaConfig {
            val nightMode = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return HCaptchaConfig
                .builder()
                .siteKey(siteKey)
                .theme(if (nightMode == Configuration.UI_MODE_NIGHT_YES) HCaptchaTheme.DARK else HCaptchaTheme.LIGHT)
                .host("meta.wikimedia.org")
                .jsSrc("https://assets-hcaptcha.wikimedia.org/1/api.js")
                .endpoint("https://hcaptcha.wikimedia.org")
                .assethost("https://assets-hcaptcha.wikimedia.org")
                .imghost("https://imgs-hcaptcha.wikimedia.org")
                .reportapi("https://report-hcaptcha.wikimedia.org")
                .sentry(false)
                .loading(false)
                .build()
        }

        override fun onActivityResumed(activity: Activity) {
            if (activity !is FragmentActivity) {
                return
            }
            resumedActivity = WeakReference(activity)
            waitingForScreen.toList().forEach { show ->
                waitingForScreen.remove(show)
                show(activity)
            }
        }

        override fun onActivityPaused(activity: Activity) {
            if (resumedActivity?.get() === activity) {
                resumedActivity = null
            }
        }

        override fun onActivityCreated(
            activity: Activity,
            savedInstanceState: Bundle?,
        ) = Unit

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(
            activity: Activity,
            outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit

        private companion object {
            const val TIMEOUT_MINUTES = 5L
        }
    }
