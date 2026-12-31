package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.mock
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import fr.free.nrw.commons.upload.UploadItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class UploadDateTest {
    private val lagos = TimeZone.getTimeZone("Africa/Lagos")
    private val utc = TimeZone.getTimeZone("UTC")
    private lateinit var context: Context
    private lateinit var binding: FragmentUploadMediaDetailFragmentBinding
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.UK)
        context = ContextThemeWrapper(ApplicationProvider.getApplicationContext<Context>(), R.style.LightAppTheme)
        binding = FragmentUploadMediaDetailFragmentBinding.inflate(LayoutInflater.from(context))
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun noDateFoundGivesNoDay() {
        assertNull(toPickerDay(null, lagos))
        assertNull(toPickerDay(-1L, lagos))
    }

    @Test
    fun dayIsTheLocalDayAtMidnightUtc() {
        // 1 March 2025, 00:30 in Lagos is still 28 February in UTC
        val justAfterMidnight = timeIn(lagos, "2025-03-01 00:30")
        val lateEvening = timeIn(lagos, "2025-03-01 23:30")

        val firstOfMarch = timeIn(utc, "2025-03-01 00:00")
        assertEquals(firstOfMarch, toPickerDay(justAfterMidnight, lagos))
        assertEquals(firstOfMarch, toPickerDay(lateEvening, lagos))
    }

    @Test
    fun pickedDayIsTheSameDayOnTheFilePageInAnyTimeZone() {
        val firstOfMarch = timeIn(utc, "2025-03-01 00:00")

        for (zone in listOf("America/New_York", "Africa/Lagos", "Pacific/Auckland")) {
            val timeZone = TimeZone.getTimeZone(zone)
            val onFilePage =
                SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
                    .apply { this.timeZone = timeZone }
                    .format(pickedDayToDate(firstOfMarch, timeZone))
            assertEquals(zone, "2025-03-01", onFilePage)
        }
    }

    @Test
    fun tappingTheFieldOpensTheCalendarWithTheAppTheme() {
        val controller = Robolectric.buildActivity(FragmentActivity::class.java)
        val activity = controller.get()
        activity.setTheme(R.style.LightAppTheme)
        controller.setup()
        val field = FragmentUploadMediaDetailFragmentBinding.inflate(activity.layoutInflater)
        field.showUploadDate(uploadItem(-1L), activity.supportFragmentManager)

        field.uploadDateEditText.performClick()
        activity.supportFragmentManager.executePendingTransactions()

        assertNotNull(activity.supportFragmentManager.findFragmentByTag("upload_date_picker"))
    }

    @Test
    fun dayIsWrittenInThePhoneLanguage() {
        val day = timeIn(utc, "2025-03-01 00:00")

        assertEquals("1 March 2025", formatPickerDay(day, Locale.UK))
        assertEquals("March 1, 2025", formatPickerDay(day, Locale.US))
    }

    @Test
    fun fieldIsHiddenUntilTheFileIsRead() {
        assertFalse(binding.cvUploadDate.isVisible)
    }

    @Test
    fun fieldIsHiddenWhenTheDateIsInsideTheFile() {
        val found = timeIn(TimeZone.getDefault(), "2025-03-01 10:00")

        for (source in listOf(DateTimeWithSource.EXIF_SOURCE, DateTimeWithSource.RECORDING_SOURCE)) {
            binding.cvUploadDate.isVisible = true

            binding.showUploadDate(uploadItem(found, source), mock<FragmentManager>())

            assertFalse(source, binding.cvUploadDate.isVisible)
        }
    }

    @Test
    fun fieldIsShownWhenTheDateIsNotInsideTheFile() {
        val found = timeIn(TimeZone.getDefault(), "2025-03-01 10:00")

        for (source in listOf(DateTimeWithSource.CP_SOURCE, DateTimeWithSource.FILENAME_SOURCE)) {
            binding.cvUploadDate.isVisible = false

            binding.showUploadDate(uploadItem(found, source), mock<FragmentManager>())

            assertTrue(source, binding.cvUploadDate.isVisible)
        }
    }

    @Test
    fun foundDateIsShownWithANote() {
        val found = timeIn(TimeZone.getDefault(), "2025-03-01 10:00")

        binding.showUploadDate(uploadItem(found, DateTimeWithSource.CP_SOURCE), mock<FragmentManager>())

        assertEquals("1 March 2025", binding.uploadDateEditText.text.toString())
        assertEquals(context.getString(R.string.upload_date_label), binding.uploadDateInputLayout.hint)
        assertEquals(context.getString(R.string.upload_date_found), binding.uploadDateInputLayout.helperText)
    }

    @Test
    fun emptyFieldAsksForTheDateWhenNoneWasFound() {
        binding.showUploadDate(uploadItem(-1L), mock<FragmentManager>())

        assertTrue(binding.cvUploadDate.isVisible)
        assertEquals("", binding.uploadDateEditText.text.toString())
        assertEquals(context.getString(R.string.upload_date_hint), binding.uploadDateInputLayout.hint)
        assertNull(binding.uploadDateInputLayout.helperText)
    }

    @Test
    fun pickedDateIsShownInsteadOfTheFoundOne() {
        val found = timeIn(TimeZone.getDefault(), "2025-03-01 10:00")
        val item = uploadItem(found, DateTimeWithSource.CP_SOURCE)
        item.pickedDate = timeIn(utc, "2024-07-14 00:00")

        binding.showUploadDate(item, mock<FragmentManager>())

        assertEquals("14 July 2024", binding.uploadDateEditText.text.toString())
        assertNull(binding.uploadDateInputLayout.helperText)
    }

    private fun uploadItem(
        createdTimestamp: Long,
        source: String = "",
    ) = UploadItem(null, "video/webm", null, null, createdTimestamp, source, null, "")

    private fun timeIn(
        timeZone: TimeZone,
        dateTime: String,
    ): Long =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
            .apply { this.timeZone = timeZone }
            .parse(dateTime)!!
            .time
}
