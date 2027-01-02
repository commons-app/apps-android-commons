package fr.free.nrw.commons

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import timber.log.Timber
import java.util.concurrent.CopyOnWriteArrayList

class InterceptorUtilsTest {
    private data class LogEntry(
        val priority: Int,
        val tag: String?,
        val message: String,
    )

    private val server = MockWebServer()
    private val logLines = mutableListOf<String>()
    private val timberLogs = CopyOnWriteArrayList<LogEntry>()
    private val testTree =
        object : Timber.DebugTree() {
            override fun log(
                priority: Int,
                tag: String?,
                message: String,
                t: Throwable?,
            ) {
                timberLogs.add(LogEntry(priority, tag, message))
            }
        }

    @Before
    fun setUp() {
        server.start()
        Timber.plant(testTree)
    }

    @After
    fun tearDown() {
        Timber.uproot(testTree)
        server.shutdown()
    }

    @Test
    fun sensitiveHeadersShouldBeRedactedInBothDirections() {
        server.enqueue(
            MockResponse()
                .addHeader("Set-Cookie", "session=secret-cookie")
                .addHeader("Content-Type", "text/plain")
                .setBody("ok"),
        )
        val interceptor =
            HttpLoggingInterceptor { logLines.add(it) }
                .apply { level = HttpLoggingInterceptor.Level.HEADERS }
                .redactSensitiveHeaders()
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

        client
            .newCall(
                Request
                    .Builder()
                    .url(server.url("/"))
                    .header("Authorization", "Bearer secret-token")
                    .header("Cookie", "session=secret-cookie")
                    .build(),
            ).execute()
            .close()

        listOf("Authorization", "Cookie", "Set-Cookie").forEach { name ->
            assertTrue("$name was not logged", logLines.any { it.startsWith("$name:") })
        }
        assertFalse(logLines.any { "secret" in it })
        assertTrue("Content-Type: text/plain" in logLines)
    }

    @Test
    fun requestUrlIsLoggedAtDebugBeforeTheCall() {
        val url = server.url("/w/api.php?action=query&titles=Test&prop=imageinfo").toString()
        var logsWhenServerReceivedRequest = emptyList<LogEntry>()
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    logsWhenServerReceivedRequest = timberLogs.toList()
                    return MockResponse().setBody("ok")
                }
            }
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(timberLoggingInterceptor(HttpLoggingInterceptor.Level.BASIC))
                .build()

        client.newCall(Request.Builder().url(url).build()).execute().close()

        val requestLog = logsWhenServerReceivedRequest.single { url in it.message }
        assertEquals(Log.DEBUG, requestLog.priority)
        assertEquals("OkHttp", requestLog.tag)
        assertEquals("--> GET $url", requestLog.message)
    }
}
