package fr.free.nrw.commons

import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.times
import fr.free.nrw.commons.campaigns.CampaignResponseDTO
import fr.free.nrw.commons.campaigns.CampaignConfig
import fr.free.nrw.commons.campaigns.models.Campaign
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import fr.free.nrw.commons.nearby.model.NearbyQueryParams
import fr.free.nrw.commons.upload.FileUtils
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.eq
import org.mockito.MockitoAnnotations
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.lang.Exception

class OkHttpJsonApiClientTests {
    @Mock
    lateinit var okhttpClient: OkHttpClient

    @Mock
    lateinit var wikiMediaToolforgeUrl: HttpUrl

    var sparqlQueryUrl: String = "https://www.testqparql.com"
    var campaignsUrl: String = "https://www.testcampaignsurl.com"

    @Mock
    lateinit var gson: Gson

    @Mock
    lateinit var latLng: LatLng
    private lateinit var okHttpJsonApiClient: OkHttpJsonApiClient

    @Mock
    lateinit var call: Call

    @Mock
    lateinit var response: Response

    @Mock
    lateinit var responseBody: ResponseBody

    private lateinit var mockWebServer: TestWebServer

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        mockWebServer = TestWebServer()
        mockWebServer.setUp()
        okHttpJsonApiClient = OkHttpJsonApiClient(
            okhttpClient,
            wikiMediaToolforgeUrl,
            sparqlQueryUrl,
            mockWebServer.getUrl(), //use the mock server for the campaignsUrl
            gson
        )
        Mockito.`when`(okhttpClient.newCall(any())).thenReturn(call)
        Mockito.`when`(call.execute()).thenReturn(response)
        Mockito.`when`(response.isSuccessful).thenReturn(false)
        Mockito.`when`(response.message).thenReturn("test")
        Mockito.`when`(response.body).thenReturn(responseBody)
        Mockito.`when`(responseBody.string()).thenReturn("{\"error\": \"test\"}")
    }

    @Test
    fun testGetNearbyPlacesCustomQuery() {
        try {
            okHttpJsonApiClient.getNearbyPlaces(latLng, "test", 10.0, "test")
        } catch (e: Exception) {
            assertEquals("test", e.message)
        }
        try {
            okHttpJsonApiClient.getNearbyPlaces(NearbyQueryParams.Rectangular(latLng, latLng), "test", true, "test")
        } catch (e: Exception) {
            assertEquals("test", e.message)
        }
        verify(okhttpClient, times(2)).newCall(any())
        verify(call, times(2)).execute()
    }

    @Test
    fun `nearby places query leaves out places with a picture only when asked`() {
        for (params in listOf(
            NearbyQueryParams.Rectangular(latLng, latLng, true),
            NearbyQueryParams.Radial(latLng, 10f, true),
            NearbyQueryParams.Rectangular(latLng, latLng),
        )) {
            try {
                okHttpJsonApiClient.getNearbyPlaces(params, "test", false, null)
            } catch (e: IOException) {
                assertEquals("test", e.message)
            }
        }

        val requests = argumentCaptor<Request>()
        verify(okhttpClient, times(3)).newCall(requests.capture())
        val queries = requests.allValues.map { it.url.queryParameter("query")!! }
        assertTrue(queries[0].contains("MINUS {?item wdt:P18 ?image}"))
        assertTrue(queries[1].contains("MINUS {?item wdt:P18 ?image}"))
        assertFalse(queries[2].contains("P18"))
        assertFalse(queries.any { it.contains("PICTURE_FILTER") })
    }

    @Test
    fun testGetNearbyPlaces() {
        try {
            okHttpJsonApiClient.getNearbyPlaces(latLng, "test", 10.0, null)
        } catch (e: Exception) {
            assertEquals("test", e.message)
        }
        try {
            okHttpJsonApiClient.getNearbyPlaces(
                NearbyQueryParams.Rectangular(latLng, latLng),
                "test",
                true,
                null
            )
        } catch (e: Exception) {
            assertEquals("test", e.message)
        }
        try {
            okHttpJsonApiClient.getNearbyPlaces(
                NearbyQueryParams.Radial(latLng, 10f),
                "test",
                true,
                null
            )
        } catch (e: Exception) {
            assertEquals("test", e.message)
        }
        verify(okhttpClient, times(3)).newCall(any())
        verify(call, times(3)).execute()
    }

    @Test
    fun testGetCampaignsWithData() {
        //loads the json response from resources
        val jsonResponse = loadJsonFromResource("campaigns_response_with_data.json")

        //mocks the succesfull response chain
        Mockito.`when`(response.isSuccessful).thenReturn(true)
        Mockito.`when`(response.message).thenReturn("OK")
        Mockito.`when`(response.body).thenReturn(responseBody)
        Mockito.`when`(responseBody.string()).thenReturn(jsonResponse)

        val campaignResponse = CampaignResponseDTO().apply {
            campaignConfig = CampaignConfig().apply {
                showOnlyLiveCampaigns = false
                sortBy = "startDate"
            }
            campaigns = listOf(
                Campaign().apply {
                    title = "Wiki Loves Monuments"
                    isWLMCampaign = true
                },
                Campaign().apply {
                    title = "Wiki Loves Nature"
                    isWLMCampaign = false
                }
            )
        }

        //any() for the string argument and eq() for the class argument.
        Mockito.`when`(
            gson.fromJson(
                any<String>(),
                eq(CampaignResponseDTO::class.java)
            )
        ).thenReturn(campaignResponse)

        //call the getCampaigns
        val result: CampaignResponseDTO? = okHttpJsonApiClient.getCampaigns().blockingGet()

        //verify the  results
        assertNotNull(result)
        assertNotNull(result?.campaigns)
        assertEquals(2, result?.campaigns!!.size)
        assertEquals("Wiki Loves Monuments", result.campaigns!![0].title)
        assertTrue(result.campaigns!![0].isWLMCampaign)
        assertEquals("Wiki Loves Nature", result.campaigns!![1].title)
        assertEquals(false, result.campaigns!![1].isWLMCampaign)
        assertNotNull(result.campaignConfig)
        assertFalse(result.campaignConfig!!.showOnlyLiveCampaigns)
        assertEquals("startDate", result.campaignConfig!!.sortBy)
    }

    @Test
    fun testGetCampaignsEmpty() {
        //loads the empty json response
        val jsonResponse = loadJsonFromResource("campaigns_response_empty.json")

        //mocks the successful response chain
        Mockito.`when`(response.isSuccessful).thenReturn(true)
        Mockito.`when`(response.message).thenReturn("OK")
        Mockito.`when`(response.body).thenReturn(responseBody)
        Mockito.`when`(responseBody.string()).thenReturn(jsonResponse)

        val campaignResponse = CampaignResponseDTO().apply {
            campaignConfig = CampaignConfig().apply {
                showOnlyLiveCampaigns = false
                sortBy = "startDate"
            }
            campaigns = emptyList()
        }

        //use any() for the string argument and eq() for the class argument.
        Mockito.`when`(
            gson.fromJson(
                any<String>(),
                eq(CampaignResponseDTO::class.java)
            )
        ).thenReturn(campaignResponse)

        //calls getCampaigns
        val result: CampaignResponseDTO? = okHttpJsonApiClient.getCampaigns().blockingGet()

        //verify the results
        assertNotNull(result)
        assertNotNull(result?.campaigns)
        assertTrue(result?.campaigns!!.isEmpty())
        assertNotNull(result.campaignConfig)
        assertFalse(result.campaignConfig!!.showOnlyLiveCampaigns)
        assertEquals("startDate", result.campaignConfig!!.sortBy)
    }

    fun loadJsonFromResource(fileName: String): String {
        val resourcePath = "raw/$fileName"
        //uses the classloader to find the resource in the test environment
        val inputStream = javaClass.classLoader?.getResourceAsStream(resourcePath)

        if (inputStream != null) {
            //reads the entire stream content
            return BufferedReader(InputStreamReader(inputStream)).use { it.readText() }
        }
        //throws an exception with the correct expected path
        throw IllegalArgumentException(
            "Resource $fileName not found. Please ensure the file is located " +
                "in app/src/test/resources/raw/",
        )
    }

    /**
     * Test that an unsuccessful response is reported as an IOException
     */
    @Test
    fun testNearbyQueriesThrowIOExceptionOnUnsuccessfulResponse() {
        val queries =
            listOf<() -> Any?>(
                { okHttpJsonApiClient.getNearbyPlaces(latLng, "test", 10.0, "test") },
                { okHttpJsonApiClient.getNearbyPlaces(latLng, "test", 10.0, null) },
            )

        queries.forEach { query ->
            val exception = assertThrows(IOException::class.java) { query() }
            assertEquals("test", exception.message)
        }
    }

    @Test
    fun testGetPlacesAsGPXContainsValidBounds() {
        val southwest = LatLng(12.34, 77.56, 1.0f)
        val northeast = LatLng(12.98, 77.99, 1.0f)

        val result = okHttpJsonApiClient.getPlacesAsGPX(southwest, northeast)

        assertNotNull(result)
        val expectedBounds =
            """<bounds minlat="12.34" minlon="77.56" maxlat="12.98" maxlon="77.99"/>"""
        assertTrue(result!!.contains(expectedBounds))
        assertFalse(result.contains("\$MIN_LATITUDE"))
        assertFalse(result.contains("\$MIN_LONGITUDE"))
        assertFalse(result.contains("\$MAX_LATITUDE"))
        assertFalse(result.contains("\$MAX_LONGITUDE"))
    }

    @Test
    fun testGetPlacesAsGPXSwappedOrderContainsValidBounds() {
        val point1 = LatLng(15.5, 80.5, 1.0f)
        val point2 = LatLng(10.0, 75.0, 1.0f)

        val result = okHttpJsonApiClient.getPlacesAsGPX(point1, point2)

        assertNotNull(result)
        val expectedBounds =
            """<bounds minlat="10.0" minlon="75.0" maxlat="15.5" maxlon="80.5"/>"""
        assertTrue(result!!.contains(expectedBounds))
    }

    private fun sentQueries(count: Int): List<String> {
        val requests = argumentCaptor<Request>()
        verify(okhttpClient, times(count)).newCall(requests.capture())
        return requests.allValues.map { it.url.queryParameter("query")!! }
    }

    private fun runNearby(
        params: NearbyQueryParams,
        monuments: Boolean,
        customQuery: String? = null,
    ) = try {
        okHttpJsonApiClient.getNearbyPlaces(params, "fr", monuments, customQuery)
    } catch (e: IOException) {
        assertEquals("test", e.message)
        null
    }

    @Test
    fun `nearby query for a radius fills in the center, radius and nothing else`() {
        val center = LatLng(12.34567, 77.65432, 1.0f)
        runNearby(NearbyQueryParams.Radial(center, 2.5f), false)
        runNearby(NearbyQueryParams.Radial(center, 2.5f), true)

        val queries = sentQueries(2)
        val plain = FileUtils.readFromResource("/queries/radius_query_for_nearby.rq")
        val monuments = FileUtils.readFromResource("/queries/radius_query_for_nearby_monuments.rq")
        fun expected(template: String) =
            template
                .replace("\${LAT}", "12.3457")
                .replace("\${LONG}", "77.6543")
                .replace("\${RAD}", "2.50")
                .replace(NearbyQueryParams.PICTURE_FILTER, "")
        assertEquals(expected(plain), queries[0])
        assertEquals(expected(monuments), queries[1])
    }

    @Test
    fun `nearby query for a rectangle fills in its corners and the language`() {
        val topRight = LatLng(12.34567, 77.65432, 1.0f)
        val bottomLeft = LatLng(11.11111, 76.99999, 1.0f)
        runNearby(NearbyQueryParams.Rectangular(topRight, bottomLeft), false)
        runNearby(NearbyQueryParams.Rectangular(topRight, bottomLeft, true), true)

        val queries = sentQueries(2)
        val plain = FileUtils.readFromResource("/queries/rectangle_query_for_nearby.rq")
        val monuments = FileUtils.readFromResource("/queries/rectangle_query_for_nearby_monuments.rq")
        fun expected(template: String, filter: String) =
            template
                .replace("\${LAT_WEST}", "12.3457")
                .replace("\${LONG_WEST}", "77.6543")
                .replace("\${LAT_EAST}", "11.1111")
                .replace("\${LONG_EAST}", "77.0000")
                .replace("\${LANG}", "fr")
                .replace(NearbyQueryParams.PICTURE_FILTER, filter)
        assertEquals(expected(plain, ""), queries[0])
        assertEquals(expected(monuments, "MINUS {?item wdt:P18 ?image}"), queries[1])
    }

    @Test
    fun `nearby custom query is filled in for a rectangle and left empty for a radius`() {
        val topRight = LatLng(12.34567, 77.65432, 1.0f)
        val bottomLeft = LatLng(11.11111, 76.99999, 1.0f)
        val custom = "SELECT \${LAT_WEST} \${LONG_WEST} \${LAT_EAST} \${LONG_EAST} \${LANG} \${PICTURE_FILTER}"
        runNearby(NearbyQueryParams.Rectangular(topRight, bottomLeft), false, custom)
        runNearby(NearbyQueryParams.Radial(topRight, 1f), false, custom)

        val queries = sentQueries(2)
        assertEquals("SELECT 12.3457 77.6543 11.1111 77.0000 fr ", queries[0])
        assertEquals("", queries[1])
    }

    @Test
    fun `nearby places are marked as monuments only when monuments were asked for`() {
        fun item(withMonument: Boolean) =
            """{"item":{"value":"http://www.wikidata.org/entity/Q1"},""" +
                """"label":{"value":"Name"},"location":{"value":"Point(1.0 2.0)"}""" +
                (if (withMonument) ""","monument":{"value":"Q2"}""" else "") + "}"
        val json = """{"results":{"bindings":[${item(true)},${item(false)}]}}"""
        val realGson = Gson()
        Mockito.`when`(response.isSuccessful).thenReturn(true)
        Mockito.`when`(responseBody.string()).thenReturn(json)
        val client =
            OkHttpJsonApiClient(okhttpClient, wikiMediaToolforgeUrl, sparqlQueryUrl, campaignsUrl, realGson)
        val params = NearbyQueryParams.Rectangular(latLng, latLng)

        val withMonuments = client.getNearbyPlaces(params, "en", true, null)!!
        assertEquals(listOf(true, false), withMonuments.map { it.isMonument })
        val withoutMonuments = client.getNearbyPlaces(params, "en", false, null)!!
        assertEquals(listOf(false, false), withoutMonuments.map { it.isMonument })
    }

    @Test
    fun `getPlacesAsKML includes escaped placemarks and skips unmatched coordinates`() {
        Mockito.`when`(response.isSuccessful).thenReturn(true)
        Mockito.`when`(responseBody.string()).thenReturn(placesJson())
        val client =
            OkHttpJsonApiClient(okhttpClient, wikiMediaToolforgeUrl, sparqlQueryUrl, campaignsUrl, Gson())

        val result = client.getPlacesAsKML(LatLng(1.0, 2.0, 1.0f), LatLng(3.0, 4.0, 1.0f))

        val expected =
            """<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<!--Created by Wikimedia Commons Android app -->
<kml xmlns="http://www.opengis.net/kml/2.2">
    <Document>
    <Placemark>
        <name>A &amp; B (Q5)</name>
        <description>https://www.wikidata.org/wiki/Q1</description>
        <Point>
            <coordinates>77.5,12.3</coordinates>
        </Point>
    </Placemark>
    <Placemark>
        <name>Plain</name>
        <description>https://www.wikidata.org/wiki/Q3</description>
        <Point>
            <coordinates>78.5,13.3</coordinates>
        </Point>
    </Placemark>
    </Document>
</kml>
"""
        assertEquals(expected, result)
    }

    @Test
    fun `getPlacesAsGPX includes escaped waypoints and skips unmatched coordinates`() {
        Mockito.`when`(response.isSuccessful).thenReturn(true)
        Mockito.`when`(responseBody.string()).thenReturn(placesJson())
        val client =
            OkHttpJsonApiClient(okhttpClient, wikiMediaToolforgeUrl, sparqlQueryUrl, campaignsUrl, Gson())

        val result = client.getPlacesAsGPX(LatLng(1.0, 2.0, 1.0f), LatLng(3.0, 4.0, 1.0f))

        val expected =
            """<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<gpx
 version="1.0"
 creator="Wikimedia Commons Android app"
 xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
 xmlns="http://www.topografix.com/GPX/1/0"
 xsi:schemaLocation="http://www.topografix.com/GPX/1/0 http://www.topografix.com/GPX/1/0/gpx.xsd">
<bounds minlat="1.0" minlon="2.0" maxlat="3.0" maxlon="4.0"/>
<wpt lat="12.3" lon="77.5">
    <name>A &amp; B</name>
    <url>https://www.wikidata.org/wiki/Q1</url>
</wpt>
<wpt lat="13.3" lon="78.5">
    <name>Plain</name>
    <url>https://www.wikidata.org/wiki/Q3</url>
</wpt>
</gpx>"""
        assertEquals(expected, result)
    }

    private fun placesJson(): String =
        """{"results":{"bindings":[""" +
            """{"item":{"value":"https://www.wikidata.org/wiki/Q1"},""" +
            """"label":{"value":"A & B"},"location":{"value":"Point(77.5 12.3)"},""" +
            """"class":{"value":"Q5"}},""" +
            """{"item":{"value":"https://www.wikidata.org/wiki/Q2"},""" +
            """"label":{"value":"NoClass"},"location":{"value":"Not a point"},""" +
            """"class":{"value":""}},""" +
            """{"item":{"value":"https://www.wikidata.org/wiki/Q3"},""" +
            """"label":{"value":"Plain"},"location":{"value":"Point(78.5 13.3)"},""" +
            """"class":{"value":""}}]}}"""
}
