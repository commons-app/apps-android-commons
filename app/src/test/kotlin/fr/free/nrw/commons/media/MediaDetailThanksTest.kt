package fr.free.nrw.commons.media

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.actions.ThanksClient
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import io.reactivex.Observable
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowToast
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class MediaDetailThanksTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        OkHttpConnectionFactory.CLIENT = createTestClient()
        SoLoader.setInTestMode()
        Fresco.initialize(context)
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
    }

    @After
    fun tearDown() {
        RxJavaPlugins.reset()
        RxAndroidPlugins.reset()
    }

    @Test
    fun `a failed thanks request shows the failure message`() {
        val media = Media(filename = "File:Example.jpg", user = "Uploader")
        val revision = mock<MwQueryPage.Revision>()
        val client = mock<ThanksClient>()
        whenever(revision.revisionId()).thenReturn(1)
        whenever(client.thank(1)).thenReturn(Observable.error(IOException()))
        val fragment = MediaDetailFragment()
        Whitebox.setInternalState(fragment, "media", media)
        fragment.thanksClient = client

        fragment.sendThanks(context, revision)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            context.getString(R.string.send_thank_failure_message, "Uploader"),
            ShadowToast.getTextOfLatestToast().toString(),
        )
    }
}
