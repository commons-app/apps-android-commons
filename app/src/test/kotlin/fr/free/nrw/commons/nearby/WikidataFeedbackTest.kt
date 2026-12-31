package fr.free.nrw.commons.nearby

import android.content.Intent
import android.view.View
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import io.reactivex.Scheduler
import io.reactivex.Single
import io.reactivex.functions.Function
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.TestScheduler
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.osmdroid.util.GeoPoint
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class WikidataFeedbackTest {
    private val pageEditHelper: PageEditHelper = mock()
    private val scheduler = TestScheduler()
    private var previousIoHandler: Function<in Scheduler, out Scheduler>? = null
    private var previousClient: OkHttpClient? = null
    private lateinit var activity: WikidataFeedback

    @Before
    fun setUp() {
        previousIoHandler = RxJavaPlugins.getIoSchedulerHandler()
        RxJavaPlugins.setIoSchedulerHandler { scheduler }
        previousClient = OkHttpConnectionFactory.CLIENT
        OkHttpConnectionFactory.CLIENT = createTestClient()
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), WikidataFeedback::class.java)
                .putExtra("place", "Example place")
                .putExtra("qid", "Q42")
                .putExtra("lat", 12.5)
                .putExtra("lng", 34.5)
        activity = Robolectric.buildActivity(WikidataFeedback::class.java, intent).create().get()
        activity.pageEditHelper = pageEditHelper
    }

    @After
    fun restoreTestDependencies() {
        RxJavaPlugins.setIoSchedulerHandler(previousIoHandler)
        OkHttpConnectionFactory.CLIENT = previousClient
    }

    @Test
    fun submitWithoutAnOptionShowsWarning() {
        activity.findViewById<View>(R.id.appCompatButton).performClick()
        scheduler.triggerActions()

        assertEquals(activity.getString(R.string.warning_for_no_option_selected), ShadowToast.getTextOfLatestToast())
        assertFalse(activity.isFinishing)
        verifyNoInteractions(pageEditHelper)
    }

    @Test
    fun otherProblemRequiresDetailsAndSubmitsThemWhenProvided() {
        val options = activity.findViewById<RadioGroup>(R.id.radioGroup)
        val details = activity.findViewById<EditText>(R.id.detailsEditText)
        val submit = activity.findViewById<View>(R.id.appCompatButton)
        assertFalse(details.isEnabled)
        options.check(R.id.radioButton3)
        assertTrue(details.isEnabled)

        submit.performClick()
        scheduler.triggerActions()

        assertEquals(activity.getString(R.string.please_enter_some_comments), ShadowToast.getTextOfLatestToast())
        assertFalse(activity.isFinishing)
        verifyNoInteractions(pageEditHelper)

        val title = activity.getString(R.string.talk) + ":Q42"
        val reason = activity.getString(R.string.other_problem_or_information_please_explain_below)
        whenever(pageEditHelper.makePageEdit(activity, title, reason, "More details", 12.5, 34.5))
            .thenReturn(Single.just(true))
        details.setText("More details")

        submit.performClick()
        scheduler.triggerActions()

        verify(pageEditHelper).makePageEdit(activity, title, reason, "More details", 12.5, 34.5)
        assertEquals(View.NO_ID, options.checkedRadioButtonId)
        assertTrue(details.text.isEmpty())
        assertTrue(activity.isFinishing)
    }

    @Test
    fun movedOptionShowsMapAndSubmitsPinpointedCoordinates() {
        val options = activity.findViewById<RadioGroup>(R.id.radioGroup)
        val mapContainer = activity.findViewById<View>(R.id.movedMapContainer)
        val details = activity.findViewById<EditText>(R.id.detailsEditText)
        val coordsText = activity.findViewById<TextView>(R.id.selectedCoordinatesText)
        val submit = activity.findViewById<View>(R.id.appCompatButton)

        assertEquals(View.GONE, mapContainer.visibility)
        options.check(R.id.radioButton2)
        assertEquals(View.VISIBLE, mapContainer.visibility)
        assertTrue(details.isEnabled)

        activity.onMovedLocationTapped(GeoPoint(12.6, 34.6))
        assertEquals(
            activity.getString(R.string.nearby_report_new_coordinates, "12.60000, 34.60000"),
            coordsText.text.toString(),
        )

        val title = activity.getString(R.string.talk) + ":Q42"
        val reason = activity.getString(R.string.is_at_a_different_place_wikidata, "Example place")
        val expectedDetails = "Moved across street\nNew location: 12.60000, 34.60000"
        whenever(pageEditHelper.makePageEdit(activity, title, reason, expectedDetails, 12.5, 34.5))
            .thenReturn(Single.just(true))
        details.setText("Moved across street")

        submit.performClick()
        scheduler.triggerActions()

        verify(pageEditHelper).makePageEdit(activity, title, reason, expectedDetails, 12.5, 34.5)
        assertTrue(activity.isFinishing)
    }
}
