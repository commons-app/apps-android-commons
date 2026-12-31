package fr.free.nrw.commons.delete

import android.app.AlertDialog
import android.content.Context
import android.os.Looper
import android.widget.CheckBox
import android.widget.LinearLayout
import com.google.android.material.textfield.TextInputEditText
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.spy
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.actions.PageEditClient
import fr.free.nrw.commons.review.ReviewController
import fr.free.nrw.commons.utils.LangCodeUtils.getLocalizedResources
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.powermock.api.mockito.PowerMockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.util.Locale

/**
 * Tests for delete helper
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class DeleteHelperTest {
    @Mock
    private lateinit var callback: ReviewController.ReviewCallback

    @Mock
    internal lateinit var pageEditClient: PageEditClient

    @Mock
    internal lateinit var context: Context

    @Mock
    internal lateinit var media: Media

    private lateinit var deleteHelper: DeleteHelper

    /**
     * Init mocks for test
     */
    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        deleteHelper = DeleteHelper(mock(), pageEditClient, mock(), "")
    }

    /**
     * Make a successful deletion
     */
    @Test
    fun makeDeletion() {
        whenever(
            pageEditClient.prependEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))

        whenever(
            pageEditClient.appendEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))

        whenever(
            pageEditClient.createOnly(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))

        whenever(media.displayTitle).thenReturn("Test file")

        `when`(context.getString(R.string.delete_helper_show_deletion_title))
            .thenReturn("Deletion Notification")
        `when`(context.getString(R.string.delete_helper_show_deletion_title_success))
            .thenReturn("Success")
        `when`(context.getString(R.string.delete_helper_show_deletion_title_failed))
            .thenReturn("Failed")
        `when`(context.getString(R.string.delete_helper_show_deletion_message_else))
            .thenReturn("Media deletion failed")
        `when`(
            context.getString(
                R.string.delete_helper_show_deletion_message_if,
                media.displayTitle,
            ),
        ).thenReturn("Media successfully deleted: Test Media Title")

        val creatorName = "Creator"
        whenever(media.getAuthorOrUser()).thenReturn("$creatorName")
        whenever(media.filename).thenReturn("Test file.jpg")
        val makeDeletion =
            deleteHelper
                .makeDeletion(
                    context,
                    media,
                    "Test reason",
                )?.blockingGet()
        assertNotNull(makeDeletion)
        assertTrue(makeDeletion!!)
        verify(pageEditClient).appendEdit(eq("User_Talk:$creatorName"), any(), any())
        verifyFileTag()
    }

    @Test
    fun existingDiscussionStopsAllOtherNominationEdits() {
        whenever(media.filename).thenReturn("File:Test.jpg")
        whenever(media.getAuthorOrUser()).thenReturn("Creator")
        whenever(media.displayTitle).thenReturn("Test")
        whenever(pageEditClient.createOnly(any(), any(), any())).thenReturn(Observable.just(false))

        deleteHelper
            .makeDeletion(context, media, "Test reason")!!
            .test()
            .assertError(RuntimeException::class.java)

        verify(pageEditClient).createOnly(eq("Commons:Deletion_requests/File:Test.jpg"), any(), any())
        org.mockito.Mockito.verifyNoMoreInteractions(pageEditClient)
    }

    @Test
    fun concurrentNominationDoesNotModifyExistingRequestOrFile() {
        whenever(media.filename).thenReturn("File:Test.jpg")
        whenever(media.getAuthorOrUser()).thenReturn("Creator")
        whenever(media.displayTitle).thenReturn("Test")
        val error =
            org.junit.Assert.assertThrows(fr.free.nrw.commons.wikidata.mwapi.MwException::class.java) {
                fr.free.nrw.commons.wikidata.GsonUtil.defaultGson.fromJson(
                    """{"errors":[{"code":"articleexists","text":"The page already exists."}]}""",
                    fr.free.nrw.commons.wikidata.model.edit.Edit::class.java,
                )
            }
        whenever(pageEditClient.createOnly(any(), any(), any())).thenReturn(Observable.error(error))

        deleteHelper
            .makeDeletion(context, media, "Test reason")!!
            .test()
            .assertError(error)

        verify(pageEditClient).createOnly(eq("Commons:Deletion_requests/File:Test.jpg"), any(), any())
        org.mockito.Mockito.verifyNoMoreInteractions(pageEditClient)
    }

    private fun verifyFileTag() {
        val tag = argumentCaptor<String>()
        verify(pageEditClient).prependEdit(
            eq("Test file.jpg"),
            tag.capture(),
            eq("Nominating Test file.jpg for deletion."),
        )
        assertTrue(tag.firstValue.startsWith("{{delete|reason=Test reason|subpage=Test file.jpg|day="))
        assertTrue(tag.firstValue.endsWith("}}\n"))
    }

    /**
     * The deletion log page title uses Western digits even when the device language writes numbers differently
     */
    @Test
    fun makeDeletionWritesLogPageDateWithWesternDigits() {
        val defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("bn"))
        try {
            whenever(
                pageEditClient.prependEdit(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                ),
            ).thenReturn(Observable.just(true))
            whenever(
                pageEditClient.createOnly(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                ),
            ).thenReturn(Observable.just(true))
            whenever(
                pageEditClient.appendEdit(
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                    ArgumentMatchers.anyString(),
                ),
            ).thenReturn(Observable.just(true))
            whenever(media.displayTitle).thenReturn("Test file")
            whenever(context.getString(ArgumentMatchers.anyInt())).thenReturn("")
            whenever(context.getString(R.string.delete_helper_show_deletion_message_if, "Test file")).thenReturn("")
            whenever(media.getAuthorOrUser()).thenReturn("Creator")
            whenever(media.filename).thenReturn("Test file.jpg")

            deleteHelper.makeDeletion(context, media, "Test reason")?.blockingGet()

            val titles = argumentCaptor<String>()
            verify(pageEditClient, times(2))
                .appendEdit(titles.capture(), ArgumentMatchers.anyString(), ArgumentMatchers.anyString())
            val logPageTitle = titles.firstValue
            val westernDate = Regex("Commons:Deletion_requests/[0-9]{4}/[0-9]{2}/[0-9]{2}")
            assertTrue(logPageTitle, logPageTitle.matches(westernDate))
        } finally {
            Locale.setDefault(defaultLocale)
        }
    }

    /**
     * Test a failed deletion
     */
    @Test(expected = RuntimeException::class)
    fun makeDeletionForPrependEditFailure() {
        whenever(
            pageEditClient.prependEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(false))

        whenever(
            pageEditClient.appendEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))

        whenever(
            pageEditClient.createOnly(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))

        whenever(media.displayTitle).thenReturn("Test file")
        whenever(media.filename).thenReturn("Test file.jpg")
        whenever(media.getAuthorOrUser()).thenReturn("Creator (page does not exist)")

        deleteHelper.makeDeletion(context, media, "Test reason")?.blockingGet()
    }

    @Test(expected = RuntimeException::class)
    fun makeDeletionForEditFailure() {
        whenever(
            pageEditClient.prependEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))
        whenever(
            pageEditClient.appendEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))
        whenever(
            pageEditClient.createOnly(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(false))
        whenever(media.displayTitle).thenReturn("Test file")
        whenever(media.filename).thenReturn("Test file.jpg")
        whenever(media.getAuthorOrUser()).thenReturn("Creator (page does not exist)")

        deleteHelper.makeDeletion(context, media, "Test reason")?.blockingGet()
    }

    @Test(expected = RuntimeException::class)
    fun makeDeletionForAppendEditFailure() {
        whenever(
            pageEditClient.prependEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))
        whenever(
            pageEditClient.appendEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(false))
        whenever(
            pageEditClient.createOnly(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))
        whenever(media.displayTitle).thenReturn("Test file")
        whenever(media.filename).thenReturn("Test file.jpg")
        whenever(media.getAuthorOrUser()).thenReturn("Creator (page does not exist)")

        deleteHelper.makeDeletion(context, media, "Test reason")?.blockingGet()
    }

    @Test
    fun askReasonAndExecuteSpamTest() {
        val mContext = RuntimeEnvironment.getApplication().applicationContext
        deleteHelper.askReasonAndExecute(media, mContext, "My Question", ReviewController.DeleteReason.SPAM, callback)
    }

    @Test
    fun askReasonAndExecuteCopyrightViolationTest() {
        val mContext = RuntimeEnvironment.getApplication().applicationContext
        deleteHelper.askReasonAndExecute(
            media,
            mContext,
            "My Question",
            ReviewController.DeleteReason.COPYRIGHT_VIOLATION,
            callback,
        )
    }

    @Test
    fun buttonRemainsDisabledWhenCheckboxCheckedButNoText() {
        val mContext = RuntimeEnvironment.getApplication().applicationContext
        deleteHelper.askReasonAndExecute(
            media,
            mContext,
            "My Question",
            ReviewController.DeleteReason.COPYRIGHT_VIOLATION,
            callback,
        )

        val dialog = deleteHelper.getDialog()
        val container = dialog?.findViewById<LinearLayout>(R.id.checkboxContainer)
        val checkbox = container?.getChildAt(0) as? CheckBox
        checkbox?.isChecked = true

        assertEquals(false, dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled)
    }

    @Test
    fun buttonEnabledWhenCheckboxCheckedAndTextEntered() {
        val mContext = RuntimeEnvironment.getApplication().applicationContext
        deleteHelper.askReasonAndExecute(
            media,
            mContext,
            "My Question",
            ReviewController.DeleteReason.SPAM,
            callback,
        )

        val dialog = deleteHelper.getDialog()
        val container = dialog?.findViewById<LinearLayout>(R.id.checkboxContainer)
        val checkbox = container?.getChildAt(0) as? CheckBox
        checkbox?.isChecked = true

        val editText = dialog?.findViewById<TextInputEditText>(R.id.otherNotesEditText)
        editText?.setText("some justification")

        assertEquals(true, dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled)
    }

    @Test
    fun selectedReasonsAreSubmittedInDialogOrderWithTrimmedNotes() {
        val localeContext = getLocalizedResources(RuntimeEnvironment.getApplication(), Locale.ENGLISH)
        val helper = spy(deleteHelper)
        doReturn(Single.just(true)).whenever(helper).makeDeletion(any(), eq(media), any())
        val previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        try {
            val dialogContext = RuntimeEnvironment.getApplication().applicationContext
            helper.askReasonAndExecute(
                media,
                dialogContext,
                "My Question",
                ReviewController.DeleteReason.SPAM,
                callback,
            )
            val dialog = requireNotNull(helper.getDialog())
            val options = requireNotNull(dialog.findViewById<LinearLayout>(R.id.checkboxContainer))
            val second = options.getChildAt(1) as CheckBox
            val first = options.getChildAt(0) as CheckBox
            second.isChecked = true
            first.isChecked = true
            val notes = requireNotNull(dialog.findViewById<TextInputEditText>(R.id.otherNotesEditText))
            notes.setText("  More details  ")

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()

            val prefix = localeContext.getString(R.string.delete_helper_ask_alert_set_positive_button_reason)
            val selfie = localeContext.getString(R.string.delete_helper_ask_spam_selfie)
            val blurry = localeContext.getString(R.string.delete_helper_ask_spam_blurry)
            verify(helper).makeDeletion(eq(dialogContext), eq(media), eq("$prefix $selfie, $blurry. More details"))
        } finally {
            RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        }
    }

    @Test(expected = RuntimeException::class)
    fun makeDeletionForEmptyCreatorName() {
        whenever(
            pageEditClient.prependEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))
        whenever(
            pageEditClient.appendEdit(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))
        whenever(
            pageEditClient.createOnly(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(),
            ),
        ).thenReturn(Observable.just(true))

        whenever(media.displayTitle).thenReturn("Test file")
        whenever(media.filename).thenReturn("Test file.jpg")

        whenever(media.getAuthorOrUser()).thenReturn(null)

        deleteHelper.makeDeletion(context, media, "Test reason")?.blockingGet()
    }
}
