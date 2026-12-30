package fr.free.nrw.commons.contributions

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import io.reactivex.Scheduler
import io.reactivex.schedulers.Schedulers
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations

/**
 * The unit test class for ContributionsListPresenterTest
 */
class ContributionsListPresenterTest {
    @Mock
    internal lateinit var contributionBoundaryCallback: ContributionBoundaryCallback

    @Mock
    internal lateinit var repository: ContributionsRepository

    @Mock
    internal lateinit var remoteDataSource: ContributionsRemoteDataSource

    @Rule
    @JvmField
    var instantTaskExecutorRule = InstantTaskExecutorRule()

    lateinit var scheduler: Scheduler

    lateinit var contributionsListPresenter: ContributionsListPresenter

    /**
     * initial setup
     */
    @Before
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        scheduler = Schedulers.trampoline()
        contributionsListPresenter =
            ContributionsListPresenter(
                contributionBoundaryCallback,
                remoteDataSource,
                repository,
                scheduler,
                scheduler,
            )
    }

    @Test
    fun testRefreshListStopsRefreshingAndInvokesCallback() {
        val swipeRefreshLayout: SwipeRefreshLayout = mock()
        var finished = false
        whenever(contributionBoundaryCallback.refreshList(eq(false), any())).thenAnswer {
            it.getArgument<() -> Unit>(1).invoke()
        }

        contributionsListPresenter.refreshList(swipeRefreshLayout) {
            finished = true
        }

        verify(swipeRefreshLayout).isRefreshing = false
        assertTrue(finished)
    }

    @Test
    fun testCheckForNewContributionsDelegatesAndInvokesCallback() {
        var loaded = false
        whenever(contributionBoundaryCallback.checkForNewContributions(any())).thenAnswer {
            it.getArgument<() -> Unit>(0).invoke()
        }

        contributionsListPresenter.checkForNewContributions {
            loaded = true
        }

        verify(contributionBoundaryCallback).checkForNewContributions(any())
        assertTrue(loaded)
    }
}
