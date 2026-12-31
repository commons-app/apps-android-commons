package fr.free.nrw.commons.upload.depicts

import android.app.ProgressDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.whenever
import depictedItem
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.upload.UploadActivity
import fr.free.nrw.commons.upload.UploadBaseFragment
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import io.reactivex.disposables.Disposable
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowAlertDialog
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class DepictsFragmentUnitTests {
    private lateinit var fragment: DepictsFragment
    private lateinit var fragmentManager: FragmentManager
    private lateinit var layoutInflater: LayoutInflater
    private lateinit var view: View
    private lateinit var context: Context

    @Mock
    private lateinit var savedInstanceState: Bundle

    @Mock
    private lateinit var callback: UploadBaseFragment.Callback

    @Mock
    private lateinit var disposable: Disposable

    @Mock
    private lateinit var adapter: UploadDepictsAdapter

    @Mock
    private lateinit var applicationKvStore: JsonKvStore

    @Mock
    private lateinit var media: Media

    @Mock
    private lateinit var progressDialog: ProgressDialog

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = ApplicationProvider.getApplicationContext()
        OkHttpConnectionFactory.CLIENT = createTestClient()

        val activity = Robolectric.buildActivity(UploadActivity::class.java).create().get()
        fragment = DepictsFragment()
        fragmentManager = activity.supportFragmentManager
        val fragmentTransaction: FragmentTransaction = fragmentManager.beginTransaction()
        fragmentTransaction.add(fragment, null)
        fragmentTransaction.commitNowAllowingStateLoss()

        layoutInflater = LayoutInflater.from(activity)

        view =
            LayoutInflater
                .from(activity)
                .inflate(R.layout.upload_depicts_fragment, null) as View

        Whitebox.setInternalState(fragment, "callback", callback)
        Whitebox.setInternalState(fragment, "subscribe", disposable)
        Whitebox.setInternalState(fragment, "adapter", adapter)
    }

    @Test
    @Throws(Exception::class)
    fun checkFragmentNotNull() {
        Assert.assertNotNull(fragment)
    }

    @Test
    @Throws(Exception::class)
    fun testOnCreateView() {
        fragment.onCreateView(layoutInflater, null, savedInstanceState)
    }

    @Test
    @Throws(Exception::class)
    fun testInit() {
        val uiHandler = Whitebox.getInternalState<Any>(fragment, "uiHandler")
        val method = uiHandler.javaClass.getDeclaredMethod("init")
        method.isAccessible = true
        method.invoke(uiHandler)
    }

    @Test
    @Throws(Exception::class)
    fun `Test init when media is not null`() {
        Whitebox.setInternalState(fragment, "media", media)
        val uiHandler = Whitebox.getInternalState<Any>(fragment, "uiHandler")
        val method = uiHandler.javaClass.getDeclaredMethod("init")
        method.isAccessible = true
        method.invoke(uiHandler)
    }

    @Test
    @Throws(Exception::class)
    fun testOnBecameVisible() {
        val method: Method =
            DepictsFragment::class.java.getDeclaredMethod(
                "onBecameVisible",
            )
        method.isAccessible = true
        method.invoke(fragment)
    }

    @Test
    @Throws(Exception::class)
    fun testGoToNextScreen() {
        fragment.goToNextScreen()
    }

    @Test
    @Throws(Exception::class)
    fun testGoToPreviousScreen() {
        fragment.goToPreviousScreen()
    }

    @Test
    @Throws(Exception::class)
    fun testNoDepictionSelected() {
        fragment.noDepictionSelected()
    }

    @Test
    fun testNoDepictionSelectedSaysFilesForAudio() {
        whenever(callback.hasNonImageFiles).thenReturn(true)
        fragment.noDepictionSelected()
        Assert.assertEquals(
            context.getString(R.string.no_depictions_selected_warning_desc_file),
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).message,
        )
    }

    @Test
    fun testLocationTooltipSaysRecordedForAudio() {
        whenever(callback.hasNonImageFiles).thenReturn(true)
        fragment.onCreateView(layoutInflater, null, savedInstanceState)
        val uiHandler = Whitebox.getInternalState<Any>(fragment, "uiHandler")
        val init = uiHandler.javaClass.getDeclaredMethod("init")
        init.isAccessible = true
        init.invoke(uiHandler)

        fragment.binding.tooltip.performClick()

        val message = shadowOf(ShadowAlertDialog.getLatestAlertDialog()).message.toString()
        Assert.assertTrue(message.endsWith(context.getString(R.string.depicts_location_tooltip_file)))
    }

    @Test
    fun testLocationPopupSaysPhotoForPictures() {
        whenever(callback.hasNonImageFiles).thenReturn(false)

        confirmLocationOfCreation(depictedItem(name = "Lagos"))

        val dialog = shadowOf(ShadowAlertDialog.getLatestAlertDialog())
        Assert.assertEquals(context.getString(R.string.location_of_creation_dialog_title), dialog.title.toString())
        Assert.assertEquals(
            context.getString(R.string.location_of_creation_dialog_message, "Lagos"),
            dialog.message.toString(),
        )
    }

    @Test
    fun testLocationPopupSaysRecordedForAudio() {
        whenever(callback.hasNonImageFiles).thenReturn(true)

        confirmLocationOfCreation(depictedItem(name = "Lagos"))

        val dialog = shadowOf(ShadowAlertDialog.getLatestAlertDialog())
        Assert.assertEquals(
            context.getString(R.string.location_of_creation_dialog_title_file),
            dialog.title.toString(),
        )
        Assert.assertEquals(
            context.getString(R.string.location_of_creation_dialog_message_file, "Lagos"),
            dialog.message.toString(),
        )
    }

    @Test
    fun testChosenLocationSaysRecordedForAudio() {
        whenever(callback.hasNonImageFiles).thenReturn(true)
        fragment.onCreateView(layoutInflater, null, savedInstanceState)

        fragment.showLocationOfCreation(depictedItem(name = "Lagos"))

        val label = fragment.binding.locationOfCreationText
        Assert.assertEquals(
            context.getString(R.string.location_of_creation_selected_file, "Lagos"),
            label.text.toString(),
        )
        Assert.assertEquals(
            context.getString(R.string.location_of_creation_clear_file),
            fragment.binding.locationOfCreationClear.contentDescription,
        )
    }

    private fun confirmLocationOfCreation(item: DepictedItem) {
        val uiHandler = Whitebox.getInternalState<Any>(fragment, "uiHandler")
        val method = uiHandler.javaClass.getDeclaredMethod("confirmLocationOfCreation", DepictedItem::class.java)
        method.isAccessible = true
        method.invoke(uiHandler, item)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDestroyView() {
        fragment.onDestroyView()
    }

    @Test
    @Throws(Exception::class)
    fun testShowProgress() {
        fragment.showProgress(true)
    }

    @Test
    @Throws(Exception::class)
    fun testShowErrorCaseTrue() {
        fragment.showError(true)
    }

    @Test
    @Throws(Exception::class)
    fun testShowErrorCaseFalse() {
        fragment.showError(false)
    }

    @Test
    @Throws(Exception::class)
    fun testSetDepictsList() {
        fragment.setDepictsList(listOf())
    }

    @Test
    @Throws(Exception::class)
    fun `Test setDepictsList when list is not empty`() {
        fragment.setDepictsList(listOf(depictedItem()))
    }

    @Test
    @Throws(Exception::class)
    fun `Test setDepictsList when applicationKvStore returns true`() {
        Whitebox.setInternalState(fragment, "applicationKvStore", applicationKvStore)
        whenever(applicationKvStore.getBoolean("first_edit_depict", false)).thenReturn(true)
        fragment.setDepictsList(listOf(depictedItem()))
    }

    @Test
    @Throws(Exception::class)
    fun testOnNextButtonClicked() {
        fragment.onNextButtonClicked()
    }

    @Test
    @Throws(Exception::class)
    fun testOnPreviousButtonClicked() {
        fragment.onPreviousButtonClicked()
    }

    @Test
    @Throws(Exception::class)
    fun testSearchForDepictions() {
        val searchViewHandler =
            Whitebox.getInternalState<Any>(fragment, "searchViewHandler")
        val method =
            searchViewHandler.javaClass.getDeclaredMethod(
                "searchForDepictions",
                String::class.java,
            )
        method.isAccessible = true
        method.invoke(searchViewHandler, "")
    }

    @Test
    @Throws(Exception::class)
    fun testOnResume() {
        fragment.onResume()
    }

    @Test
    @Throws(Exception::class)
    fun testOnStop() {
        fragment.onStop()
    }

    @Test
    @Throws(Exception::class)
    fun testInitRecyclerView() {
        val uiHandler = Whitebox.getInternalState<Any>(fragment, "uiHandler")
        val method = uiHandler.javaClass.getDeclaredMethod("initRecyclerView")
        method.isAccessible = true
        method.invoke(uiHandler)
    }

    @Test
    @Throws(Exception::class)
    fun `Test initRecyclerView when media is not null`() {
        Whitebox.setInternalState(fragment, "media", media)
        val uiHandler = Whitebox.getInternalState<Any>(fragment, "uiHandler")
        val method = uiHandler.javaClass.getDeclaredMethod("initRecyclerView")
        method.isAccessible = true
        method.invoke(uiHandler)
    }

    @Test
    @Throws(Exception::class)
    fun testGetFragmentContext() {
        fragment.getFragmentContext()
    }

    @Test
    @Throws(Exception::class)
    fun testGoBackToPreviousScreen() {
        fragment.goBackToPreviousScreen()
    }

    @Test
    @Throws(Exception::class)
    fun testShowProgressDialog() {
        fragment.showProgressDialog()
    }

    @Test
    @Throws(Exception::class)
    fun testDismissProgressDialog() {
        Whitebox.setInternalState(fragment, "progressDialog", progressDialog)
        fragment.dismissProgressDialog()
    }
}
