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
import java.util.concurrent.atomic.AtomicInteger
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
        /**
         * Shows a CAPTCHA on [activity]. Returns a function that hides it again.
         * Replaced in tests.
         */
        internal var opener: CaptchaOpener =
            CaptchaOpener { activity, siteKey, onSolved, onClosed ->
                openHCaptcha(activity, siteKey, onSolved, onClosed)
            }

        // Only touched on the main thread
        private var resumedActivity: WeakReference<FragmentActivity>? = null
        private val waitingForScreen = mutableListOf<PendingCaptcha>()
        private val unsolved = mutableListOf<PendingCaptcha>()

        private val mainHandler = Handler(Looper.getMainLooper())

        // Screens of the app that are on screen now, read from background threads
        private val visibleScreens = AtomicInteger()

        /**
         * Same as [solve], but gives up right away when the app is not open, so work
         * running in the background does not wait for a screen that may never come.
         */
        val whileAppIsOpen = CaptchaSolver { siteKey -> if (visibleScreens.get() > 0) solve(siteKey) else null }

        override fun solve(siteKey: String): String? {
            // Waiting on the main thread would freeze the screen the CAPTCHA has to be shown on
            if (Looper.myLooper() == Looper.getMainLooper()) {
                return null
            }
            val pending = PendingCaptcha(siteKey)
            mainHandler.post {
                unsolved.add(pending)
                showOrQueue(pending)
            }
            try {
                if (!pending.done.await(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                    Timber.e("hCaptcha was not solved in time")
                }
            } catch (e: InterruptedException) {
                // The edit was cancelled, e.g. its screen was closed
                Thread.currentThread().interrupt()
            }
            mainHandler.post {
                // Nobody waits for this CAPTCHA anymore, so don't leave it on screen or queued
                unsolved.remove(pending)
                waitingForScreen.remove(pending)
                val hide = pending.hide
                pending.forget()
                if (pending.done.count > 0) hide?.invoke()
            }
            return pending.token.get()
        }

        private fun showOrQueue(pending: PendingCaptcha) {
            // Edit screens often close right after submitting, then it shows on the next one
            val activity = resumedActivity?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
            if (activity != null) {
                show(pending, activity)
            } else if (pending !in waitingForScreen) {
                waitingForScreen.add(pending)
            }
        }

        private fun show(
            pending: PendingCaptcha,
            activity: FragmentActivity,
        ) {
            val generation = pending.startOn(activity)
            pending.hide =
                opener.open(
                    activity,
                    pending.siteKey,
                    onSolved = { token ->
                        if (generation == pending.generation) {
                            pending.token.set(token)
                            pending.done.countDown()
                        }
                    },
                    onClosed = {
                        if (generation == pending.generation) {
                            if (activity.isFinishing || activity.isDestroyed) {
                                // The screen closed before the user solved it, so show it on the next screen
                                pending.forget()
                                showOrQueue(pending)
                            } else {
                                Timber.w("hCaptcha closed without a solution")
                                pending.done.countDown()
                            }
                        }
                    },
                )
        }

        override fun onActivityResumed(activity: Activity) {
            if (activity !is FragmentActivity) {
                return
            }
            resumedActivity = WeakReference(activity)
            waitingForScreen.toList().forEach { pending ->
                waitingForScreen.remove(pending)
                show(pending, activity)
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

        override fun onActivityStarted(activity: Activity) {
            visibleScreens.incrementAndGet()
        }

        override fun onActivityStopped(activity: Activity) {
            visibleScreens.decrementAndGet()
        }

        override fun onActivitySaveInstanceState(
            activity: Activity,
            outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) {
            if (!activity.isFinishing || activity.isChangingConfigurations) return
            // A CAPTCHA still open on a screen that is going away moves to the next screen
            unsolved
                .filter { it.host === activity && it.done.count > 0 }
                .forEach { pending ->
                    pending.forget()
                    showOrQueue(pending)
                }
        }

        /** One CAPTCHA that an edit is waiting for. Main thread fields are marked as such. */
        internal class PendingCaptcha(
            val siteKey: String,
        ) {
            val token = AtomicReference<String?>()
            val done = CountDownLatch(1)

            // Main thread only. Bumped every time the CAPTCHA is shown or dropped, so
            // callbacks from an earlier showing are ignored.
            var generation = 0
            var host: FragmentActivity? = null
            var hide: (() -> Unit)? = null

            fun startOn(activity: FragmentActivity): Int {
                generation++
                host = activity
                return generation
            }

            fun forget() {
                generation++
                host = null
                hide = null
            }
        }

        private companion object {
            const val TIMEOUT_MINUTES = 5L
        }
    }

private fun openHCaptcha(
    activity: FragmentActivity,
    siteKey: String,
    onSolved: (String?) -> Unit,
    onClosed: () -> Unit,
): () -> Unit {
    val hCaptcha = HCaptcha.getClient(activity).setup(config(activity, siteKey))
    hCaptcha
        .addOnSuccessListener { onSolved(it.tokenResult) }
        .addOnFailureListener {
            Timber.w("hCaptcha closed or failed: %s (%d)", it.message, it.statusCode)
            onClosed()
        }
    hCaptcha.verifyWithHCaptcha()
    return { hCaptcha.reset() }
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

/** Shows one CAPTCHA on an activity and returns the function that hides it. */
internal fun interface CaptchaOpener {
    fun open(
        activity: FragmentActivity,
        siteKey: String,
        onSolved: (String?) -> Unit,
        onClosed: () -> Unit,
    ): () -> Unit
}
