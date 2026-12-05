package fr.free.nrw.commons.notification

import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.auth.csrf.CsrfTokenClient
import fr.free.nrw.commons.auth.csrf.InvalidLoginTokenException
import fr.free.nrw.commons.notification.models.NotificationType
import fr.free.nrw.commons.wikidata.GsonUtil
import fr.free.nrw.commons.wikidata.model.notifications.Notification
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResult
import io.reactivex.Observable
import junit.framework.TestCase.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class NotificationClientTest {
    @Mock
    private lateinit var service: NotificationInterface

    @Mock
    private lateinit var csrfTokenClient: CsrfTokenClient

    @Mock
    private lateinit var mQueryResponse: MwQueryResponse

    @Mock
    private lateinit var mQueryResult: MwQueryResult

    @Mock
    private lateinit var mQueryResultNotificationsList: MwQueryResult.NotificationList

    private lateinit var notificationClient: NotificationClient

    /**
     * initial setup, test environment
     */
    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        notificationClient = NotificationClient(csrfTokenClient, service)
    }

    /**
     * Test getNotifications
     */

    @Test
    fun getNotificationTest() {
        Mockito
            .`when`(service.getAllNotifications(anyString(), anyString(), any()))
            .thenReturn(Observable.just(mQueryResponse))
        Mockito.`when`(mQueryResponse.query()).thenReturn(mQueryResult)
        Mockito.`when`(mQueryResult.notifications()).thenReturn(mQueryResultNotificationsList)
        Mockito.`when`(mQueryResultNotificationsList.list()).thenReturn(
            listOf(
                createWikimediaNotification(
                    primaryUrl = "foo",
                    compactHeader = "header",
                    timestamp = "2024-01-22T10:12:00Z",
                    notificationId = 1234L,
                ),
            ),
        )

        val result = notificationClient.getNotifications(true).test().values()

        verify(service).getAllNotifications(
            eq("wikidatawiki|commonswiki|enwiki"),
            eq("read"),
            eq(null),
        )

        val notificationList = result.first()
        assertEquals(1, notificationList.size)

        with(notificationList.first()) {
            assertEquals(NotificationType.UNKNOWN, notificationType)
            assertEquals("header", notificationText)
            assertEquals("January 22", date)
            assertEquals("foo", link)
            assertEquals("", iconUrl)
            assertEquals("1234", notificationId)
        }
    }

    /**
     * Echo lists the oldest first, the newest is shown first
     */
    @Test
    fun newestNotificationsComeFirst() {
        mockNotifications(
            notificationJson(id = 1, type = "welcome", revisionId = null, timestamp = "2025-12-02T10:12:00Z"),
            notificationJson(id = 2, type = "welcome", revisionId = null, timestamp = "2026-11-28T10:12:00Z"),
            notificationJson(id = 3, type = "welcome", revisionId = null, timestamp = "2026-12-02T10:12:00Z"),
        )

        val notifications = notificationClient.getNotifications(false).blockingGet()

        assertEquals(listOf("3", "2", "1"), notifications.map { it.notificationId })
    }

    /**
     * A thank for an upload gets the file and its thumbnail, a thank for an edit of a file
     * and other notifications stay as they are
     */
    @Test
    fun thankForUploadGetsFileAndThumbnail() {
        mockNotifications(
            notificationJson(id = 1, type = "edit-thank", revisionId = 10),
            notificationJson(id = 2, type = "edit-thank", revisionId = 20),
            notificationJson(id = 3, type = "thank-you-edit", revisionId = 10),
            notificationJson(id = 4, type = "edit-thank", revisionId = 40, wiki = "wikidatawiki"),
            notificationJson(id = 5, type = "edit-thank", revisionId = null),
        )
        Mockito.`when`(service.getRevisions("10|20")).thenReturn(
            Observable.just(
                queryResponse(
                    """{"pages":[
                    {"pageid":1,"title":"File:Uploaded.jpg","revisions":[{"revid":10,"parentid":0}],
                     "imageinfo":[{"thumburl":"https://thumb/Uploaded.jpg"}]},
                    {"pageid":2,"title":"File:Edited.jpg","revisions":[{"revid":20,"parentid":19}],
                     "imageinfo":[{"thumburl":"https://thumb/Edited.jpg"}]}]}""",
                ),
            ),
        )

        val notifications = loadWithThankedFiles()

        assertEquals(listOf("1", "2", "3", "4", "5"), notifications.map { it.notificationId })
        assertEquals(listOf("File:Uploaded.jpg", "", "", "", ""), notifications.map { it.thankedFile })
        assertEquals(listOf("https://thumb/Uploaded.jpg", "", "", "", ""), notifications.map { it.iconUrl })
        assertEquals(List(5) { "https://diff" }, notifications.map { it.link })
        verify(service).getRevisions("10|20")
    }

    /**
     * The list does not wait for the thanked revisions
     */
    @Test
    fun notificationsAreLoadedWithoutThankedRevisions() {
        mockNotifications(notificationJson(id = 1, type = "edit-thank", revisionId = 10))

        val notification = notificationClient.getNotifications(false).blockingGet().single()

        assertEquals(10L, notification.thankedRevision)
        assertEquals("", notification.thankedFile)
        verify(service, Mockito.never()).getRevisions(anyString())
    }

    /**
     * Creating a page which is not a file is not an upload
     */
    @Test
    fun thankForCreatingOtherPageStaysAsIs() {
        mockNotifications(notificationJson(id = 1, type = "edit-thank", revisionId = 10))
        Mockito.`when`(service.getRevisions("10")).thenReturn(
            Observable.just(
                queryResponse(
                    """{"pages":[{"pageid":1,"title":"Category:New","revisions":[{"revid":10,"parentid":0}]}]}""",
                ),
            ),
        )

        val notification = loadWithThankedFiles().single()

        assertEquals("", notification.thankedFile)
        assertEquals("", notification.iconUrl)
    }

    /**
     * Test that the notifications still show when the thanked revisions can't be loaded
     */
    @Test
    fun notificationsStillShowWhenRevisionsFail() {
        mockNotifications(notificationJson(id = 1, type = "edit-thank", revisionId = 10))
        Mockito.`when`(service.getRevisions("10")).thenReturn(Observable.error(IOException("failure")))

        val notification = loadWithThankedFiles().single()

        assertEquals("1", notification.notificationId)
        assertEquals("", notification.thankedFile)
    }

    /**
     * The API takes at most 50 revisions at once
     */
    @Test
    fun revisionsAreRequestedInGroupsOfFifty() {
        mockNotifications(
            *(1L..51L).map { notificationJson(id = it, type = "edit-thank", revisionId = it) }.toTypedArray(),
        )
        Mockito.`when`(service.getRevisions(anyString())).thenReturn(Observable.just(queryResponse("{}")))

        assertEquals(51, loadWithThankedFiles().size)

        verify(service).getRevisions((1..50).joinToString("|"))
        verify(service).getRevisions("51")
    }

    /**
     * Test mark Notifications As Read
     */
    @Test
    fun markNotificationAsReadTest() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenReturn("test")
        Mockito
            .`when`(service.markRead(anyString(), anyString(), anyString(), anyString()))
            .thenReturn(Observable.just(mQueryResponse))
        Mockito.`when`(mQueryResponse.success()).thenReturn(true)
        notificationClient.markNotificationAsRead("1234", "enwiki")
        verify(service).markRead("test", "1234", "", "enwiki")
    }

    /**
     * Test that an invalid login token is reported to the subscriber
     */
    @Test
    fun markNotificationAsReadPropagatesInvalidLoginToken() {
        val invalidLoginToken = InvalidLoginTokenException("invalid")
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenThrow(invalidLoginToken)

        notificationClient.markNotificationAsRead("test", "commonswiki").test().assertError(invalidLoginToken)
    }

    /**
     * Test that any other failure is reported as unsuccessful
     */
    @Test
    fun markNotificationAsReadReturnsFalseOnOtherFailure() {
        Mockito.`when`(csrfTokenClient.getTokenBlocking()).thenThrow(IllegalStateException("failure"))

        notificationClient.markNotificationAsRead("test", "commonswiki").test().assertValue(false)
    }

    @Test
    fun getUnreadCountReadsRawCount() {
        val response = Mockito.mock(MwQueryResponse::class.java)
        val result = Mockito.mock(MwQueryResult::class.java)
        val notifications = Mockito.mock(MwQueryResult.NotificationList::class.java)

        Mockito.`when`(response.query()).thenReturn(result)
        Mockito.`when`(result.notifications()).thenReturn(notifications)
        Mockito.`when`(notifications.rawCount()).thenReturn(100)
        Mockito
            .`when`(service.getUnreadNotificationCount(anyString()))
            .thenReturn(Observable.just(response))

        assertEquals(100, notificationClient.getUnreadCount().blockingGet())
    }

    private fun loadWithThankedFiles() =
        notificationClient
            .getNotifications(false)
            .flatMap { notificationClient.addThankedFiles(it) }
            .blockingGet()

    private fun mockNotifications(vararg notifications: String) {
        Mockito
            .`when`(service.getAllNotifications(anyString(), anyString(), any()))
            .thenReturn(
                Observable.just(
                    queryResponse("""{"notifications":{"list":[${notifications.joinToString(",")}]}}"""),
                ),
            )
    }

    private fun queryResponse(query: String): MwQueryResponse =
        GsonUtil.defaultGson.fromJson("""{"query":$query}""", MwQueryResponse::class.java)

    private fun notificationJson(
        id: Long,
        type: String,
        revisionId: Long?,
        wiki: String = "commonswiki",
        timestamp: String = "2026-12-02T10:12:00Z",
    ): String {
        val revision = revisionId?.let { "\"revid\":$it," }.orEmpty()
        return """{"wiki":"$wiki","id":$id,"type":"$type",$revision
            "timestamp":{"utciso8601":"$timestamp"},
            "*":{"compactHeader":"header","links":{"primary":{"url":"https://diff"}}}}"""
    }

    @Suppress("SameParameterValue")
    private fun createWikimediaNotification(
        primaryUrl: String,
        compactHeader: String,
        timestamp: String,
        notificationId: Long,
    ) = Notification().apply {
        setId(notificationId)

        setTimestamp(Notification.Timestamp().apply { setUtciso8601(timestamp) })

        contents =
            Notification.Contents().apply {
                this.compactHeader = compactHeader

                links =
                    Notification.Links().apply {
                        setPrimary(
                            GsonUtil.defaultGson.toJsonTree(
                                Notification.Link().apply { url = primaryUrl },
                            ),
                        )
                    }
            }
    }
}
