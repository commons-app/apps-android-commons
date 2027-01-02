package fr.free.nrw.commons.nearby.fragments

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.mock
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.BottomSheetDetailsBinding
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.Sitelinks
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class NearbyPlaceSheetStreetAddressTest {
    private lateinit var activity: Activity
    private lateinit var binding: BottomSheetDetailsBinding
    private lateinit var sheet: NearbyPlaceSheet

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setTheme(R.style.LightAppTheme)
        binding = BottomSheetDetailsBinding.inflate(LayoutInflater.from(activity))
        sheet = NearbyPlaceSheet(binding, isDepictsPickerMode = false, callbacks = mock())
    }

    @Test
    fun streetAddressIsShownWhenPresentAndHiddenWhenMissing() {
        sheet.bind(createPlace(streetAddress = "Unter den Linden 1"))
        assertEquals(View.VISIBLE, binding.streetAddress.visibility)
        assertEquals("Unter den Linden 1", binding.streetAddress.text.toString())

        sheet.bind(createPlace(streetAddress = null))
        assertEquals(View.GONE, binding.streetAddress.visibility)
        assertEquals("", binding.streetAddress.text.toString())
    }

    @Test
    fun longPressCopiesStreetAddressToClipboard() {
        sheet.bind(createPlace(streetAddress = "Baker Street 221B"))

        binding.streetAddress.performLongClick()

        val clipboard =
            ApplicationProvider
                .getApplicationContext<Context>()
                .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            "Baker Street 221B",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
    }

    @Test
    fun tapOpensMapIntentWithStreetAddress() {
        val packageManager = shadowOf(activity.packageManager)
        val mapComponent = android.content.ComponentName("com.example.maps", "com.example.maps.MapsActivity")
        packageManager.addActivityIfNotPresent(mapComponent)
        val filter =
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("geo")
            }
        packageManager.addIntentFilterForActivity(mapComponent, filter)

        sheet.bind(createPlace(streetAddress = "Baker Street 221B"))
        binding.streetAddress.performClick()

        val startedIntent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, startedIntent.action)
        assertEquals(Uri.parse("geo:0,0?q=Baker%20Street%20221B"), startedIntent.data)
    }

    private fun createPlace(streetAddress: String?): Place =
        Place().apply {
            name = "Test Place"
            distance = "100m"
            longDescription = "Test description"
            pic = ""
            siteLinks =
                Sitelinks
                    .Builder()
                    .setWikidataLink("")
                    .setWikipediaLink("")
                    .setCommonsLink("")
                    .build()
            setLabel(Label.UNKNOWN)
            setStreetAddress(streetAddress)
        }
}
