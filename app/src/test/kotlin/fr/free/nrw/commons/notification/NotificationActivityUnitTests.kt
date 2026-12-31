package fr.free.nrw.commons.notification

import android.content.Context
import android.content.Intent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.core.view.isVisible
import androidx.test.core.app.ApplicationProvider
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.ShadowActionBar
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.ActivityNotificationBinding
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.notification.models.Notification
import fr.free.nrw.commons.notification.models.NotificationType
import fr.free.nrw.commons.utils.NetworkUtils
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.SingleSubject
import media
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenu
import org.robolectric.fakes.RoboMenuItem
import java.lang.reflect.Field
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class, shadows = [ShadowActionBar::class])
class NotificationActivityUnitTests {
    @Mock
    private lateinit var activity: NotificationActivity

    @Mock
    private lateinit var notification: Notification

    @Mock
    private lateinit var menuItem: MenuItem

    private lateinit var networkUtils: NetworkUtils
    private lateinit var context: Context
    private lateinit var menuItemWithId: MenuItem
    private lateinit var menuItemWithoutId: MenuItem
    private lateinit var menu: Menu
    private var notificationWorkerFragment = NotificationWorkerFragment()
    private var notificationList =
        listOf(Notification(NotificationType.UNKNOWN, "", "", "", "", ""))

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)

        networkUtils = mock(NetworkUtils::class.java)

        OkHttpConnectionFactory.CLIENT = createTestClient()

        val intent = Intent().putExtra("title", "read")

        activity =
            Robolectric.buildActivity(NotificationActivity::class.java, intent).create().get()

        context = ApplicationProvider.getApplicationContext()

        menuItemWithId = RoboMenuItem(R.id.archived)

        menuItemWithoutId = RoboMenuItem(null)

        menu = RoboMenu(context)

        val notificationMenuItem: Field =
            NotificationActivity::class.java.getDeclaredField("notificationMenuItem")
        notificationMenuItem.isAccessible = true
        notificationMenuItem.set(activity, menuItemWithId)
    }

    @After
    fun tearDown() {
        RxJavaPlugins.reset()
        RxAndroidPlugins.reset()
    }

    @Test
    @Throws(Exception::class)
    fun checkActivityNotNull() {
        Assert.assertNotNull(activity)
    }

    @Test
    @Throws(Exception::class)
    fun checkOnSupportNavigateUp() {
        activity.onSupportNavigateUp()
    }

    @Test
    @Throws(Exception::class)
    fun checkRemoveNotificationIsReadTrue() {
        val isRead: Field =
            NotificationActivity::class.java.getDeclaredField("isRead")
        isRead.isAccessible = true
        isRead.set(activity, true)
        activity.removeNotification(notification)
    }

    @Test
    @Throws(Exception::class)
    fun checkRemoveNotificationIsReadFalse() {
        val isRead: Field =
            NotificationActivity::class.java.getDeclaredField("isRead")
        isRead.isAccessible = true
        isRead.set(activity, false)
        activity.removeNotification(notification)
    }

    @Test
    @Throws(Exception::class)
    fun testOnCreateOptionsMenu() {
        activity.onCreateOptionsMenu(menu)
    }

    @Test
    @Throws(Exception::class)
    fun testOnOptionsItemSelectedDefault() {
        activity.onOptionsItemSelected(menuItemWithoutId)
    }

    @Test
    @Throws(Exception::class)
    fun testOnOptionsItemSelectedTitleCaseRead() {
        `when`(menuItem.itemId).thenReturn(R.id.archived)
        `when`(menuItem.title).thenReturn(context.getString(R.string.menu_option_read))
        activity.onOptionsItemSelected(menuItem)
    }

    @Test
    @Throws(Exception::class)
    fun testOnOptionsItemSelectedTitleCaseUnread() {
        `when`(menuItem.itemId).thenReturn(R.id.archived)
        `when`(menuItem.title).thenReturn(context.getString(R.string.menu_option_unread))
        activity.onOptionsItemSelected(menuItem)
    }

    @Test
    fun testSetEmptyViewIsReadTrue() {
        val binding = ActivityNotificationBinding.inflate(activity.layoutInflater)
        val labels = NotificationLabels(activity, binding)
        labels.setEmptyView(true)
        Assert.assertEquals(activity.getString(R.string.no_read_notification), binding.noNotificationText.text)
    }

    @Test
    fun testSetEmptyViewIsReadFalse() {
        val binding = ActivityNotificationBinding.inflate(activity.layoutInflater)
        val labels = NotificationLabels(activity, binding)
        labels.setEmptyView(false)
        Assert.assertEquals(activity.getString(R.string.no_notification), binding.noNotificationText.text)
    }

    @Test
    fun testSetMenuItemTitleIsReadTrue() {
        val binding = ActivityNotificationBinding.inflate(activity.layoutInflater)
        val labels = NotificationLabels(activity, binding)
        labels.setMenuItemTitle(true, menuItemWithId)
        Assert.assertEquals(activity.getString(R.string.menu_option_unread), menuItemWithId.title)
    }

    @Test
    fun testSetMenuItemTitleIsReadFalse() {
        val binding = ActivityNotificationBinding.inflate(activity.layoutInflater)
        val labels = NotificationLabels(activity, binding)
        labels.setMenuItemTitle(false, menuItemWithId)
        Assert.assertEquals(activity.getString(R.string.menu_option_read), menuItemWithId.title)
    }

    @Test
    fun testSetPageTitleIsReadTrue() {
        val binding = ActivityNotificationBinding.inflate(activity.layoutInflater)
        val labels = NotificationLabels(activity, binding)
        labels.setPageTitle(true)
        Assert.assertEquals(activity.getString(R.string.read_notifications), activity.supportActionBar?.title)
    }

    @Test
    fun testSetPageTitleIsReadFalse() {
        val binding = ActivityNotificationBinding.inflate(activity.layoutInflater)
        val labels = NotificationLabels(activity, binding)
        labels.setPageTitle(false)
        Assert.assertEquals(activity.getString(R.string.notifications), activity.supportActionBar?.title)
    }

    @Test
    @Throws(Exception::class)
    fun testSetItemsListNull() {
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "setItems",
                List::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, null)
    }

    @Test
    @Throws(Exception::class)
    fun testSetItemsListNonNull() {
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "setItems",
                List::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, notificationList)
    }

    @Test
    @Throws(Exception::class)
    fun testHandleUrlNull() {
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "handleUrl",
                String::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, null)
    }

    @Test
    @Throws(Exception::class)
    fun testHandleUrlNonNull() {
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "handleUrl",
                String::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, "string")
    }

    @Test
    @Throws(Exception::class)
    fun checkAddNotificationsNull() {
        val mNotificationWorkerFragment: Field =
            NotificationActivity::class.java.getDeclaredField("mNotificationWorkerFragment")
        mNotificationWorkerFragment.isAccessible = true
        mNotificationWorkerFragment.set(activity, null)
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "addNotifications",
                Boolean::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, true)
    }

    @Test
    @Throws(Exception::class)
    fun checkAddNotificationsNonNull() {
        val mNotificationWorkerFragment: Field =
            NotificationActivity::class.java.getDeclaredField("mNotificationWorkerFragment")
        mNotificationWorkerFragment.isAccessible = true
        mNotificationWorkerFragment.set(activity, notificationWorkerFragment)
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "addNotifications",
                Boolean::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, true)
    }

    @Test
    @Throws(Exception::class)
    fun testInitListViewIsReadFalse() {
        val isRead: Field =
            NotificationActivity::class.java.getDeclaredField("isRead")
        isRead.isAccessible = true
        isRead.set(activity, false)
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "initListView",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testInitListViewIsReadTrue() {
        val isRead: Field =
            NotificationActivity::class.java.getDeclaredField("isRead")
        isRead.isAccessible = true
        isRead.set(activity, true)
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "initListView",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testRefreshNull() {
        val method: Method =
            NotificationActivity::class.java.getDeclaredMethod(
                "refresh",
                Boolean::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, true)
    }

    /**
     * The list shows before the thanked files are known, then gets them
     */
    @Test
    fun testThankedFilesAreAddedToShownList() {
        val thankedFiles = loadThanks()
        Assert.assertEquals(listOf("", ""), shownNotifications().map { it.thankedFile })

        thankedFiles.onSuccess(listOf(thank("1", "File:A.jpg"), thank("2", "File:B.jpg")))

        Assert.assertEquals(listOf("File:A.jpg", "File:B.jpg"), shownNotifications().map { it.thankedFile })
    }

    /**
     * A notification marked as read before the thanked files are known does not come back
     */
    @Test
    fun testNotificationMarkedAsReadBeforeThankedFilesStaysRemoved() {
        val thankedFiles = loadThanks()
        activity.removeNotification(thank("1"))

        thankedFiles.onSuccess(listOf(thank("1", "File:A.jpg"), thank("2", "File:B.jpg")))

        Assert.assertEquals(listOf("File:B.jpg"), shownNotifications().map { it.thankedFile })
    }

    /**
     * A notification tapped before its thanked file was known can still be removed from the list
     */
    @Test
    fun testNotificationIsRemovedAfterItGotThankedFile() {
        val thankedFiles = loadThanks()
        thankedFiles.onSuccess(listOf(thank("1", "File:A.jpg"), thank("2", "File:B.jpg")))

        activity.removeNotification(thank("1"))

        Assert.assertEquals(listOf("2"), shownNotifications().map { it.notificationId })
    }

    /**
     * The details of a thanked file stay after rotation, then Back returns to the list
     */
    @Test
    fun testThankedFileStaysShownAfterRecreatingTheScreen() {
        useTrampolineSchedulers()
        SoLoader.setInTestMode()
        Fresco.initialize(context)
        val screen = Robolectric.buildActivity(NotificationActivity::class.java).create().start()
        val mediaClient = mock(MediaClient::class.java)
        `when`(mediaClient.getMedia("File:A.jpg")).thenReturn(Single.just(media(filename = "File:A.jpg")))
        val navigator = Whitebox.getInternalState<ThankedFileNavigator>(screen.get(), "thankedFileNavigator")
        navigator.open(thank("1", "File:A.jpg"), mediaClient) { Assert.fail("The file should be shown") }
        Assert.assertTrue(screen.get().findViewById<View>(R.id.mediaContainer).isVisible)

        screen.recreate()

        val recreated = screen.get()
        Assert.assertNotSame(navigator, Whitebox.getInternalState(recreated, "thankedFileNavigator"))
        Assert.assertEquals("File:A.jpg", recreated.getMediaAtPosition(0)?.filename)
        Assert.assertTrue(recreated.findViewById<View>(R.id.mediaContainer).isVisible)

        recreated.onSupportNavigateUp()
        recreated.supportFragmentManager.executePendingTransactions()

        Assert.assertFalse(recreated.findViewById<View>(R.id.mediaContainer).isVisible)
        Assert.assertTrue(recreated.findViewById<View>(R.id.listView).isVisible)
    }

    /** Loads two unread thanks, the returned subject is the pending request for their files. */
    private fun loadThanks(): SingleSubject<List<Notification>> {
        useTrampolineSchedulers()
        val thanks = listOf(thank("1"), thank("2"))
        val thankedFiles = SingleSubject.create<List<Notification>>()
        val controller = mock(NotificationController::class.java)
        `when`(controller.getNotifications(false)).thenReturn(Single.just(thanks))
        `when`(controller.addThankedFiles(thanks)).thenReturn(thankedFiles)
        `when`(controller.markAsRead(thank("1"))).thenReturn(Observable.just(true))
        activity.controller = controller
        Whitebox.setInternalState(activity, "isRead", false)
        Whitebox.invokeMethod<Unit>(activity, "addNotifications", false)
        return thankedFiles
    }

    private fun useTrampolineSchedulers() {
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
    }

    private fun shownNotifications() = Whitebox.getInternalState<List<Notification>>(activity, "notificationList")

    private fun thank(
        id: String,
        thankedFile: String = "",
    ) = Notification(NotificationType.UNKNOWN, "", "", "", "", id, thankedFile = thankedFile)
}
