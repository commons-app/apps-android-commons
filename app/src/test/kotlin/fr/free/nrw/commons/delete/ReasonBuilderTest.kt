package fr.free.nrw.commons.delete

import android.content.Context
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.fileusages.GlobalFileUsage
import fr.free.nrw.commons.fileusages.GlobalFileUsagesResponse
import fr.free.nrw.commons.fileusages.GlobalPage
import fr.free.nrw.commons.fileusages.GlobalQuery
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import fr.free.nrw.commons.utils.ViewUtilWrapper
import kotlinx.coroutines.test.runTest
import media
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.api.mockito.PowerMockito
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

class ReasonBuilderTest {
    @Mock
    internal var sessionManager: SessionManager? = null

    @Mock
    internal var okHttpJsonApiClient: OkHttpJsonApiClient? = null

    @Mock
    internal var context: Context? = null

    @Mock
    internal var viewUtilWrapper: ViewUtilWrapper? = null

    @InjectMocks
    var reasonBuilder: ReasonBuilder? = null

    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.openMocks(this)
    }

    @Test
    fun forceLoginWhenAccountIsNull() {
        PowerMockito
            .`when`(context?.getString(R.string.user_not_logged_in))
            .thenReturn("Log-in expired. Please log in again.")

        val observer = reasonBuilder!!.getReason(mock(Media::class.java), "test").test().await()
        observer.assertNoErrors()
        observer.assertValue("")
        verify(sessionManager, times(1))!!.forceLogin(any(Context::class.java))
    }

    @Test
    fun getReasonForOwnUploadAppendsMetadataAndMultipleUsages() =
        runTest {
            `when`(sessionManager?.userName).thenReturn("Testuser")
            `when`(sessionManager?.doesAccountExist()).thenReturn(true)
            `when`(okHttpJsonApiClient!!.getGlobalFileUsages(anyString(), anyInt()))
                .thenReturn(globalUsagesResponse(3))

            val media = media(filename = "test_file", user = "Testuser", dateUploaded = fixedUploadDate())

            val observer =
                reasonBuilder!!
                    .getReason(media, "I uploaded it by mistake")
                    .test()
                    .await()
            observer.assertNoErrors()
            observer.assertValue(
                "I uploaded it by mistake. Uploaded by myself on 16 Sep 2024, used in at least 3 articles.",
            )
            verify(sessionManager, times(0))!!.forceLogin(any(Context::class.java))
            verify(okHttpJsonApiClient, times(1))!!.getGlobalFileUsages(anyString(), anyInt())
        }

    @Test
    fun getReasonForOwnUploadMatchesFirstLetterCaseInsensitivelyWithSingleUsage() =
        runTest {
            `when`(sessionManager?.userName).thenReturn("Testuser")
            `when`(sessionManager?.doesAccountExist()).thenReturn(true)
            `when`(okHttpJsonApiClient!!.getGlobalFileUsages(anyString(), anyInt()))
                .thenReturn(globalUsagesResponse(1))

            val media = media(filename = "test_file", user = "testuser", dateUploaded = fixedUploadDate())

            val observer =
                reasonBuilder!!
                    .getReason(media, "I uploaded it by mistake")
                    .test()
                    .await()
            observer.assertNoErrors()
            observer.assertValue(
                "I uploaded it by mistake. Uploaded by myself on 16 Sep 2024, used in at least 1 article.",
            )
        }

    @Test
    fun getReasonForOtherUserUploadIncludesUploaderNameAndAvoidsDoublePeriod() =
        runTest {
            `when`(sessionManager?.userName).thenReturn("Bob")
            `when`(sessionManager?.doesAccountExist()).thenReturn(true)
            `when`(okHttpJsonApiClient!!.getGlobalFileUsages(anyString(), anyInt()))
                .thenReturn(globalUsagesResponse(0))

            val media = media(filename = "test_file", user = "Alice", dateUploaded = fixedUploadDate())

            val observer =
                reasonBuilder!!
                    .getReason(media, "Violates copyright.")
                    .test()
                    .await()
            observer.assertNoErrors()
            observer.assertValue(
                "Violates copyright. Uploaded by Alice on 16 Sep 2024, used in 0 articles.",
            )
        }

    @Test
    fun getReasonWithoutUploadDateAndUploaderOmitsMissingFields() =
        runTest {
            `when`(sessionManager?.userName).thenReturn("Bob")
            `when`(sessionManager?.doesAccountExist()).thenReturn(true)
            `when`(okHttpJsonApiClient!!.getGlobalFileUsages(anyString(), anyInt()))
                .thenReturn(globalUsagesResponse(0))

            val media = media(filename = "test_file", user = "", dateUploaded = null)

            val observer =
                reasonBuilder!!
                    .getReason(media, "Duplicate file")
                    .test()
                    .await()
            observer.assertNoErrors()
            observer.assertValue("Duplicate file. Uploaded, used in 0 articles.")
        }

    @Test
    fun getReasonReturnsNotKnownWhenMediaOrReasonIsNull() {
        reasonBuilder!!
            .getReason(null, "reason")
            .test()
            .assertNoErrors()
            .assertValue("Not known")

        reasonBuilder!!
            .getReason(mock(Media::class.java), null)
            .test()
            .assertNoErrors()
            .assertValue("Not known")
    }

    private fun fixedUploadDate(): Date =
        Calendar
            .getInstance(TimeZone.getTimeZone("UTC"))
            .apply {
                set(2024, Calendar.SEPTEMBER, 16, 12, 0, 0)
            }.time

    private fun globalUsagesResponse(usageCount: Int): GlobalFileUsagesResponse {
        val usages =
            List(usageCount) { index ->
                GlobalFileUsage(
                    title = "Article $index",
                    wiki = "en.wikipedia.org",
                    url = "https://en.wikipedia.org/wiki/Article_$index",
                )
            }
        val page = GlobalPage(pageId = 1, nameSpace = 6, title = "File:Test.jpg", fileUsage = usages)
        return GlobalFileUsagesResponse(
            continueResponse = null,
            batchComplete = true,
            query = GlobalQuery(pages = listOf(page)),
        )
    }
}
