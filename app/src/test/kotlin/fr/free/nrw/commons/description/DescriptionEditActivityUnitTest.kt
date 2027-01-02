package fr.free.nrw.commons.description

import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.ActivityDescriptionEditBinding
import fr.free.nrw.commons.description.EditDescriptionConstants.BASE_REVISION
import fr.free.nrw.commons.description.EditDescriptionConstants.LIST_OF_DESCRIPTION_AND_CAPTION
import fr.free.nrw.commons.description.EditDescriptionConstants.WIKITEXT
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.upload.UploadMediaDetail
import fr.free.nrw.commons.upload.UploadMediaDetailAdapter
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.verify
import io.reactivex.Single
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.SingleSubject
import org.junit.After
import org.junit.Assert
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowProgressDialog
import java.io.IOException
import java.lang.reflect.Method
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class DescriptionEditActivityUnitTest {
    private lateinit var context: Context
    private lateinit var controller: ActivityController<DescriptionEditActivity>
    private lateinit var activity: DescriptionEditActivity
    private lateinit var uploadMediaDetails: ArrayList<UploadMediaDetail>
    private lateinit var binding: ActivityDescriptionEditBinding

    @Mock
    private lateinit var uploadMediaDetailAdapter: UploadMediaDetailAdapter

    @Mock
    private lateinit var rvDescriptions: RecyclerView

    @Mock
    private lateinit var commonsApplication: CommonsApplication

    private lateinit var media: Media

    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        context = RuntimeEnvironment.getApplication().applicationContext
        uploadMediaDetails =
            mutableListOf(UploadMediaDetail("en", "desc"))
                as ArrayList<UploadMediaDetail>
        media =
            Media(
                "filename",
                "creator",
                "url",
                "thumburl",
                "localpath",
                Date(197000),
                "extmetadata",
            )

        val intent = Intent().putExtra("title", "read")
        val bundle = Bundle()
        bundle.putParcelableArrayList(LIST_OF_DESCRIPTION_AND_CAPTION, uploadMediaDetails)
        bundle.putString(WIKITEXT, "desc")
        bundle.putLong(BASE_REVISION, 42L)
        bundle.putString(Prefs.DESCRIPTION_LANGUAGE, "bn")
        bundle.putParcelable("media", media)
        intent.putExtras(bundle)
        mockkObject(CommonsApplication)
        every { CommonsApplication.instance }.returns(commonsApplication)
        controller = Robolectric.buildActivity(DescriptionEditActivity::class.java, intent)
        activity =
            controller
                .create()
                .start()
                .resume()
                .get()
        binding = Whitebox.getInternalState(activity, "binding")

        Whitebox.setInternalState(activity, "wikiText", "Description=")
        Whitebox.setInternalState(activity, "uploadMediaDetailAdapter", uploadMediaDetailAdapter)
        Whitebox.setInternalState(activity, "rvDescriptions", rvDescriptions)
        Whitebox.setInternalState(activity, "binding", binding)
        Whitebox.setInternalState(activity, "savedLanguageValue", "bn")
        Whitebox.setInternalState(activity, "media", media)
        Whitebox.setInternalState(activity, "descriptionAndCaptions", uploadMediaDetails)
        `when`(uploadMediaDetailAdapter.items).thenReturn(uploadMediaDetails)
    }

    @After
    fun tearDown() {
        controller.close()
    }

    @Test
    @Throws(Exception::class)
    fun checkActivityNotNull() {
        Assert.assertNotNull(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testShowLoggingProgressBar() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        DescriptionEditDialogs(activity).showLoggingProgressBar()
        val dialog: ProgressDialog = ShadowProgressDialog.getLatestDialog() as ProgressDialog
        assertEquals(dialog.isShowing, true)
    }

    @Test
    @Throws(Exception::class)
    fun updateDescriptionWaitsForPendingEditsBeforeFinishing() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val description = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), any()) } returns description
        every { helper.addCaption(any(), any(), any(), any()) } returns Single.just(true)
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "updateDescription",
                    List::class.java,
                )
            method.isAccessible = true
            method.invoke(activity, mutableListOf(UploadMediaDetail("en", "desc")))

            Assert.assertTrue(description.hasObservers())
            Assert.assertFalse(activity.isFinishing)

            description.onSuccess(true)
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            Assert.assertTrue(activity.isFinishing)
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    @Throws(Exception::class)
    fun submitKeepsProgressDialogOpenUntilAllEditsFinish() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val description = SingleSubject.create<Boolean>()
        val caption = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), any()) } returns description
        every { helper.addCaption(any(), any(), any(), any()) } returns caption
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "onSubmitButtonClicked",
                    View::class.java,
                )
            method.isAccessible = true
            method.invoke(activity, null)

            val dialog = ShadowProgressDialog.getLatestDialog() as ProgressDialog
            Assert.assertTrue(dialog.isShowing)
            Assert.assertTrue(description.hasObservers())
            Assert.assertFalse(activity.isFinishing)

            description.onSuccess(true)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Assert.assertTrue(caption.hasObservers())
            Assert.assertTrue(dialog.isShowing)
            Assert.assertFalse(activity.isFinishing)

            caption.onSuccess(true)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Assert.assertFalse(dialog.isShowing)
            Assert.assertTrue(activity.isFinishing)
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    @Throws(Exception::class)
    fun submitDismissesProgressAndFinishesAfterEditFailure() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val description = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), any()) } returns description
        every { helper.addCaption(any(), any(), any(), any()) } returns Single.just(true)
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "onSubmitButtonClicked",
                    View::class.java,
                )
            method.isAccessible = true
            method.invoke(activity, null)

            val dialog = ShadowProgressDialog.getLatestDialog() as ProgressDialog
            Assert.assertTrue(dialog.isShowing)

            description.onError(IOException("offline"))
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            Assert.assertFalse(dialog.isShowing)
            Assert.assertTrue(activity.isFinishing)
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    @Throws(Exception::class)
    fun secondSubmitWhileSavingDoesNotSendDuplicateEdits() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val description = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), any()) } returns description
        every { helper.addCaption(any(), any(), any(), any()) } returns Single.just(true)
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "onSubmitButtonClicked",
                    View::class.java,
                )
            method.isAccessible = true
            method.invoke(activity, null)
            method.invoke(activity, null)

            Assert.assertTrue(description.hasObservers())
            verify(exactly = 1) { helper.addDescription(any(), any(), any(), 42L) }
            verify(exactly = 1) { helper.addCaption(any(), any(), any(), any()) }
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    @Throws(Exception::class)
    fun pendingEditsSurviveRecreationAndCloseTheRecreatedScreen() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val description = SingleSubject.create<Boolean>()
        val caption = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), any()) } returns description
        every { helper.addCaption(any(), any(), any(), any()) } returns caption
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "onSubmitButtonClicked",
                    View::class.java,
                )
            method.isAccessible = true
            method.invoke(activity, null)

            Assert.assertTrue(description.hasObservers())

            // Recreating the screen simulates rotating it or changing the theme while saving.
            val recreated = controller.recreate().get()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Assert.assertSame(activity.viewModel, recreated.viewModel)
            val dialog = ShadowProgressDialog.getLatestDialog() as ProgressDialog
            Assert.assertTrue(dialog.isShowing)
            Assert.assertFalse(recreated.isFinishing)

            description.onSuccess(true)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Assert.assertTrue(caption.hasObservers())
            Assert.assertTrue(dialog.isShowing)
            Assert.assertFalse(recreated.isFinishing)

            caption.onSuccess(true)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Assert.assertFalse(dialog.isShowing)
            Assert.assertTrue(recreated.isFinishing)
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    fun captionIsSentOnlyAfterTheDescriptionEditFinished() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val description = SingleSubject.create<Boolean>()
        val caption = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), 42L) } returns description
        every { helper.addCaption(any(), any(), any(), any()) } returns caption
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "editDescription",
                    Media::class.java,
                    String::class.java,
                    ArrayList::class.java,
                )
            method.isAccessible = true
            method.invoke(activity, media, "wikitext", uploadMediaDetails)

            // Both edits change the same file page, sent together the later one gets an edit conflict
            Assert.assertTrue(description.hasObservers())
            Assert.assertFalse(caption.hasObservers())

            description.onSuccess(true)

            Assert.assertTrue(caption.hasObservers())
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    fun captionsInTwoLanguagesAreSentOneAfterTheOther() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val english = SingleSubject.create<Boolean>()
        val french = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), 42L) } returns Single.just(true)
        every { helper.addCaption(any(), any(), "en", any()) } returns english
        every { helper.addCaption(any(), any(), "fr", any()) } returns french
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "editDescription",
                    Media::class.java,
                    String::class.java,
                    ArrayList::class.java,
                )
            method.isAccessible = true
            val details = arrayListOf(UploadMediaDetail("en", "desc"), UploadMediaDetail("fr", "desc"))
            method.invoke(activity, media, "wikitext", details)

            // Both captions change the same MediaInfo entity
            Assert.assertTrue(english.hasObservers())
            Assert.assertFalse(french.hasObservers())

            english.onSuccess(true)

            Assert.assertTrue(french.hasObservers())
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    fun captionIsStillSentWhenTheDescriptionEditFails() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val description = SingleSubject.create<Boolean>()
        val caption = SingleSubject.create<Boolean>()
        val helper = mockk<DescriptionEditHelper>()
        every { helper.addDescription(any(), any(), any(), 42L) } returns description
        every { helper.addCaption(any(), any(), any(), any()) } returns caption
        Whitebox.setInternalState(activity, "descriptionEditHelper", helper)
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val method: Method =
                DescriptionEditActivity::class.java.getDeclaredMethod(
                    "editDescription",
                    Media::class.java,
                    String::class.java,
                    ArrayList::class.java,
                )
            method.isAccessible = true
            method.invoke(activity, media, "wikitext", uploadMediaDetails)

            description.onError(IOException("offline"))

            Assert.assertTrue(caption.hasObservers())
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test
    @Throws(Exception::class)
    fun testOnBackButtonClicked() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        binding.toolbarBackButton.performClick()
        assertEquals(activity.isFinishing, true)
    }

    @Test
    @Throws(Exception::class)
    fun testOnPrimaryCaptionTextChange() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val method: Method =
            DescriptionEditActivity::class.java.getDeclaredMethod(
                "onPrimaryCaptionTextChange",
                Boolean::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, true)
    }

    @Test
    @Throws(Exception::class)
    fun testShowInfoAlert() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        DescriptionEditDialogs(activity).showInfoAlert(R.string.ok, R.string.ok)
        val dialog: AlertDialog = ShadowAlertDialog.getLatestDialog() as AlertDialog
        assertEquals(dialog.isShowing, true)
    }
}
