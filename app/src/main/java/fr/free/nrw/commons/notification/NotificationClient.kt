package fr.free.nrw.commons.notification

import com.google.gson.JsonParseException
import fr.free.nrw.commons.auth.csrf.CsrfTokenClient
import fr.free.nrw.commons.auth.csrf.InvalidLoginTokenException
import fr.free.nrw.commons.di.NetworkingModule
import fr.free.nrw.commons.notification.models.Notification
import fr.free.nrw.commons.notification.models.NotificationType
import fr.free.nrw.commons.utils.DateUtil
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import io.reactivex.Observable
import io.reactivex.Single
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import fr.free.nrw.commons.wikidata.model.notifications.Notification as WikimediaNotification

private const val NOTIFICATION_WIKIS = "wikidatawiki|commonswiki|enwiki"
private const val COMMONS_WIKI = "commonswiki"
private const val THANK_TYPE = "edit-thank"
private const val MAX_REVISIONS_PER_REQUEST = 50

@Singleton
class NotificationClient
    @Inject
    constructor(
        @param:Named(NetworkingModule.NAMED_COMMONS_CSRF) private val csrfTokenClient: CsrfTokenClient,
        private val service: NotificationInterface,
    ) {
        fun getNotifications(archived: Boolean): Single<List<Notification>> =
            service
                .getAllNotifications(
                    wikiList = NOTIFICATION_WIKIS,
                    filter = if (archived) "read" else "!read",
                    continueStr = null,
                ).map {
                    it.query()?.notifications()?.list() ?: emptyList()
                }.flatMap {
                    // Echo lists the oldest first, show the newest first
                    Observable.fromIterable(it.sortedByDescending(WikimediaNotification::getTimestamp))
                }.map {
                    it.toCommonsNotification()
                }.toList()

        /**
         * Adds the file and its thumbnail to the thanks for an upload. Everything else stays as it is,
         * also when the request fails.
         */
        fun addThankedFiles(notifications: List<Notification>): Single<List<Notification>> =
            getThankedUploads(notifications).map { uploads ->
                notifications.map { notification ->
                    uploads[notification.thankedRevision]?.let { upload ->
                        notification.copy(
                            iconUrl = upload.imageInfo()?.getThumbUrl() ?: "",
                            thankedFile = upload.title(),
                        )
                    } ?: notification
                }
            }

        /**
         * Finds which thanks are for uploading a file. Thanks for other edits are left out.
         * The thank itself does not say, so this looks at the thanked revisions: the one which
         * created a file page is the upload.
         *
         * @return the file pages, by thanked revision
         */
        private fun getThankedUploads(notifications: List<Notification>): Single<Map<Long, MwQueryPage>> {
            val revisionIds = notifications.mapNotNull { it.thankedRevision }.distinct()
            return Observable
                .fromIterable(revisionIds.chunked(MAX_REVISIONS_PER_REQUEST))
                .concatMap { ids ->
                    service
                        .getRevisions(ids.joinToString("|"))
                        .map { response -> response.query()?.pages() ?: emptyList() }
                        .map { pages -> pages.filter { it.imageInfo() != null } }
                        .onErrorReturn { throwable ->
                            Timber.e(throwable, "Failed to load the thanked revisions")
                            emptyList()
                        }
                }.flatMapIterable { it }
                .toList()
                .map { pages ->
                    pages
                        .flatMap { page ->
                            page
                                .revisions()
                                .orEmpty()
                                .filter { it.isPageCreation() }
                                .map { it.revisionId() to page }
                        }.toMap()
                }
        }

        /**
         * Unread count across Commons, Wikidata, and English Wikipedia.
         * Echo answers this with one request and reports at most 100, which means 100 or more.
         */
        fun getUnreadCount(): Single<Int> =
            service
                .getUnreadNotificationCount(wikiList = NOTIFICATION_WIKIS)
                .map { response ->
                    response?.query()?.notifications()?.rawCount() ?: 0
                }.first(0)

        fun markNotificationAsRead(
            notificationId: String?,
            wiki: String,
        ): Observable<Boolean> =
            executeWithToken(false, "Failed to mark the notification as read") { token ->
                service
                    .markRead(
                        token = token,
                        readList = notificationId,
                        unreadList = "",
                        wikis = wiki,
                    ).map(MwQueryResponse::success)
            }

        private fun <T> executeWithToken(
            fallback: T,
            errorMessage: String,
            block: (String) -> Observable<T>,
        ): Observable<T> =
            try {
                block(csrfTokenClient.getTokenBlocking())
            } catch (e: InvalidLoginTokenException) {
                Observable.error(e)
            } catch (e: IOException) {
                Timber.e(e, errorMessage)
                Observable.just(fallback)
            } catch (e: JsonParseException) {
                Timber.e(e, errorMessage)
                Observable.just(fallback)
            } catch (e: ExecutionException) {
                Timber.e(e, errorMessage)
                Observable.just(fallback)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                Timber.e(e, errorMessage)
                Observable.just(fallback)
            } catch (e: IllegalArgumentException) {
                Timber.e(e, errorMessage)
                Observable.just(fallback)
            } catch (e: IllegalStateException) {
                Timber.e(e, errorMessage)
                Observable.just(fallback)
            }

        private fun WikimediaNotification.isCommonsThank() = type() == THANK_TYPE && commonsWiki() == COMMONS_WIKI

        private fun WikimediaNotification.commonsWiki() = wiki().ifEmpty { COMMONS_WIKI }

        private fun WikimediaNotification.toCommonsNotification(): Notification {
            val notificationText = contents?.compactHeader ?: ""
            val notificationType =
                if (notificationText.contains("Sent you an email", ignoreCase = true)) {
                    NotificationType.EMAIL
                } else {
                    NotificationType.UNKNOWN
                }

            return Notification(
                notificationType = notificationType,
                notificationText = notificationText,
                date = DateUtil.getMonthOnlyDateString(getTimestamp()),
                link = contents?.links?.getPrimary()?.url ?: "",
                iconUrl = "",
                notificationId = id().toString(),
                wiki = commonsWiki(),
                thankedRevision = revisionId().takeIf { isCommonsThank() },
            )
        }
    }
