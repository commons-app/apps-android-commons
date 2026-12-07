package fr.free.nrw.commons.wikidata

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.utils.ConfigUtils.isBetaFlavour
import fr.free.nrw.commons.wikidata.model.EditClaim
import fr.free.nrw.commons.wikidata.model.RemoveClaim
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
    private val gson = Gson()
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
    fun `updating depictions deletes existing claims before adding replacements`() {
        val claimIds = listOf("M123\$claim")
        whenever(wikiBaseClient.getClaimIdsByProperty("M123", WikidataProperties.DEPICTS.propertyName))
            .thenReturn(Observable.just(claimIds))
        val deleteJson = gson.toJson(RemoveClaim.from(if (isBetaFlavour) listOf("Q10") else claimIds))
        whenever(wikiBaseClient.postDeleteClaims("M123", deleteJson)).thenReturn(Observable.just(true))
        whenever(wikiBaseClient.postEditEntity(eq("M123"), any())).thenReturn(Observable.just(true))

        val result = editor.updateDepictsProperty("123", listOf("Q12"))
        verify(wikiBaseClient, never()).postEditEntity(any(), any())
        result
            .test()
            .await()
            .assertValue(true)
            .assertComplete()
        verify(wikiBaseClient).postDeleteClaims("M123", deleteJson)
        verify(wikiBaseClient).postEditEntity(eq("M123"), any())
    }

    @Test
    fun `failed reading of existing claims is returned as an error instead of being thrown`() {
        val error = RuntimeException("reading the claims failed")
        whenever(wikiBaseClient.getClaimIdsByProperty("M123", WikidataProperties.DEPICTS.propertyName))
            .thenReturn(Observable.error(error))

        // Before, the claims were read here with blockingFirst(), and the error was thrown
        val result = editor.updateDepictsProperty("123", listOf("Q12"))

        result
            .test()
            .await()
            .assertError(error)
        verify(wikiBaseClient, never()).postDeleteClaims(any(), any())
        verify(wikiBaseClient, never()).postEditEntity(any(), any())
        assertEquals(context.getString(R.string.wikidata_edit_failure), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `no existing claims skips the deletion and adds the replacements`() {
        whenever(wikiBaseClient.getClaimIdsByProperty("M123", WikidataProperties.DEPICTS.propertyName))
            .thenReturn(Observable.just(emptyList()))
        whenever(wikiBaseClient.postDeleteClaims(eq("M123"), any())).thenReturn(Observable.just(true))
        whenever(wikiBaseClient.postEditEntity(eq("M123"), any())).thenReturn(Observable.just(true))

        editor
            .updateDepictsProperty("123", listOf("Q12"))
            .test()
            .await()
            .assertValue(true)
            .assertComplete()
        // Beta builds always remove Q10, so they still send the deletion
        if (isBetaFlavour) {
            verify(wikiBaseClient).postDeleteClaims(eq("M123"), any())
        } else {
            verify(wikiBaseClient, never()).postDeleteClaims(any(), any())
        }
        verify(wikiBaseClient).postEditEntity(eq("M123"), any())
    }

    @Test
    fun `failed deletion completes without adding replacement claims`() {
        whenever(wikiBaseClient.getClaimIdsByProperty("M123", WikidataProperties.DEPICTS.propertyName))
            .thenReturn(Observable.just(listOf("M123\$claim")))
        whenever(wikiBaseClient.postDeleteClaims(eq("M123"), any())).thenReturn(Observable.just(false))

        editor
            .updateDepictsProperty("123", listOf("Q12"))
            .test()
            .await()
            .assertNoValues()
            .assertComplete()
            .assertNoErrors()
        verify(wikiBaseClient, never()).postEditEntity(any(), any())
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
