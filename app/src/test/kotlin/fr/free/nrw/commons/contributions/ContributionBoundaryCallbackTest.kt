package fr.free.nrw.commons.contributions

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.google.gson.Gson
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.media.MediaCollectionClient
import io.reactivex.Maybe
import io.reactivex.Scheduler
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.MaybeSubject
import media
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.ArgumentMatchers.anyList
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.MockitoAnnotations
import java.lang.reflect.Method

/**
 * The unit test class for ContributionBoundaryCallbackTest
 */
class ContributionBoundaryCallbackTest {
    @Mock
    internal lateinit var repository: ContributionsRepository

    @Mock
    internal lateinit var sessionManager: SessionManager

    @Mock
    internal lateinit var mediaCollectionClient: MediaCollectionClient

    private lateinit var contributionBoundaryCallback: ContributionBoundaryCallback

    @Rule
    @JvmField
    var instantTaskExecutorRule = InstantTaskExecutorRule()

    lateinit var scheduler: Scheduler

    private lateinit var kvStore: JsonKvStore

    /**
     * initial setup
     */
    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        scheduler = Schedulers.trampoline()
        kvStore = mock(JsonKvStore::class.java)
        whenever(kvStore.gson).thenReturn(Gson())
        contributionBoundaryCallback =
            ContributionBoundaryCallback(repository, sessionManager, mediaCollectionClient, scheduler, kvStore)
        contributionBoundaryCallback.userName = "test"
    }

    @Test
    fun testOnZeroItemsLoaded() {
        whenever(repository.save(anyList<Contribution>()))
            .thenReturn(Single.just(listOf(1L, 2L)))
        whenever(sessionManager.userName).thenReturn("Test")
        whenever(mediaCollectionClient.getMediaListForUser(anyString()))
            .thenReturn(Single.just(listOf(media())))
        contributionBoundaryCallback.onZeroItemsLoaded()
        verify(repository).save(anyList<Contribution>())
        verify(mediaCollectionClient).getMediaListForUser(anyString())
    }

    @Test
    fun testOnLastItemLoaded() {
        whenever(repository.save(anyList<Contribution>()))
            .thenReturn(Single.just(listOf(1L, 2L)))
        whenever(sessionManager.userName).thenReturn("Test")
        whenever(mediaCollectionClient.getMediaListForUser(anyString()))
            .thenReturn(Single.just(listOf(media())))
        contributionBoundaryCallback.onItemAtEndLoaded(mock(Contribution::class.java))
        verify(repository).save(anyList())
        verify(mediaCollectionClient).getMediaListForUser(anyString())
    }

    @Test
    fun testOnFrontItemLoaded() {
        whenever(repository.save(anyList<Contribution>()))
            .thenReturn(Single.just(listOf(1L, 2L)))
        whenever(sessionManager.userName).thenReturn("Test")
        whenever(mediaCollectionClient.getMediaListForUser(anyString()))
            .thenReturn(Single.just(listOf(media())))
        contributionBoundaryCallback.onItemAtFrontLoaded(mock(Contribution::class.java))
    }

    @Test
    fun testFetchContributions() {
        whenever(repository.save(anyList<Contribution>()))
            .thenReturn(Single.just(listOf(1L, 2L)))
        whenever(sessionManager.userName).thenReturn("Test")
        whenever(mediaCollectionClient.getMediaListForUser(anyString())).thenReturn(
            Single.just(listOf(media())),
        )
        val method: Method =
            ContributionBoundaryCallback::class.java.getDeclaredMethod(
                "fetchContributions",
                Boolean::class.javaPrimitiveType,
                Function0::class.java,
                Function0::class.java,
            )
        method.isAccessible = true
        method.invoke(contributionBoundaryCallback, false, {}, {})
        verify(repository).save(anyList())
        verify(mediaCollectionClient).getMediaListForUser(anyString())
    }

    @Test
    fun testFetchContributionsFailed() {
        whenever(sessionManager.userName).thenReturn("Test")
        whenever(mediaCollectionClient.getMediaListForUser(anyString())).thenReturn(Single.error(Exception("Error")))
        val method: Method =
            ContributionBoundaryCallback::class.java.getDeclaredMethod(
                "fetchContributions",
                Boolean::class.javaPrimitiveType,
                Function0::class.java,
                Function0::class.java,
            )
        method.isAccessible = true
        method.invoke(contributionBoundaryCallback, false, {}, {})
        verifyNoInteractions(repository)
        verify(mediaCollectionClient).getMediaListForUser(anyString())
    }

    @Test
    fun testCheckForNewContributionsSkipsWhenLatestAlreadySaved() {
        val states = listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED)
        whenever(sessionManager.userName).thenReturn("test")
        whenever(repository.hasContributionsWithStates(states)).thenReturn(Single.just(true))
        whenever(mediaCollectionClient.getLatestMediaPageIdForUser("test")).thenReturn(Maybe.just("123"))
        whenever(repository.hasContribution("123", Contribution.STATE_COMPLETED)).thenReturn(Single.just(true))
        var loaded = false

        contributionBoundaryCallback.checkForNewContributions { loaded = true }

        assertFalse(loaded)
        verify(mediaCollectionClient, never()).getMediaListForUser(anyString())
    }

    @Test
    fun testCheckForNewContributionsRefreshesWhenLatestNotSaved() {
        val states = listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED)
        whenever(sessionManager.userName).thenReturn("test")
        whenever(repository.hasContributionsWithStates(states)).thenReturn(Single.just(true))
        whenever(mediaCollectionClient.getLatestMediaPageIdForUser("test")).thenReturn(Maybe.just("999"))
        whenever(repository.hasContribution("999", Contribution.STATE_COMPLETED)).thenReturn(Single.just(false))
        whenever(mediaCollectionClient.getMediaListForUser("test")).thenReturn(Single.just(listOf(media())))
        whenever(repository.save(anyList<Contribution>())).thenReturn(Single.just(listOf(1L)))
        var loaded = false

        contributionBoundaryCallback.checkForNewContributions { loaded = true }

        assertTrue(loaded)
        verify(mediaCollectionClient).resetUserNameContinuation("test")
        verify(mediaCollectionClient).getMediaListForUser("test")
        verify(repository).save(anyList<Contribution>())
    }

    @Test
    fun testCheckForNewContributionsSkipsInitialEmptyDbWithoutSavedPosition() {
        val states = listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED)
        whenever(sessionManager.userName).thenReturn("test")
        whenever(repository.hasContributionsWithStates(states)).thenReturn(Single.just(false))

        contributionBoundaryCallback.checkForNewContributions()

        verifyNoInteractions(mediaCollectionClient)
    }

    @Test
    fun testCheckForNewContributionsRefreshesZeroUploadUserAfterInitialFetch() {
        val states = listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED)
        whenever(sessionManager.userName).thenReturn("test")
        whenever(repository.hasContributionsWithStates(states)).thenReturn(Single.just(false))
        whenever(kvStore.getString("contributions_continuation_test")).thenReturn("{}")
        whenever(mediaCollectionClient.getLatestMediaPageIdForUser("test")).thenReturn(Maybe.just("1001"))
        whenever(repository.hasContribution("1001", Contribution.STATE_COMPLETED)).thenReturn(Single.just(false))
        whenever(mediaCollectionClient.getMediaListForUser("test")).thenReturn(Single.just(listOf(media())))
        whenever(repository.save(anyList<Contribution>())).thenReturn(Single.just(listOf(1L)))
        var loaded = false

        contributionBoundaryCallback.checkForNewContributions { loaded = true }

        assertTrue(loaded)
        verify(mediaCollectionClient).getMediaListForUser("test")
        verify(repository).save(anyList<Contribution>())
    }

    @Test
    fun testCheckForNewContributionsAllowsRetryAfterNetworkError() {
        val states = listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED)
        whenever(sessionManager.userName).thenReturn("test")
        whenever(repository.hasContributionsWithStates(states)).thenReturn(Single.just(true))
        whenever(mediaCollectionClient.getLatestMediaPageIdForUser("test"))
            .thenReturn(Maybe.error(Exception("offline")), Maybe.just("999"))
        whenever(repository.hasContribution("999", Contribution.STATE_COMPLETED)).thenReturn(Single.just(false))
        whenever(mediaCollectionClient.getMediaListForUser("test")).thenReturn(Single.just(listOf(media())))
        whenever(repository.save(anyList<Contribution>())).thenReturn(Single.just(listOf(1L)))
        var loaded = false

        contributionBoundaryCallback.checkForNewContributions { loaded = true }
        assertFalse(loaded)

        contributionBoundaryCallback.checkForNewContributions { loaded = true }
        assertTrue(loaded)
    }

    @Test
    fun testCheckForNewContributionsIgnoresConcurrentCalls() {
        val states = listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED)
        val pending = MaybeSubject.create<String>()
        whenever(sessionManager.userName).thenReturn("test")
        whenever(repository.hasContributionsWithStates(states)).thenReturn(Single.just(true))
        whenever(mediaCollectionClient.getLatestMediaPageIdForUser("test")).thenReturn(pending)

        contributionBoundaryCallback.checkForNewContributions()
        contributionBoundaryCallback.checkForNewContributions()

        verify(mediaCollectionClient).getLatestMediaPageIdForUser("test")
        pending.onComplete()
    }

    @Test
    fun testCheckForNewContributionsDoesNotNotifyOrAdvancePositionWhenSaveFails() {
        val states = listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED)
        whenever(sessionManager.userName).thenReturn("test")
        whenever(repository.hasContributionsWithStates(states)).thenReturn(Single.just(false))
        whenever(kvStore.getString("contributions_continuation_test")).thenReturn("{}")
        whenever(mediaCollectionClient.getLatestMediaPageIdForUser("test")).thenReturn(Maybe.just("1001"))
        whenever(repository.hasContribution("1001", Contribution.STATE_COMPLETED)).thenReturn(Single.just(false))
        whenever(mediaCollectionClient.getMediaListForUser("test")).thenReturn(Single.just(listOf(media())))
        whenever(repository.save(anyList<Contribution>())).thenReturn(Single.error(Exception("db full")))
        var loaded = false

        contributionBoundaryCallback.checkForNewContributions { loaded = true }

        assertFalse(loaded)
        verify(kvStore, never()).putJson(anyString(), org.mockito.ArgumentMatchers.any<Map<String, String>>())
    }
}
