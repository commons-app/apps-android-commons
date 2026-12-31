package fr.free.nrw.commons.wikidata

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.gson.JsonParser
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.isNull
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.verifyNoMoreInteractions
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.upload.depicts.ClaimForEdit
import fr.free.nrw.commons.upload.depicts.ClaimsForEdit
import fr.free.nrw.commons.utils.ConfigUtils.isBetaFlavour
import fr.free.nrw.commons.wikidata.model.EditClaim
import io.reactivex.Observable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.never
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

// Robolectric, so that the toast shown for a failed edit can be checked
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class DepictsEditorTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val wikiBaseClient: WikiBaseClient = mock()
    private val gson = GsonUtil.defaultGson
    private val editor = DepictsEditor(context, wikiBaseClient, gson)

    @Test
    fun `adding depictions preserves the entity id and flavour specific claims`() {
        val items = listOf("Q12", "Q234")
        val data = EditClaim.from(if (isBetaFlavour) listOf("Q10") else items, WikidataProperties.DEPICTS.propertyName)
        val json = gson.toJson(data)
        whenever(wikiBaseClient.postEditEntity("M123", json)).thenReturn(Observable.just(true))

        editor
            .addDepictsProperty("123", items)
            .test()
            .await()
            .assertValue(true)
            .assertComplete()
        verify(wikiBaseClient).postEditEntity("M123", json)
    }

    @Test
    fun `location of creation request sends the chosen item under P1071`() {
        whenever(wikiBaseClient.postEditEntity(eq("M123"), any())).thenReturn(Observable.just(true))

        editor
            .addLocationOfCreationProperty("123", "Q12439")
            .test()
            .await()
            .assertValue(true)
            .assertComplete()

        val sentJson = argumentCaptor<String>()
        verify(wikiBaseClient).postEditEntity(eq("M123"), sentJson.capture())
        val json = sentJson.firstValue
        assertTrue(json, json.contains("\"property\":\"P1071\""))
        // Beta Commons has no real Wikidata items, so the editor sends a placeholder there
        val expectedItemId = if (isBetaFlavour) "Q10" else "Q12439"
        assertTrue(json, json.contains("\"id\":\"$expectedItemId\""))
        assertFalse(json, json.contains("\"property\":\"${WikidataProperties.DEPICTS.propertyName}\""))
    }

    @Test
    fun `location of creation property is P1071`() {
        assertEquals("P1071", WikidataProperties.LOCATION_OF_CREATION.propertyName)
    }

    @Test
    fun `retrying an existing location does not write a duplicate statement`() {
        val itemId = if (isBetaFlavour) "Q10" else "Q12439"
        whenever(wikiBaseClient.getClaimItemIdsByProperty("M123", "P1071"))
            .thenReturn(Observable.just(listOf(itemId)))

        editor
            .addMissingLocationOfCreationProperty("123", "Q12439")
            .test()
            .await()
            .assertValue(true)
            .assertComplete()

        verify(wikiBaseClient, never()).postEditEntity(any(), any())
    }

    @Test
    fun `retrying saves a location that is still missing`() {
        whenever(wikiBaseClient.getClaimItemIdsByProperty("M123", "P1071"))
            .thenReturn(Observable.just(emptyList()))
        whenever(wikiBaseClient.postEditEntity(eq("M123"), any())).thenReturn(Observable.just(true))

        editor
            .addMissingLocationOfCreationProperty("123", "Q12439")
            .test()
            .await()
            .assertValue(true)
            .assertComplete()

        val sentJson = argumentCaptor<String>()
        verify(wikiBaseClient).postEditEntity(eq("M123"), sentJson.capture())
        assertTrue(sentJson.firstValue.contains("\"property\":\"P1071\""))
    }

    @Test
    fun `retrying depictions only adds the items the file does not depict yet`() {
        whenever(wikiBaseClient.getClaimItemIdsByProperty("M123", WikidataProperties.DEPICTS.propertyName))
            .thenReturn(Observable.just(listOf("Q12")))
        // Beta builds always send Q10, which the file does not depict yet
        val missingItems = if (isBetaFlavour) listOf("Q10") else listOf("Q234")
        val json = gson.toJson(EditClaim.from(missingItems, WikidataProperties.DEPICTS.propertyName))
        whenever(wikiBaseClient.postEditEntity("M123", json)).thenReturn(Observable.just(true))

        editor
            .addMissingDepicts("123", listOf("Q12", "Q234"))
            .test()
            .await()
            .assertValue(true)
        verify(wikiBaseClient).postEditEntity("M123", json)
    }

    @Test
    fun `retrying depictions adds nothing when the file depicts every item`() {
        whenever(wikiBaseClient.getClaimItemIdsByProperty("M123", WikidataProperties.DEPICTS.propertyName))
            .thenReturn(Observable.just(listOf("Q10", "Q12", "Q234")))

        editor
            .addMissingDepicts("123", listOf("Q12", "Q234"))
            .test()
            .await()
            .assertValue(true)
        verify(wikiBaseClient, never()).postEditEntity(any(), any())
    }

    @Test
    fun `updating depictions sends additions and removals together and preserves other statements`() {
        val retained = claim("Q506", "M123-retained")
        val duplicate = claim("Q506", "M123-duplicate")
        val removed = claim("Q12", "M123-removed")
        val concurrent = claim("Q234", "M123-concurrent")
        val unknown =
            gson.fromJson(
                """
                {"mainsnak":{"snaktype":"somevalue","property":"$property"},
                 "type":"statement","id":"M123-unknown","rank":"normal"}
                """.trimIndent(),
                ClaimForEdit::class.java,
            )
        stubClaims(listOf(retained, duplicate, removed, concurrent, unknown))
        whenever(wikiBaseClient.postEditEntity(eq("M123"), any(), eq(42L))).thenReturn(Observable.just(true))

        editor
            .updateDepictsProperty("123", listOf("Q506", "Q1390", "Q1390"), listOf("Q506", "Q12"))
            .test()
            .await()
            .assertResult(true)

        val sentJson = argumentCaptor<String>()
        verify(wikiBaseClient).postEditEntity(eq("M123"), sentJson.capture(), eq(42L))
        val claims = JsonParser.parseString(sentJson.firstValue).asJsonObject.getAsJsonArray("claims")
        assertEquals(2, claims.size())
        val addition = claims.single { !it.asJsonObject.has("remove") }.asJsonObject
        val removedClaim = claims.single { it.asJsonObject.has("remove") }.asJsonObject
        val value = addition.getAsJsonObject("mainsnak").getAsJsonObject("datavalue")
        val itemId = value.getAsJsonObject("value").get("id").asString
        assertEquals("wikibase-entityid", value.get("type").asString)
        assertEquals(if (isBetaFlavour) "Q10" else "Q1390", itemId)
        assertFalse(addition.has("id"))
        assertEquals("M123-removed", removedClaim.get("id").asString)
        assertEquals("", removedClaim.get("remove").asString)
        verify(wikiBaseClient).getClaimsForEdit("M123", property)
        verifyNoMoreInteractions(wikiBaseClient)
    }

    @Test
    fun `unchanged selection leaves all statements untouched`() {
        stubClaims(listOf(claim("Q506", "M123-retained"), claim("Q506", "M123-other")))

        editor
            .updateDepictsProperty("123", listOf("Q506"), listOf("Q506"))
            .test()
            .await()
            .assertResult(true)

        verify(wikiBaseClient, never()).postEditEntity(any(), any(), anyOrNull())
    }

    @Test
    fun `retry only sends changes that have not already been saved`() {
        val newItem = if (isBetaFlavour) "Q10" else "Q1390"
        stubClaims(listOf(claim("Q506", "M123-retained"), claim(newItem, "M123-already-added")))

        editor
            .updateDepictsProperty("123", listOf("Q506", "Q1390"), listOf("Q506", "Q12"))
            .test()
            .await()
            .assertResult(true)

        verify(wikiBaseClient, never()).postEditEntity(any(), any(), anyOrNull())
    }

    @Test
    fun `failed reading of existing claims is returned as an error instead of being thrown`() {
        val error = RuntimeException("reading the claims failed")
        whenever(wikiBaseClient.getClaimsForEdit("M123", property)).thenReturn(Observable.error(error))

        editor
            .updateDepictsProperty("123", listOf("Q12"), emptyList())
            .test()
            .await()
            .assertError(error)

        verify(wikiBaseClient, never()).postEditEntity(any(), any(), anyOrNull())
        assertEquals(context.getString(R.string.wikidata_edit_failure), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `file without structured data adds the selected items without a base revision`() {
        whenever(wikiBaseClient.getClaimsForEdit("M123", property))
            .thenReturn(Observable.just(ClaimsForEdit(emptyList(), null)))
        whenever(wikiBaseClient.postEditEntity(eq("M123"), any(), isNull())).thenReturn(Observable.just(true))
        val expected = gson.toJson(EditClaim.from(listOf(if (isBetaFlavour) "Q10" else "Q12"), property))

        editor
            .updateDepictsProperty("123", listOf("Q12"), emptyList())
            .test()
            .await()
            .assertResult(true)

        verify(wikiBaseClient).postEditEntity("M123", expected, null)
    }

    @Test
    fun `removing an item removes all its statements but no other claims`() {
        stubClaims(listOf(claim("Q12", "M123-one"), claim("Q12", "M123-two"), claim("Q34", "M123-other")))
        val expected = gson.toJson(EditClaim.from(emptyList(), property, listOf("M123-one", "M123-two")))
        whenever(wikiBaseClient.postEditEntity("M123", expected, 42L)).thenReturn(Observable.just(true))

        editor
            .updateDepictsProperty("123", emptyList(), listOf("Q12"))
            .test()
            .await()
            .assertResult(true)

        verify(wikiBaseClient).postEditEntity("M123", expected, 42L)
    }

    @Test
    fun `rejected combined edit returns failure without a separate deletion`() {
        stubClaims(listOf(claim("Q12", "M123-removed")))
        whenever(wikiBaseClient.postEditEntity(eq("M123"), any(), eq(42L))).thenReturn(Observable.just(false))

        editor
            .updateDepictsProperty("123", listOf("Q1390"), listOf("Q12"))
            .test()
            .await()
            .assertResult(false)

        verify(wikiBaseClient).postEditEntity(eq("M123"), any(), eq(42L))
        verify(wikiBaseClient).getClaimsForEdit("M123", property)
        verifyNoMoreInteractions(wikiBaseClient)
    }

    private val property = WikidataProperties.DEPICTS.propertyName

    /** Builds a normal-rank statement with a qualifier, as returned by Commons. */
    private fun claim(
        itemId: String,
        statementId: String,
    ): ClaimForEdit =
        gson.fromJson(
            """
            {"id":"$statementId","type":"statement","rank":"normal",
             "mainsnak":{"snaktype":"value","property":"$property",
                         "datavalue":{"type":"wikibase-entityid","value":{"entity-type":"item","id":"$itemId"}}},
             "qualifiers":{"P462":[{"snaktype":"value","property":"P462",
                                   "datavalue":{"type":"wikibase-entityid",
                                                "value":{"entity-type":"item","id":"Q943"}}}]}}
            """.trimIndent(),
            ClaimForEdit::class.java,
        )

    private fun stubClaims(claims: List<ClaimForEdit>) {
        whenever(wikiBaseClient.getClaimsForEdit("M123", property))
            .thenReturn(Observable.just(ClaimsForEdit(claims, 42L)))
    }

    @Test
    fun `adding depictions deduplicates identical item ids`() {
        val uniqueItems = if (isBetaFlavour) listOf("Q10") else listOf("Q12", "Q234")
        val json = gson.toJson(EditClaim.from(uniqueItems, WikidataProperties.DEPICTS.propertyName))
        whenever(wikiBaseClient.postEditEntity("M123", json)).thenReturn(Observable.just(true))

        editor
            .addDepictsProperty("123", listOf("Q12", "Q12", "Q234", "Q12"))
            .test()
            .await()
            .assertValue(true)
            .assertComplete()
        verify(wikiBaseClient).postEditEntity("M123", json)
    }

    @Test
    fun `retrying depictions deduplicates missing item ids`() {
        whenever(wikiBaseClient.getClaimItemIdsByProperty("M123", WikidataProperties.DEPICTS.propertyName))
            .thenReturn(Observable.just(listOf("Q12")))
        val missingItems = if (isBetaFlavour) listOf("Q10") else listOf("Q234")
        val json = gson.toJson(EditClaim.from(missingItems, WikidataProperties.DEPICTS.propertyName))
        whenever(wikiBaseClient.postEditEntity("M123", json)).thenReturn(Observable.just(true))

        editor
            .addMissingDepicts("123", listOf("Q12", "Q234", "Q234"))
            .test()
            .await()
            .assertValue(true)
        verify(wikiBaseClient).postEditEntity("M123", json)
    }
}
