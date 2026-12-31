package fr.free.nrw.commons.notification.models

/**
 * Created by root on 18.12.2017.
 */
data class Notification(
    var notificationType: NotificationType,
    var notificationText: String,
    var date: String,
    var link: String,
    var iconUrl: String,
    var notificationId: String,
    var wiki: String = "commonswiki",
    /** The Commons revision this notification thanks for, null for every other notification. */
    var thankedRevision: Long? = null,
    /** Title of the uploaded file this notification thanks for, empty for every other notification. */
    var thankedFile: String = "",
) {
    /** Whether both are about the same notification, even if one has no thanked file yet. */
    fun isSameAs(other: Notification) = notificationId == other.notificationId && wiki == other.wiki
}
