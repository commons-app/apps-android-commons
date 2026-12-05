package fr.free.nrw.commons.utils

import android.app.Activity
import android.app.AlertDialog
import android.os.Looper
import android.view.View
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class DialogUtilTest {
    private lateinit var activity: Activity

    @Mock
    private lateinit var mockView: View

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        activity = Robolectric.buildActivity(Activity::class.java).create().get()
    }

    @Test
    fun testShowAlertDialogWithOptions() {
        val options =
            DialogOptions(
                title = "Test Title",
                message = "Test Message",
                positiveButtonText = "OK",
                negativeButtonText = "Cancel",
            )
        val dialog = DialogUtil.showAlertDialog(activity, options)
        assertNotNull(dialog)
    }

    @Test
    fun testShowAlertDialogWithCustomViewHasParentReturnsNull() {
        val parent = org.mockito.Mockito.mock(android.view.ViewParent::class.java)
        `when`(mockView.parent).thenReturn(parent)

        val options = DialogOptions(customView = mockView)
        val dialog = DialogUtil.showAlertDialog(activity, options)
        assertNull(dialog)
    }

    @Test
    fun testShowAlertDialogConvenienceOverloads() {
        val dialog1 =
            DialogUtil.showAlertDialog(
                activity = activity,
                title = "Title",
                message = "Message",
                onPositiveBtnClick = {},
                onNegativeBtnClick = {},
            )
        assertNotNull(dialog1)

        val dialog2 =
            DialogUtil.showAlertDialog(
                activity = activity,
                title = "Title",
                message = "Message",
                positiveButtonText = "Yes",
                onPositiveBtnClick = {},
            )
        assertNotNull(dialog2)
    }

    @Test
    fun testShowAlertDialogDefaultsToCancelableOnBackPressed() {
        var negativeClicked = false
        val options =
            DialogOptions(
                title = "Title",
                message = "Message",
                onNegativeBtnClick = { negativeClicked = true },
            )
        val dialog = DialogUtil.showAlertDialog(activity, options)
        assertNotNull(dialog)
        dialog?.onBackPressed()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(negativeClicked)
    }

    @Test
    fun testShowAlertDialogNonCancelableDoesNotTriggerOnBackPressed() {
        var negativeClicked = false
        val options =
            DialogOptions(
                title = "Title",
                message = "Message",
                cancelable = false,
                onNegativeBtnClick = { negativeClicked = true },
            )
        val dialog = DialogUtil.showAlertDialog(activity, options)
        assertNotNull(dialog)
        dialog?.onBackPressed()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse(negativeClicked)
    }

    @Test
    fun testShowAlertDialogCancelMethodTriggersOnNegativeBtnClick() {
        var negativeClicked = false
        val options =
            DialogOptions(
                title = "Title",
                message = "Message",
                onNegativeBtnClick = { negativeClicked = true },
            )
        val dialog = DialogUtil.showAlertDialog(activity, options)
        assertNotNull(dialog)
        dialog?.cancel()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(negativeClicked)
    }

    @Test
    fun testSingleButtonDialogTriggersPositiveActionOnBackPressed() {
        var positiveClicked = false
        val dialog =
            DialogUtil.showAlertDialog(
                activity = activity,
                title = "Title",
                message = "Message",
                positiveButtonText = "OK",
                onPositiveBtnClick = { positiveClicked = true },
            )
        assertNotNull(dialog)
        dialog?.onBackPressed()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(positiveClicked)
        assertFalse(dialog!!.isShowing)
    }

    @Test
    fun testSingleButtonDialogWithNullOnCancelDoesNotTriggerPositiveActionOnBackPressed() {
        var positiveClicked = false
        val options =
            DialogOptions(
                title = "Title",
                message = "Message",
                positiveButtonText = "Settings",
                onPositiveBtnClick = { positiveClicked = true },
                onCancel = null,
            )
        val dialog = DialogUtil.showAlertDialog(activity, options)
        assertNotNull(dialog)
        dialog?.onBackPressed()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse(positiveClicked)
        assertFalse(dialog!!.isShowing)
    }

    @Test
    fun testSecondButtonNotCancelDoesNotTriggerNegativeActionOnBackPressed() {
        var negativeClicked = false
        val options =
            DialogOptions(
                title = "Title",
                message = "Message",
                positiveButtonText = "OK",
                negativeButtonText = "Read more",
                onPositiveBtnClick = {},
                onNegativeBtnClick = { negativeClicked = true },
                onCancel = null,
            )
        val dialog = DialogUtil.showAlertDialog(activity, options)
        assertNotNull(dialog)
        dialog?.onBackPressed()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse(negativeClicked)
        assertFalse(dialog!!.isShowing)

        val dialogForClick = DialogUtil.showAlertDialog(activity, options)
        assertNotNull(dialogForClick)
        dialogForClick?.getButton(AlertDialog.BUTTON_NEGATIVE)?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(negativeClicked)
    }

    @Test
    fun testCanceledOnTouchOutsideDefaultsToFalseAndCanBeEnabled() {
        val modalDialog = DialogUtil.showAlertDialog(activity, DialogOptions(title = "Title"))
        assertNotNull(modalDialog)
        assertFalse(Shadows.shadowOf(modalDialog).isCancelableOnTouchOutside)

        val outsideCancelableDialog =
            DialogUtil.showAlertDialog(
                activity,
                DialogOptions(title = "Title", canceledOnTouchOutside = true),
            )
        assertNotNull(outsideCancelableDialog)
        assertTrue(Shadows.shadowOf(outsideCancelableDialog).isCancelableOnTouchOutside)
    }
}
