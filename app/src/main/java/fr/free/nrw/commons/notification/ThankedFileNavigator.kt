package fr.free.nrw.commons.notification

import android.os.Bundle
import android.view.View
import androidx.core.os.BundleCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.ActivityNotificationBinding
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.media.MediaDetailPagerFragment
import fr.free.nrw.commons.media.MediaDetailProvider
import fr.free.nrw.commons.notification.models.Notification
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import timber.log.Timber

/** Shows the media details of a thanked file over the list of notifications. */
class ThankedFileNavigator : MediaDetailProvider {
    private lateinit var activity: NotificationActivity
    private lateinit var binding: ActivityNotificationBinding

    /** The thanked file whose details are shown. */
    private var media: Media? = null
    private var mediaDisposable: Disposable? = null

    /** Must be called when the activity is created, restores the details which were shown before. */
    fun attach(
        activity: NotificationActivity,
        binding: ActivityNotificationBinding,
    ) {
        this.activity = activity
        this.binding = binding
        val registry = activity.savedStateRegistry
        media =
            registry
                .consumeRestoredStateForKey(STATE_KEY)
                ?.let { BundleCompat.getParcelable(it, STATE_MEDIA, Media::class.java) }
        registry.registerSavedStateProvider(STATE_KEY) {
            media?.let { bundleOf(STATE_MEDIA to it) } ?: Bundle.EMPTY
        }
        activity.supportFragmentManager.addOnBackStackChangedListener { updateMediaContainer() }
        updateMediaContainer()
        // When the screen is recreated, the restored fragment waits to be told what to show
        findMediaDetails()?.showImage(0)
    }

    /** Opens the details of the file, or calls [onFailure] if the file can't be loaded. */
    fun open(
        notification: Notification,
        mediaClient: MediaClient,
        onFailure: () -> Unit,
    ): Disposable {
        binding.progressBar.visibility = View.VISIBLE
        val disposable =
            mediaClient
                .getMedia(notification.thankedFile)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ media ->
                    binding.progressBar.visibility = View.GONE
                    this.media = media
                    showMediaDetails()
                }, { throwable ->
                    Timber.e(throwable, "Failed to load the thanked file")
                    binding.progressBar.visibility = View.GONE
                    onFailure()
                })
        mediaDisposable = disposable
        return disposable
    }

    /** Stops loading the file which was tapped before. */
    fun cancel() {
        mediaDisposable?.dispose()
    }

    private fun showMediaDetails() {
        activity.supportFragmentManager
            .beginTransaction()
            .replace(R.id.mediaContainer, MediaDetailPagerFragment.newInstance(false, true))
            .addToBackStack(null)
            // The file can finish loading after the user left the app
            .commitAllowingStateLoss()
        activity.supportFragmentManager.executePendingTransactions()
        findMediaDetails()?.showImage(0)
    }

    private fun findMediaDetails() =
        activity.supportFragmentManager.findFragmentById(R.id.mediaContainer) as? MediaDetailPagerFragment

    private fun updateMediaContainer() {
        val isMediaShown = activity.supportFragmentManager.backStackEntryCount > 0
        binding.mediaContainer.isVisible = isMediaShown
        binding.listView.isVisible = !isMediaShown
    }

    override fun getMediaAtPosition(i: Int): Media? = media

    override fun getTotalMediaCount(): Int = if (media == null) 0 else 1

    override fun getContributionStateAt(position: Int): Int? = null

    override fun refreshNominatedMedia(index: Int) {
        if (activity.supportFragmentManager.backStackEntryCount == 1) {
            activity.supportFragmentManager.popBackStackImmediate()
            showMediaDetails()
        }
    }

    private companion object {
        const val STATE_KEY = "thanked_file"
        const val STATE_MEDIA = "media"
    }
}
