package fr.free.nrw.commons.coordinates

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import fr.free.nrw.commons.BuildConfig
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.actions.PageEditClient
import fr.free.nrw.commons.notification.NotificationHelper
import fr.free.nrw.commons.notification.NotificationHelper.Companion.NOTIFICATION_EDIT_COORDINATES
import fr.free.nrw.commons.utils.ViewUtilWrapper
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import org.apache.commons.lang3.StringUtils
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Named

private const val SECOND_SECTION_OPENING_MARKER = 3

data class CoordinatesInfo(
    val latitude: String,
    val longitude: String,
    val accuracy: String,
)

/**
 * Updates media coordinates and displays a notification with the edit result.
 */
class CoordinateEditHelper
    @Inject
    constructor(
        private val notificationHelper: NotificationHelper,
        @param:Named("commons-page-edit") private val pageEditClient: PageEditClient,
        private val viewUtil: ViewUtilWrapper,
    ) {
        /**
         * Public interface to edit coordinates
         * @param context to be added
         * @param media to be added
         * @param latitude to be added
         * @param longitude to be added
         * @param accuracy to be added
         * @return Single<Boolean>
         */
        fun makeCoordinatesEdit(
            context: Context,
            media: Media,
            latitude: String,
            longitude: String,
            accuracy: String,
        ): Single<Boolean>? {
            val coordinatesInfo = CoordinatesInfo(latitude, longitude, accuracy)
            viewUtil.showShortToast(
                context,
                context.getString(R.string.coordinates_edit_helper_make_edit_toast),
            )
            return addCoordinates(media, latitude, longitude, accuracy)
                .flatMapSingle { result ->
                    Single.just(showCoordinatesEditNotification(context, media, coordinatesInfo, result))
                }.firstOrError()
        }

        /**
         * Replaces new coordinates
         * @param media to be added
         * @param latitude to be added
         * @param longitude to be added
         * @param accuracy to be added
         * @return Observable<Boolean>
         */
        private fun addCoordinates(
            media: Media,
            latitude: String,
            longitude: String,
            accuracy: String,
        ): Observable<Boolean> {
            Timber.d("thread is coordinates adding %s", Thread.currentThread().name)
            val summary = "Adding Coordinates"

            val buffer = StringBuilder()

            val page =
                media.filename?.let {
                    pageEditClient
                        .getCurrentPage(it)
                        .subscribeOn(Schedulers.io())
                        .blockingGet()
                }

            buffer
                .append("\n{{Location|")
                .append(latitude)
                .append("|")
                .append(longitude)
                .append("|")
                .append(accuracy)
                .append("}}")

            val editedLocation = buffer.toString()
            val appendText = getFormattedWikiText(page!!.text, editedLocation)

            return pageEditClient.editFromRevision(media.filename!!, appendText, summary, page.revisionId)
        }

        /**
         * Helps to get formatted wikitext with upgraded location
         * @param wikiText current wikitext
         * @param editedLocation new location
         * @return String
         */
        private fun getFormattedWikiText(
            wikiText: String,
            editedLocation: String,
        ): String {
            val locationStart = LOCATION_TEMPLATE.find(wikiText)?.range?.first
            if (wikiText.contains("filedesc") && locationStart != null) {
                val fromLocationToEnd = wikiText.substring(locationStart)
                val firstHalf = wikiText.substring(0, locationStart)
                val lastHalf = fromLocationToEnd.substring(fromLocationToEnd.indexOf("}}") + 2)

                val startOfSecondSection = StringUtils.ordinalIndexOf(wikiText, "==", SECOND_SECTION_OPENING_MARKER)
                val buffer = StringBuilder()
                if (wikiText[locationStart - 1] == '\n') {
                    buffer.append(editedLocation.substring(1))
                } else {
                    buffer.append(editedLocation)
                }
                if (startOfSecondSection != -1 && wikiText[startOfSecondSection - 1] != '\n') {
                    buffer.append("\n")
                }

                return firstHalf + buffer + lastHalf
            }
            if (wikiText.contains("filedesc")) {
                val startOfSecondSection = StringUtils.ordinalIndexOf(wikiText, "==", SECOND_SECTION_OPENING_MARKER)

                if (startOfSecondSection != -1) {
                    val firstHalf = wikiText.substring(0, startOfSecondSection)
                    val lastHalf = wikiText.substring(startOfSecondSection)
                    val buffer = editedLocation.substring(1) + "\n"
                    return firstHalf + buffer + lastHalf
                }

                return wikiText + editedLocation
            }
            return "== {{int:filedesc}} ==$editedLocation$wikiText"
        }

        /**
         * Update coordinates and shows notification about coordinates update
         * @param context to be added
         * @param media to be added
         * @param coordinatesInfo object containing latitude, longitude, and accuracy
         * @param result to be added
         * @return boolean
         */
        private fun showCoordinatesEditNotification(
            context: Context,
            media: Media,
            coordinatesInfo: CoordinatesInfo,
            result: Boolean,
        ): Boolean {
            val message: String
            var title = context.getString(R.string.coordinates_edit_helper_show_edit_title)

            if (result) {
                media.coordinates =
                    fr.free.nrw.commons.location.LatLng(
                        coordinatesInfo.latitude.toDouble(),
                        coordinatesInfo.longitude.toDouble(),
                        coordinatesInfo.accuracy.toFloat(),
                    )
                title += ": " + context.getString(R.string.coordinates_edit_helper_show_edit_title_success)
                message =
                    context.getString(
                        R.string.coordinates_edit_helper_show_edit_message,
                        media.coordinates.toString(),
                    )
            } else {
                title += ": " + context.getString(R.string.coordinates_edit_helper_show_edit_title)
                message = context.getString(R.string.coordinates_edit_helper_edit_message_else)
            }

            val urlForFile = BuildConfig.COMMONS_URL + "/wiki/" + media.filename
            val browserIntent = Intent(Intent.ACTION_VIEW, urlForFile.toUri())
            notificationHelper.showNotification(
                context,
                title,
                message,
                NOTIFICATION_EDIT_COORDINATES,
                browserIntent,
            )
            return result
        }
    }

// {{Location|...}}, also with a lowercase first letter and the older {{Location dec|...}},
// but not {{Object location|...}} or the word "Location" elsewhere in the text.
private val LOCATION_TEMPLATE = Regex("""\{\{\s*[Ll]ocation(?:[ _]dec)?\s*\|""")
