package fr.free.nrw.commons.auth

import android.accounts.Account
import android.app.ProgressDialog
import android.content.Context
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.auth.login.LoginFailedException
import fr.free.nrw.commons.auth.login.LoginResult
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.kvstore.JsonKvStore
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class LoginActivityUnitTests {
    private lateinit var menuItem: MenuItem
    private lateinit var context: Context

    @Mock
    private lateinit var activity: LoginActivity

    @Mock
    private lateinit var progressDialog: ProgressDialog

    @Mock
    private lateinit var view: View

    @Mock
    private lateinit var params: ViewGroup.LayoutParams

    @Mock
    private lateinit var bundle: Bundle

    @Mock
    private lateinit var applicationKvStore: JsonKvStore

    @Mock
    private lateinit var sessionManager: SessionManager

    @Mock
    private lateinit var account: Account

    private lateinit var loginResult: LoginResult

    @Before
    fun setUp() {
        loginResult = LoginResult.Result("PASS", "user", "pass", null)
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        activity = Robolectric.buildActivity(LoginActivity::class.java).create().get()
        context = ApplicationProvider.getApplicationContext()
        menuItem = RoboMenuItem(null)
        Whitebox.setInternalState(activity, "progressDialog", progressDialog)
        Whitebox.setInternalState(activity, "applicationKvStore", applicationKvStore)
        Whitebox.setInternalState(activity, "sessionManager", sessionManager)
    }

    @Test
    @Throws(Exception::class)
    fun checkActivityNotNull() {
        Assert.assertNotNull(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testSkipLogin() {
        activity.skipLogin()
    }

    @Test
    @Throws(Exception::class)
    fun testForgotPassword() {
        activity.forgotPassword()
    }

    @Test
    @Throws(Exception::class)
    fun testOnPrivacyPolicyClicked() {
        activity.onPrivacyPolicyClicked()
    }

    @Test
    @Throws(Exception::class)
    fun testSignUp() {
        activity.signUp()
    }

    @Test
    @Throws(Exception::class)
    fun testOnPostCreate() {
        val method: Method =
            LoginActivity::class.java.getDeclaredMethod(
                "onPostCreate",
                Bundle::class.java,
            )
        method.isAccessible = true
        method.invoke(activity, bundle)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDestroy() {
        `when`(progressDialog.isShowing).thenReturn(true)
        val method: Method =
            LoginActivity::class.java.getDeclaredMethod(
                "onDestroy",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDestroyPropagatesUnexpectedException() {
        `when`(progressDialog.isShowing).thenThrow(IllegalStateException())
        val method: Method =
            LoginActivity::class.java.getDeclaredMethod(
                "onDestroy",
            )
        method.isAccessible = true
        val exception =
            Assert.assertThrows(InvocationTargetException::class.java) {
                method.invoke(activity)
            }
        Assert.assertTrue(exception.cause is IllegalStateException)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDestroyWithIllegalArgumentException() {
        `when`(progressDialog.isShowing).thenReturn(true)
        doThrow(IllegalArgumentException()).`when`(progressDialog).dismiss()
        val method: Method =
            LoginActivity::class.java.getDeclaredMethod(
                "onDestroy",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testOnLoginSuccessCaseDefault() {
        activity.onLoginSuccess(loginResult)
    }

    @Test
    @Throws(Exception::class)
    fun testOnLoginSuccess() {
        `when`(progressDialog.isShowing).thenReturn(true)
        activity.onLoginSuccess(loginResult)
    }

    @Test
    @Throws(Exception::class)
    fun testShowPasswordResetPrompt() {
        activity.showPasswordResetPrompt()
    }

    @Test
    @Throws(Exception::class)
    fun testOnResume() {
        `when`(applicationKvStore.getBoolean("firstrun", true)).thenReturn(true)
        `when`(applicationKvStore.getBoolean("login_skipped", false)).thenReturn(true)
        `when`(sessionManager.currentAccount).thenReturn(account)
        `when`(sessionManager.isUserLoggedIn).thenReturn(true)
        val method: Method =
            LoginActivity::class.java.getDeclaredMethod(
                "onResume",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testOnStart() {
        val method: Method =
            LoginActivity::class.java.getDeclaredMethod(
                "onStart",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testOnStop() {
        val method: Method =
            LoginActivity::class.java.getDeclaredMethod(
                "onStop",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testShowMessageAndCancelDialog() {
        activity.showMessageAndCancelDialog("")
    }

    @Test
    @Throws(Exception::class)
    fun testShowLoginErrorWithNullMessageShowsGenericError() {
        activity.showLoginError(LoginFailedException(null))
        Assert.assertEquals(
            context.getString(R.string.login_failed_generic),
            activity.findViewById<TextView>(R.id.error_message).text.toString(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testShowLoginErrorWithBlankMessageShowsGenericError() {
        activity.showLoginError(LoginFailedException(""))
        Assert.assertEquals(
            context.getString(R.string.login_failed_generic),
            activity.findViewById<TextView>(R.id.error_message).text.toString(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testShowLoginErrorWithServerMessageShowsServerMessage() {
        activity.showLoginError(LoginFailedException("server msg"))
        Assert.assertEquals(
            "server msg",
            activity.findViewById<TextView>(R.id.error_message).text.toString(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testShowLoginErrorWithNonLoginFailureShowsGenericError() {
        activity.showLoginError(IOException("Failed to retrieve login token"))
        Assert.assertEquals(
            context.getString(R.string.login_failed_generic),
            activity.findViewById<TextView>(R.id.error_message).text.toString(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testStartMainActivity() {
        activity.startMainActivity()
    }

    @Test
    @Throws(Exception::class)
    fun testShowMessageAndCancelDialogRes() {
        activity.showMessageAndCancelDialog(R.color.secondaryDarkColor)
    }

    @Test
    @Throws(Exception::class)
    fun testAskUserForTwoFactorAuth() {
        activity.askUserForTwoFactorAuth()
    }

    @Test
    @Throws(Exception::class)
    fun testAskUserForTwoFactorAuthWithKeyboard() {
        activity.askUserForTwoFactorAuthWithKeyboard()
    }

    @Test
    @Throws(Exception::class)
    fun testShowSuccessAndDismissDialog() {
        activity.showSuccessAndDismissDialog()
    }

    @Test
    @Throws(Exception::class)
    fun testOnOptionsItemSelectedCaseDefault() {
        activity.onOptionsItemSelected(menuItem)
    }

    @Test
    @Throws(Exception::class)
    fun testGetMenuInflater() {
        activity.menuInflater
    }

    @Test
    @Throws(Exception::class)
    fun testPerformLogin() {
        activity.performLogin()
    }

    @Test
    @Throws(Exception::class)
    fun testSetContentView() {
        activity.setContentView(view, params)
    }

    @Test
    fun testEmailCodePromptIsKeptAfterTheAppIsRestarted() {
        val first = Robolectric.buildActivity(LoginActivity::class.java).setup()
        val emailPrompt = LoginResult.EmailAuthResult("UI", "user", "pass", "code sent")
        // what the email prompt state sets on the screen and in the ViewModel
        first.get().viewModel.lastLoginResult = emailPrompt
        first.get().lastLoginResult = emailPrompt
        first.get().askUserForTwoFactorAuthWithKeyboard()

        // the app is killed in the background, then opened again with a new ViewModel
        val saved = Bundle()
        first.pause().stop().saveInstanceState(saved)
        val restored = Robolectric.buildActivity(LoginActivity::class.java).setup(saved).get()

        Assert.assertEquals(View.VISIBLE, restored.binding!!.twoFactorContainer.visibility)
        Assert.assertTrue(restored.viewModel.lastLoginResult is LoginResult.EmailAuthResult)
    }

    @Test
    fun testEmailCodePromptIsKeptAfterRotation() {
        val controller = Robolectric.buildActivity(LoginActivity::class.java).setup()
        val emailPrompt = LoginResult.EmailAuthResult("UI", "user", "pass", "code sent")
        controller.get().viewModel.lastLoginResult = emailPrompt
        controller.get().lastLoginResult = emailPrompt
        controller.get().askUserForTwoFactorAuthWithKeyboard()

        val rotated = controller.recreate().get()

        Assert.assertEquals(View.VISIBLE, rotated.binding!!.twoFactorContainer.visibility)
        Assert.assertSame(emailPrompt, rotated.viewModel.lastLoginResult)
    }

    @Test
    fun testKeyboardDoneDoesNotLogInWithEmptyCode() {
        val screen = Robolectric.buildActivity(LoginActivity::class.java).setup().get()
        val emailPrompt = LoginResult.EmailAuthResult("UI", "user", "pass", "code sent")
        screen.viewModel.lastLoginResult = emailPrompt
        screen.lastLoginResult = emailPrompt
        screen.askUserForTwoFactorAuthWithKeyboard()

        screen.binding!!.loginTwoFactor.onEditorAction(EditorInfo.IME_ACTION_DONE)
        Assert.assertNotEquals(LoginState.Loading, screen.viewModel.loginState.value)
        screen.binding!!.loginPassword.onEditorAction(EditorInfo.IME_ACTION_DONE)
        Assert.assertNotEquals(LoginState.Loading, screen.viewModel.loginState.value)

        screen.binding!!.loginTwoFactor.setText("123456")
        screen.binding!!.loginTwoFactor.onEditorAction(EditorInfo.IME_ACTION_DONE)
        Assert.assertEquals(LoginState.Loading, screen.viewModel.loginState.value)
    }
}
