package fr.free.nrw.commons.contributions

import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.media.MediaCollectionClient
import fr.free.nrw.commons.media.MediaInterface
import fr.free.nrw.commons.media.MediaResponseMapper
import fr.free.nrw.commons.wikidata.mwapi.MwQueryPage
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResult
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.SingleSubject
import media
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyList

/**
 * Loading older uploads continues where the last saved page ended, also after a restart (#5926).
 * Uses the real MediaCollectionClient; the server and the saved settings are fakes.
 */
class ContributionsResumeTest {
    private val requests = mutableListOf<Map<String, String>>()
    private var pageCount = 5
    private var failNext = false
    private var holdNext: SingleSubject<MwQueryResponse>? = null
    private val saved = mutableMapOf<String, String>()

    // page n is answered with "after-n", the last page has no continuation
    private val api =
        mock<MediaInterface>().also { api ->
            whenever(api.getMediaListForUser(eq("U"), anyInt(), any())).thenAnswer {
                val sent = HashMap(it.getArgument<Map<String, String>>(2))
                requests += sent
                val page = (sent["gaicontinue"]?.removePrefix("after-")?.toInt() ?: 0) + 1
                val response = mock<MwQueryResponse>()
                whenever(response.continuation())
                    .thenReturn(if (page < pageCount) mapOf("gaicontinue" to "after-$page") else null)
                when {
                    failNext -> Single.error<MwQueryResponse>(Exception("offline")).also { failNext = false }
                    holdNext != null -> holdNext!!.also { holdNext = null }
                    else -> Single.just(response)
                }
            }
        }

    private val mapper =
        mock<MediaResponseMapper>().also { m ->
            whenever(m.map(anyOrNull())).thenAnswer {
                it.getArgument<Single<MwQueryResponse>>(0).map { listOf(media()) }
            }
        }

    private val repository =
        mock<ContributionsRepository>().also { repo ->
            whenever(repo.save(anyList())).thenReturn(Single.just(listOf(1L)))
        }

    // the saved settings survive a restart, like SharedPreferences
    private val kvStore =
        mock<JsonKvStore>().also { store ->
            whenever(store.gson).thenReturn(Gson())
            whenever(store.getString(any())).thenAnswer { saved[it.getArgument(0)] }
            whenever(store.putJson(any(), any<Map<String, String>>())).thenAnswer {
                saved[it.getArgument(0)] = Gson().toJson(it.getArgument<Map<String, String>>(1))
                Unit
            }
        }

    // a new client and callback, like after the app process was restarted
    private fun startApp(): ContributionBoundaryCallback {
        val session = mock<SessionManager>()
        whenever(session.userName).thenReturn("U")
        return ContributionBoundaryCallback(
            repository,
            session,
            MediaCollectionClient(api, mapper),
            Schedulers.trampoline(),
            kvStore,
        ).also { it.userName = "U" }
    }

    private fun page(n: Int) = if (n == 1) emptyMap() else mapOf("gaicontinue" to "after-${n - 1}")

    @Test
    fun `after a restart the end of the list loads the next unsaved page`() {
        val first = startApp()
        first.onZeroItemsLoaded()
        first.onItemAtEndLoaded(mock())
        first.onItemAtEndLoaded(mock())

        startApp().onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2), page(3), page(4)), requests)
    }

    @Test
    fun `pull to refresh does not move where older pages continue`() {
        val app = startApp()
        app.onZeroItemsLoaded()
        app.onItemAtEndLoaded(mock())
        app.refreshList()
        app.onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2), page(1), page(3)), requests)
    }

    @Test
    fun `nothing is loaded after the last page, also after a restart`() {
        pageCount = 2
        val first = startApp()
        first.onZeroItemsLoaded()
        first.onItemAtEndLoaded(mock())
        first.onItemAtEndLoaded(mock())

        startApp().onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2)), requests)
    }

    @Test
    fun `a failed page is tried again from the same place`() {
        val app = startApp()
        app.onZeroItemsLoaded()
        failNext = true
        app.onItemAtEndLoaded(mock())

        startApp().onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2), page(2)), requests)
    }

    @Test
    fun `after a failed page the end of the list loads it again`() {
        val app = startApp()
        app.onZeroItemsLoaded()
        failNext = true
        app.onItemAtEndLoaded(mock())
        app.retryLoadingOlder()
        app.onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2), page(2), page(3)), requests)
    }

    @Test
    fun `the end of the list loads nothing extra when no page failed`() {
        val app = startApp()
        app.onZeroItemsLoaded()
        app.onItemAtEndLoaded(mock())
        app.retryLoadingOlder()

        assertEquals(listOf(page(1), page(2)), requests)
    }

    @Test
    fun `reaching the end again while a page is loading does not load it twice`() {
        val app = startApp()
        app.onZeroItemsLoaded()
        val loading = SingleSubject.create<MwQueryResponse>()
        holdNext = loading
        app.onItemAtEndLoaded(mock())
        app.onItemAtEndLoaded(mock())
        val secondPage = mock<MwQueryResponse>()
        whenever(secondPage.continuation()).thenReturn(mapOf("gaicontinue" to "after-2"))
        loading.onSuccess(secondPage)
        app.onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2), page(3)), requests)
    }

    @Test
    fun `a list saved by an older version without a position starts from the newest page`() {
        val app = startApp()
        app.onItemAtEndLoaded(mock())
        startApp().onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2)), requests)
    }

    @Test
    fun `background check refreshes new upload without moving where older pages continue`() {
        val latestPage = mock<MwQueryPage>()
        whenever(latestPage.pageId()).thenReturn(999)
        val latestQuery = mock<MwQueryResult>()
        whenever(latestQuery.firstPage()).thenReturn(latestPage)
        val latestResponse = mock<MwQueryResponse>()
        whenever(latestResponse.query()).thenReturn(latestQuery)
        whenever(api.getLatestMediaForUser("U")).thenReturn(Single.just(latestResponse))
        whenever(repository.hasContributionsWithStates(any())).thenReturn(Single.just(true))
        whenever(repository.hasContribution("999", Contribution.STATE_COMPLETED)).thenReturn(Single.just(false))

        val app = startApp()
        app.onZeroItemsLoaded()
        app.onItemAtEndLoaded(mock())
        app.checkForNewContributions()
        app.onItemAtEndLoaded(mock())

        assertEquals(listOf(page(1), page(2), page(1), page(3)), requests)
    }
}
