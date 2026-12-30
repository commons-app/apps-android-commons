package fr.free.nrw.commons.upload.mediaDetails

import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import fr.free.nrw.commons.upload.UploadItem
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val DATE_PICKER_TAG = "upload_date_picker"
private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

/** Dates kept inside the file. The others, from the phone or the file name, can be wrong. */
private val SOURCES_INSIDE_FILE = setOf(DateTimeWithSource.EXIF_SOURCE, DateTimeWithSource.RECORDING_SOURCE)

/**
 * Turns a time found in the file into the same day at midnight UTC, which is how the date picker
 * stores a day. Returns null when no date was found (the app uses -1 for that).
 */
internal fun toPickerDay(
    timestamp: Long?,
    timeZone: TimeZone = TimeZone.getDefault(),
): Long? {
    if (timestamp == null || timestamp < 0) {
        return null
    }
    val local = Calendar.getInstance(timeZone).apply { timeInMillis = timestamp }
    return Calendar
        .getInstance(UTC)
        .apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
}

/**
 * Turns a day picked in the Date field (midnight UTC) into that same day at local midnight, so
 * the file page gets the day the user picked in any time zone.
 */
internal fun pickedDayToDate(
    day: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): Date {
    val picked = Calendar.getInstance(UTC).apply { timeInMillis = day }
    return Calendar
        .getInstance(timeZone)
        .apply {
            clear()
            set(picked.get(Calendar.YEAR), picked.get(Calendar.MONTH), picked.get(Calendar.DAY_OF_MONTH))
        }.time
}

/** Writes a day from the date picker like "1 March 2025", in the phone language. */
internal fun formatPickerDay(
    day: Long,
    locale: Locale = Locale.getDefault(),
): String =
    DateFormat
        .getDateInstance(DateFormat.LONG, locale)
        .apply { timeZone = UTC }
        .format(day)

/**
 * Shows the optional Date field of step 1, unless the date is inside the file. It holds the day
 * the user picked, else the day guessed from the phone or the file name, else it is empty with a
 * hint. Tapping the field opens a calendar where days in the future cannot be picked.
 */
internal fun FragmentUploadMediaDetailFragmentBinding.showUploadDate(
    uploadItem: UploadItem,
    fragmentManager: FragmentManager,
) {
    cvUploadDate.isVisible = uploadItem.createdTimestampSource !in SOURCES_INSIDE_FILE
    val foundDay = toPickerDay(uploadItem.createdTimestamp)

    fun show() {
        val day = uploadItem.pickedDate ?: foundDay
        uploadDateEditText.setText(day?.let { formatPickerDay(it) })
        uploadDateInputLayout.hint =
            root.context.getString(if (day == null) R.string.upload_date_hint else R.string.upload_date_label)
        uploadDateInputLayout.helperText =
            if (uploadItem.pickedDate == null && foundDay != null) {
                root.context.getString(R.string.upload_date_found)
            } else {
                null
            }
    }

    fun onPicked(picker: MaterialDatePicker<Long>) {
        picker.addOnPositiveButtonClickListener { picked ->
            uploadItem.pickedDate = picked
            show()
        }
    }

    fun openPicker() {
        if (fragmentManager.findFragmentByTag(DATE_PICKER_TAG) != null) {
            return
        }
        val picker =
            MaterialDatePicker.Builder
                .datePicker()
                .setTheme(com.google.android.material.R.style.ThemeOverlay_MaterialComponents_MaterialCalendar)
                .setTitleText(R.string.upload_date_picker_title)
                .setSelection(uploadItem.pickedDate ?: foundDay ?: MaterialDatePicker.todayInUtcMilliseconds())
                .setCalendarConstraints(
                    CalendarConstraints
                        .Builder()
                        .setEnd(MaterialDatePicker.todayInUtcMilliseconds())
                        .setValidator(DateValidatorPointBackward.now())
                        .build(),
                ).build()
        onPicked(picker)
        picker.show(fragmentManager, DATE_PICKER_TAG)
    }

    // A calendar left open when the screen was rotated still has to update the field
    @Suppress("UNCHECKED_CAST")
    (fragmentManager.findFragmentByTag(DATE_PICKER_TAG) as? MaterialDatePicker<Long>)?.let { onPicked(it) }

    show()
    uploadDateEditText.setOnClickListener { openPicker() }
    uploadDateInputLayout.setEndIconOnClickListener { openPicker() }
}
