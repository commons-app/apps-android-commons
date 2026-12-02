package fr.free.nrw.commons.notification

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.core.os.BundleCompat
import androidx.core.view.ViewGroupCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.auth.csrf.InvalidLoginTokenException
import fr.free.nrw.commons.databinding.ActivityNotificationBinding
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.media.MediaDetailPagerFragment
import fr.free.nrw.commons.media.MediaDetailProvider
import fr.free.nrw.commons.notification.models.Notification
import fr.free.nrw.commons.notification.models.NotificationType
import fr.free.nrw.commons.theme.BaseActivity
import fr.free.nrw.commons.utils.NetworkUtils
import fr.free.nrw.commons.utils.ViewUtil
import fr.free.nrw.commons.utils.applyEdgeToEdgeBottomPaddingInsets
import fr.free.nrw.commons.utils.applyEdgeToEdgeTopInsets
import fr.free.nrw.commons.utils.handleWebUrl
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

// Suppressed TooManyFunctions because the screen also provides the media details shown over its
// list, and the provider methods must be on the activity.

/**
 * Created by root on 18.12.2017.
 */
@Suppress("TooManyFunctions")
class NotificationActivity :
    BaseActivity(),
    MediaDetailProvider {
    private lateinit var labels: NotificationLabels
    private lateinit var binding: ActivityNotificationBinding

    @Inject
    lateinit var controller: NotificationController

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var mediaClient: MediaClient

    /** The thanked file whose details are shown. */
    private var media: Media? = null
    private var mediaDisposable: Disposable? = null

    private val tagNotificationWorkerFragment = "NotificationWorkerFragment"
    private var mNotificationWorkerFragment: NotificationWorkerFragment? = null
    private lateinit var adapter: NotificationAdapter
    private var notificationList: MutableList<Notification> = mutableListOf()
    private var notificationMenuItem: MenuItem? = null

    /**
     * Boolean isRead is true if this notification activity is for read section of notification.
     */
    private var isRead: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isRead = intent.getStringExtra("title") == "read"
        binding = ActivityNotificationBinding.inflate(layoutInflater)
        labels = NotificationLabels(this, binding)
        ViewGroupCompat.installCompatInsetsDispatch(binding.root)
        applyEdgeToEdgeTopInsets(binding.toolbar.toolbar)
        binding.listView.applyEdgeToEdgeBottomPaddingInsets()
        binding.mediaContainer.applyEdgeToEdgeBottomPaddingInsets()
        setContentView(binding.root)
        mNotificationWorkerFragment =
            supportFragmentManager.findFragmentByTag(
                tagNotificationWorkerFragment,
            ) as? NotificationWorkerFragment
        initListView()
        labels.setPageTitle(isRead)
        setSupportActionBar(binding.toolbar.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        media = savedInstanceState?.let { BundleCompat.getParcelable(it, STATE_MEDIA, Media::class.java) }
        supportFragmentManager.addOnBackStackChangedListener { updateMediaContainer() }
        updateMediaContainer()
        // When the screen is recreated, the restored fragment waits to be told what to show
        findMediaDetails()?.showImage(0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable(STATE_MEDIA, media)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    @SuppressLint("CheckResult", "NotifyDataSetChanged")
    fun removeNotification(notification: Notification) {
        if (isRead) return

        val disposable =
            Observable
                .defer { controller.markAsRead(notification) }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ result ->
                    if (result) {
                        notificationList.remove(notification)
                        setItems(notificationList)
                        adapter.notifyDataSetChanged()
                        ViewUtil.showLongSnackbar(binding.container, getString(R.string.notification_mark_read))
                        if (notificationList.isEmpty()) {
                            labels.setEmptyView(isRead)
                            binding.container.visibility = View.GONE
                            binding.noNotificationBackground.visibility = View.VISIBLE
                        }
                    } else {
                        adapter.notifyDataSetChanged()
                        setItems(notificationList)
                        ViewUtil.showLongToast(this, getString(R.string.some_error))
                    }
                }, { throwable ->
                    if (throwable is InvalidLoginTokenException) {
                        val username = sessionManager.userName
                        val logoutListener =
                            CommonsApplication.BaseLogoutListener(
                                this,
                                getString(R.string.invalid_login_message),
                                username,
                            )
                        CommonsApplication.instance.clearApplicationData(this, logoutListener)
                    } else {
                        Timber.e(throwable, "Error occurred while loading notifications")
                        ViewUtil.showShortSnackbar(binding.container, R.string.error_notifications)
                    }
                    binding.progressBar.visibility = View.GONE
                })
        compositeDisposable.add(disposable)
    }

    private fun initListView() {
        binding.listView.layoutManager = LinearLayoutManager(this)
        val itemDecor = DividerItemDecoration(binding.listView.context, DividerItemDecoration.VERTICAL)
        binding.listView.addItemDecoration(itemDecor)
        refresh(isRead)
        adapter =
            NotificationAdapter { item ->
                Timber.d("Notification clicked %s", item.link)
                mediaDisposable?.dispose()
                if (item.notificationType == NotificationType.EMAIL) {
                    ViewUtil.showLongSnackbar(binding.container, getString(R.string.check_your_email_inbox))
                } else if (item.thankedFile.isNotEmpty()) {
                    openThankedFile(item)
                } else {
                    handleUrl(item.link)
                }
                removeNotification(item)
            }
        binding.listView.adapter = adapter
    }

    private fun refresh(archived: Boolean) {
        if (!NetworkUtils.isInternetConnectionEstablished(this)) {
            binding.progressBar.visibility = View.GONE
            Snackbar
                .make(binding.container, R.string.no_internet, Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.retry) { refresh(archived) }
                .show()
        } else {
            addNotifications(archived)
        }
        binding.progressBar.visibility = View.VISIBLE
        binding.noNotificationBackground.visibility = View.GONE
        binding.container.visibility = View.VISIBLE
    }

    @SuppressLint("CheckResult")
    private fun addNotifications(archived: Boolean) {
        Timber.d("Add notifications")
        if (mNotificationWorkerFragment == null) {
            binding.progressBar.visibility = View.VISIBLE
            compositeDisposable.add(
                controller
                    .getNotifications(archived)
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe({ notificationList ->
                        notificationList.reversed()
                        Timber.d("Number of notifications is %d", notificationList.size)
                        this.notificationList = notificationList.toMutableList()
                        if (notificationList.isEmpty()) {
                            labels.setEmptyView(isRead)
                            binding.container.visibility = View.GONE
                            binding.noNotificationBackground.visibility = View.VISIBLE
                        } else {
                            setItems(notificationList)
                        }
                        binding.progressBar.visibility = View.GONE
                    }, { throwable ->
                        Timber.e(throwable, "Error occurred while loading notifications")
                        ViewUtil.showShortSnackbar(binding.container, R.string.error_notifications)
                        binding.progressBar.visibility = View.GONE
                    }),
            )
        } else {
            notificationList = mNotificationWorkerFragment?.notificationList?.toMutableList() ?: mutableListOf()
            setItems(notificationList)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_notifications, menu)
        notificationMenuItem = menu.findItem(R.id.archived)
        labels.setMenuItemTitle(isRead, notificationMenuItem)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.archived -> {
                if (item.title == getString(R.string.menu_option_read)) {
                    startYourself(this, "read")
                } else if (item.title == getString(R.string.menu_option_unread)) {
                    onBackPressedDispatcher.onBackPressed()
                }
                true
            }
            else -> super.onOptionsItemSelected(item)
        }

    private fun handleUrl(url: String?) {
        if (url.isNullOrEmpty()) return
        handleWebUrl(this, Uri.parse(url))
    }

    /** Opens the details of the file, or the link of the notification if the file can't be loaded. */
    private fun openThankedFile(notification: Notification) {
        binding.progressBar.visibility = View.VISIBLE
        mediaDisposable =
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
                    handleUrl(notification.link)
                })
        mediaDisposable?.let { compositeDisposable.add(it) }
    }

    private fun showMediaDetails() {
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.mediaContainer, MediaDetailPagerFragment.newInstance(false, true))
            .addToBackStack(null)
            // The file can finish loading after the user left the app
            .commitAllowingStateLoss()
        supportFragmentManager.executePendingTransactions()
        findMediaDetails()?.showImage(0)
    }

    private fun findMediaDetails() =
        supportFragmentManager.findFragmentById(R.id.mediaContainer) as? MediaDetailPagerFragment

    private fun updateMediaContainer() {
        val isMediaShown = supportFragmentManager.backStackEntryCount > 0
        binding.mediaContainer.isVisible = isMediaShown
        binding.listView.isVisible = !isMediaShown
    }

    override fun getMediaAtPosition(i: Int): Media? = media

    override fun getTotalMediaCount(): Int = if (media == null) 0 else 1

    override fun getContributionStateAt(position: Int): Int? = null

    override fun refreshNominatedMedia(index: Int) {
        if (supportFragmentManager.backStackEntryCount == 1) {
            supportFragmentManager.popBackStackImmediate()
            showMediaDetails()
        }
    }

    private fun setItems(notificationList: List<Notification>?) {
        if (notificationList.isNullOrEmpty()) {
            ViewUtil.showShortSnackbar(binding.container, R.string.no_notifications)
            binding.container.visibility = View.GONE
            labels.setEmptyView(isRead)
            binding.noNotificationBackground.visibility = View.VISIBLE
            return
        }
        binding.container.visibility = View.VISIBLE
        binding.noNotificationBackground.visibility = View.GONE
        adapter.items = notificationList
    }

    companion object {
        private const val STATE_MEDIA = "media"

        fun startYourself(
            context: Context,
            title: String,
        ) {
            val intent = Intent(context, NotificationActivity::class.java)
            intent.putExtra("title", title)
            context.startActivity(intent)
        }
    }
}
