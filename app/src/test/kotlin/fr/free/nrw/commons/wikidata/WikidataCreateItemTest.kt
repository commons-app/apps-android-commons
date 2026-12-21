package fr.free.nrw.commons.wikidata

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.actions.CaptchaSolver
import fr.free.nrw.commons.wikidata.model.NewWikidataItemPayload
import fr.free.nrw.commons.wikidata.model.NewWikidataItemRequest
import fr.free.nrw.commons.wikidata.model.WbCreateEntityResponse
import fr.free.nrw.commons.wikidata.mwapi.MwException
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import fr.free.nrw.commons.wikidata.mwapi.MwServiceError
import io.reactivex.Observable
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.adapter.rxjava2.RxJava2CallAdapterFactory
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Unit and MockWebServer tests for Wikidata item creation (`wbeditentity&new=item`). */
class WikidataCreateItemTest {
    private val gson = Gson()

    private val sampleRequest =
        NewWikidataItemRequest(
            label = "Orb theatre",
            description = "theatre in Shibuya",
            languageCode = "en",
            instanceOfQid = "Q24354",
            latitude = 35.658,
            longitude = 139.7016,
        )

    @Test
    fun `payload encodes label, description, P31, and P625 with 1e-4 precision`() {
        val json = gson.toJson(NewWikidataItemPayload.fromRequest(sampleRequest))
        val root = JsonParser.parseString(json).asJsonObject

        val enLabel = root.getAsJsonObject("labels").getAsJsonObject("en")
        assertEquals("en", enLabel.get("language").asString)
        assertEquals("Orb theatre", enLabel.get("value").asString)

        val enDesc = root.getAsJsonObject("descriptions").getAsJsonObject("en")
        assertEquals("en", enDesc.get("language").asString)
        assertEquals("theatre in Shibuya", enDesc.get("value").asString)

        val claims = root.getAsJsonObject("claims")
        val p31Snak = claims.getAsJsonArray("P31")[0].asJsonObject.getAsJsonObject("mainsnak")
        assertEquals("value", p31Snak.get("snaktype").asString)
        assertEquals("P31", p31Snak.get("property").asString)
        val p31DataValue = p31Snak.getAsJsonObject("datavalue")
        assertEquals("wikibase-entityid", p31DataValue.get("type").asString)
        assertEquals("item", p31DataValue.getAsJsonObject("value").get("entity-type").asString)
        assertEquals("Q24354", p31DataValue.getAsJsonObject("value").get("id").asString)

        val p625Snak = claims.getAsJsonArray("P625")[0].asJsonObject.getAsJsonObject("mainsnak")
        assertEquals("P625", p625Snak.get("property").asString)
        val p625DataValue = p625Snak.getAsJsonObject("datavalue")
        assertEquals("globecoordinate", p625DataValue.get("type").asString)
        val coords = p625DataValue.getAsJsonObject("value")
        assertEquals(35.658, coords.get("latitude").asDouble, 1e-9)
        assertEquals(139.7016, coords.get("longitude").asDouble, 1e-9)
        assertEquals(1e-4, coords.get("precision").asDouble, 1e-12)
        assertEquals("http://www.wikidata.org/entity/Q2", coords.get("globe").asString)
    }

    @Test
    fun `payload rounds coordinates to 1e-4 precision`() {
        val request = sampleRequest.copy(latitude = 35.64983561495895, longitude = 139.70168)
        val json = gson.toJson(NewWikidataItemPayload.fromRequest(request))
        val root = JsonParser.parseString(json).asJsonObject
        val coords =
            root
                .getAsJsonObject("claims")
                .getAsJsonArray("P625")[0]
                .asJsonObject
                .getAsJsonObject("mainsnak")
                .getAsJsonObject("datavalue")
                .getAsJsonObject("value")

        assertEquals("35.6498", coords.get("latitude").asString)
        assertEquals("139.7017", coords.get("longitude").asString)
        assertEquals(-12.3457, NewWikidataItemPayload.roundCoordinate(-12.34567), 0.0)
    }

    @Test
    fun `payload omits blank description`() {
        val request = sampleRequest.copy(description = "   ")
        val json = gson.toJson(NewWikidataItemPayload.fromRequest(request))
        val root = JsonParser.parseString(json).asJsonObject
        assertFalse(root.getAsJsonObject("descriptions").has("en"))
        assertEquals(0, root.getAsJsonObject("descriptions").size())
    }

