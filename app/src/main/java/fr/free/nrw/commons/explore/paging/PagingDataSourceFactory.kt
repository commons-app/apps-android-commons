package fr.free.nrw.commons.explore.paging

import androidx.lifecycle.LiveData
import androidx.paging.Config
import androidx.paging.DataSource
import androidx.paging.PagedList
import androidx.paging.toLiveData
import fr.free.nrw.commons.explore.depictions.search.LoadFunction
import io.reactivex.Flowable
import io.reactivex.processors.BehaviorProcessor
import io.reactivex.processors.PublishProcessor
import javax.inject.Inject

private const val PAGE_SIZE = 50
private const val INITIAL_LOAD_SIZE = 50

abstract class PageableBaseDataSource<T>(
    private val liveDataConverter: LiveDataConverter,
) {
    lateinit var query: String
    private val dataSourceFactoryFactory: () -> PagingDataSourceFactory<T> = {
        dataSourceFactory(
            _loadingStates,
            loadFunction,
        )
    }
    private val _loadingStates = BehaviorProcessor.create<LoadingState>()
    val loadingStates: Flowable<LoadingState> = _loadingStates
    private val _pagingResults = BehaviorProcessor.create<LiveData<PagedList<T>>>()
    val pagingResults: Flowable<LiveData<PagedList<T>>> = _pagingResults
    private val _noItemsLoadedEvent = PublishProcessor.create<String>()
    val noItemsLoadedEvent: Flowable<String> = _noItemsLoadedEvent
    private var currentFactory: PagingDataSourceFactory<T>? = null

    /**
     * The query that found nothing, or null. The "no results" event is only sent once, so a screen
     * that connects later (for example after a dark/light mode switch) reads it from here.
     */
    var emptyQuery: String? = null
        private set

    abstract val loadFunction: LoadFunction<T>

    fun onQueryUpdated(query: String) {
        if (::query.isInitialized && this.query == query) {
            return
        }
        this.query = query
        emptyQuery = null
        _pagingResults.offer(
            liveDataConverter.convert(dataSourceFactoryFactory().also { currentFactory = it }) {
                emptyQuery = query
                _noItemsLoadedEvent.offer(query)
            },
        )
    }

    fun retryFailedRequest() {
        currentFactory?.retryFailedRequest()
    }
}

class LiveDataConverter
    @Inject
    constructor() {
        fun <T> convert(
            dataSourceFactory: PagingDataSourceFactory<T>,
            zeroItemsLoadedFunction: () -> Unit,
        ): LiveData<PagedList<T>> =
            dataSourceFactory.toLiveData(
                Config(
                    pageSize = PAGE_SIZE,
                    initialLoadSizeHint = INITIAL_LOAD_SIZE,
                    enablePlaceholders = false,
                ),
                boundaryCallback =
                    object : PagedList.BoundaryCallback<T>() {
                        override fun onZeroItemsLoaded() {
                            zeroItemsLoadedFunction()
                        }
                    },
            )
    }

abstract class PagingDataSourceFactory<T>(
    val loadingStates: BehaviorProcessor<LoadingState>,
) : DataSource.Factory<Int, T>() {
    private var currentDataSource: PagingDataSource<T>? = null
    abstract val loadFunction: LoadFunction<T>

    override fun create() =
        dataSource(
            loadingStates,
            loadFunction,
        ).also { currentDataSource = it }

    fun retryFailedRequest() {
        currentDataSource?.retryFailedRequest()
    }
}

fun <T> dataSourceFactory(
    loadingStates: BehaviorProcessor<LoadingState>,
    loadFunction: LoadFunction<T>,
) = object : PagingDataSourceFactory<T>(loadingStates) {
    override val loadFunction: LoadFunction<T> = loadFunction
}

sealed class LoadingState {
    object InitialLoad : LoadingState()

    object Loading : LoadingState()

    object Complete : LoadingState()

    object Error : LoadingState()
}
