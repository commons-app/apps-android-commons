package fr.free.nrw.commons.notification

import fr.free.nrw.commons.notification.models.Notification
import io.reactivex.Observable
import io.reactivex.Single
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Created by root on 19.12.2017.
 */
@Singleton
class NotificationController
    @Inject
    constructor(
        private val notificationClient: NotificationClient,
    ) {
        fun getNotifications(archived: Boolean): Single<List<Notification>> =
            notificationClient.getNotifications(archived)

        /** Adds the file and its thumbnail to the thanks for an upload. */
        fun addThankedFiles(notifications: List<Notification>): Single<List<Notification>> =
            notificationClient.addThankedFiles(notifications)

        /**
         * Unread count for the contributions badge. Echo caps the value at 100.
         */
        fun getUnreadCount(): Single<Int> = notificationClient.getUnreadCount()

        fun markAsRead(notification: Notification): Observable<Boolean> =
            notificationClient.markNotificationAsRead(notification.notificationId, notification.wiki)
    }