    @Test
    fun `createItem parses QID and sends token, summary, tags, and payload`() {
        MockWebServer().use { server ->
            var recordedBody = ""
            server.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        when (request.requestUrl?.queryParameter("action")) {
                            "query" -> MockResponse().setBody("""{"query":{"tokens":{"csrftoken":"csrf+\\"}}}""")
                            "wbeditentity" -> {
                                assertEquals("item", request.requestUrl?.queryParameter("new"))
                                recordedBody = request.body.readUtf8()
                                MockResponse().setBody("""{"entity":{"id":"Q987654","type":"item"},"success":1}""")
                            }
                            else -> MockResponse().setResponseCode(404)
                        }
                }
            val api = createApi(server)
            val service = WikidataEditService(mock(), null, mock(), mock(), WikidataClient(api, gson, mock()), mock())

            val qid = service.createItem(sampleRequest)

            assertEquals("Q987654", qid)
            val formFields = parseFormBody(recordedBody)
            assertEquals("csrf+\\", formFields["token"])
            assertEquals(WikidataEditService.COMMONS_APP_TAG, formFields["tags"])
            assertEquals(WikidataEditService.CREATE_ITEM_SUMMARY, formFields["summary"])
            val sentPayload = JsonParser.parseString(formFields["data"]).asJsonObject
            assertTrue(sentPayload.getAsJsonObject("claims").has("P31"))
            assertTrue(sentPayload.getAsJsonObject("claims").has("P625"))
        }
    }

    @Test
    fun `createItem fails when server omits entity id or success flag`() {
        MockWebServer().use { server ->
            server.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        when (request.requestUrl?.queryParameter("action")) {
                            "query" -> MockResponse().setBody("""{"query":{"tokens":{"csrftoken":"tok"}}}""")
                            "wbeditentity" -> MockResponse().setBody("""{"success":0,"entity":{}}""")
                            else -> MockResponse().setResponseCode(404)
                        }
                }
            val client = WikidataClient(createApi(server), gson, mock())

            client
                .createItem(sampleRequest, "tag", "summary")
                .test()
                .assertError(IOException::class.java)
        }
    }

    @Test
    fun `createItem retries once with solved hCaptcha token`() {
        val api: WikidataInterface = mock()
        val tokenResponse = gson.fromJson("""{"query":{"tokens":{"csrftoken":"tok"}}}""", MwQueryResponse::class.java)
        whenever(api.getCsrfToken()).thenReturn(Observable.just(tokenResponse))
        val captchaError =
            gson.fromJson(
                """{"code":"captcha","data":{"captcha":{"type":"hcaptcha","key":"site-key"}}}""",
                MwServiceError::class.java,
            )
        val successResponse =
            gson.fromJson("""{"entity":{"id":"Q111222"},"success":1}""", WbCreateEntityResponse::class.java)
        val payloadJson = gson.toJson(NewWikidataItemPayload.fromRequest(sampleRequest))
        whenever(api.postCreateItem("tok", payloadJson, "summary", "tag", null))
            .thenReturn(Observable.error(MwException(captchaError, null)))
        whenever(api.postCreateItem("tok", payloadJson, "summary", "tag", "solved-word"))
            .thenReturn(Observable.just(successResponse))

        val solver: CaptchaSolver = mock()
        whenever(solver.solve("site-key")).thenReturn("solved-word")

        val qid = WikidataClient(api, gson, solver).createItem(sampleRequest, "tag", "summary").blockingSingle()
        assertEquals("Q111222", qid)
    }

    private fun createApi(server: MockWebServer): WikidataInterface =
        Retrofit
            .Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create(gson))
            .addCallAdapterFactory(RxJava2CallAdapterFactory.create())
            .build()
            .create(WikidataInterface::class.java)

    private fun parseFormBody(body: String): Map<String, String> =
        body
            .split("&")
            .filter { it.isNotEmpty() }
            .associate { pair ->
                val (key, value) = pair.split("=", limit = 2)
                URLDecoder.decode(key, StandardCharsets.UTF_8.name()) to
                    URLDecoder.decode(value, StandardCharsets.UTF_8.name())
            }
}
