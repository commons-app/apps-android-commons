package fr.free.nrw.commons.upload

import android.content.Context
import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.spy
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.Contribution.Companion.STATE_FAILED
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class FailedUploadsFragmentTest {
    private lateinit var context: Context
    private lateinit var presenter: PendingUploadsPresenter
    private lateinit var fragment: FailedUploadsFragment

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        presenter = mock()
        fragment = spy(FailedUploadsFragment())
        doReturn(context).whenever(fragment).context
        fragment.pendingUploadsPresenter = presenter
    }

    @Test
    fun `retrying one upload shows a message and restarts it`() {
        val contribution = mock<Contribution>()

        fragment.restartUpload(contribution)

        assertEquals(context.getString(R.string.retrying_upload), ShadowToast.getTextOfLatestToast())
        verify(presenter).restartUpload(eq(contribution), eq(context), any())
    }

    @Test
    fun `retrying all uploads shows a message and restarts them`() {
        fragment.restartUploads()

        assertEquals(context.getString(R.string.retrying_failed_uploads), ShadowToast.getTextOfLatestToast())
        verify(presenter).restartUploadsWithState(eq(STATE_FAILED), any(), any())
    }

    @Test
    fun `retrying one upload without internet says so and does not restart it`() {
        goOffline()
        val contribution = mock<Contribution>()

        fragment.restartUpload(contribution)

        assertEquals(context.getString(R.string.retry_could_not_connect), ShadowToast.getTextOfLatestToast())
        verify(presenter, never()).restartUpload(any(), any(), any())
    }

    @Test
    fun `retrying all uploads without internet says so and does not restart them`() {
        goOffline()

        fragment.restartUploads()

        assertEquals(context.getString(R.string.retry_could_not_connect), ShadowToast.getTextOfLatestToast())
        verify(presenter, never()).restartUploadsWithState(any(), any(), any())
    }

    @Test
    fun `retrying one upload that cannot reach Commons says so`() {
        val contribution = mock<Contribution>()
        val onCannotConnect = argumentCaptor<() -> Unit>()

        fragment.restartUpload(contribution)
        verify(presenter).restartUpload(eq(contribution), any(), onCannotConnect.capture())
        onCannotConnect.firstValue()

        assertEquals(context.getString(R.string.retry_could_not_connect), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `retrying all uploads that cannot reach Commons says so`() {
        val onCannotConnect = argumentCaptor<() -> Unit>()

        fragment.restartUploads()
        verify(presenter).restartUploadsWithState(eq(STATE_FAILED), any(), onCannotConnect.capture())
        onCannotConnect.firstValue()

        assertEquals(context.getString(R.string.retry_could_not_connect), ShadowToast.getTextOfLatestToast())
    }

    private fun goOffline() {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(connectivity).setActiveNetworkInfo(null)
    }
}
