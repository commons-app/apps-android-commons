package fr.free.nrw.commons.logging

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkInfo
import androidx.core.content.IntentCompat
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.utils.model.ConnectionType
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkInfo

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class CommonsLogSenderTest {
    private lateinit var activity: Activity
    private lateinit var sessionManager: SessionManager

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).create().get()
        sessionManager = mock(SessionManager::class.java)
    }

    @Test
    fun `email body reports the network type at send time`() {
        setActiveNetwork(ConnectivityManager.TYPE_WIFI)
        val sender = CommonsLogSender(sessionManager, activity)

        setActiveNetwork(ConnectivityManager.TYPE_MOBILE)
        val body = sendAndGetEmail(sender).getStringExtra(Intent.EXTRA_TEXT).orEmpty()

        assertTrue(body, body.contains("Network type: ${ConnectionType.CELLULAR}\n"))
    }

    @Test
    fun `email subject uses the user name at send time`() {
        `when`(sessionManager.userName).thenReturn("OldUser")
        val sender = CommonsLogSender(sessionManager, activity)

        `when`(sessionManager.userName).thenReturn("NewUser")
        val subject = sendAndGetEmail(sender).getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()

        assertTrue(subject, subject.contains("(NewUser)"))
    }

    private fun setActiveNetwork(type: Int) {
        val manager = activity.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val info =
            ShadowNetworkInfo.newInstance(
                NetworkInfo.DetailedState.CONNECTED,
                type,
                0,
                true,
                true,
            )
        Shadows.shadowOf(manager).setActiveNetworkInfo(info)
    }

    private fun sendAndGetEmail(sender: CommonsLogSender): Intent {
        sender.sendWithNullable(activity, null)
        val chooser = Shadows.shadowOf(activity).nextStartedActivity
        return IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
    }
}
