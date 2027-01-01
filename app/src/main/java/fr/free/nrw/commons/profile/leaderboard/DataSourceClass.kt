package fr.free.nrw.commons.profile.leaderboard

import androidx.lifecycle.MutableLiveData
import androidx.paging.PageKeyedDataSource
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import fr.free.nrw.commons.profile.leaderboard.LeaderboardConstants.LoadingStatus.LOADED
import fr.free.nrw.commons.profile.leaderboard.LeaderboardConstants.LoadingStatus.LOADING
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.disposables.Disposable
import timber.log.Timber
import java.net.HttpURLConnection

/**
 * This class will call the leaderboard API to get new list when the pagination is performed
 */
class DataSourceClass(
    private val okHttpJsonApiClient: OkHttpJsonApiClient,
    private val sessionManager: SessionManager,
    private val userName: String?,
    private val duration: String?,
    private val category: String?,
    private val limit: Int,
    private val offset: Int,
) : PageKeyedDataSource<Int, LeaderboardList>() {
    val progressLiveStatus: MutableLiveData<LeaderboardConstants.LoadingStatus> = MutableLiveData()
    private val compositeDisposable = CompositeDisposable()

    override fun loadInitial(
        params: LoadInitialParams<Int>,
        callback: LoadInitialCallback<Int, LeaderboardList?>,
    ) {
        compositeDisposable.add(
            okHttpJsonApiClient
                .getLeaderboard(
                    userName ?: sessionManager.currentAccount?.name,
                    duration,
                    category,
                    limit.toString(),
                    offset.toString(),
                ).doOnSubscribe { disposable: Disposable? ->
                    compositeDisposable.add(disposable!!)
                    progressLiveStatus.postValue(LOADING)
                }.subscribe({ response: LeaderboardResponse? ->
                    if (response != null && response.status == HttpURLConnection.HTTP_OK) {
                        progressLiveStatus.postValue(LOADED)
                        callback.onResult(response.leaderboardList!!, null, response.limit)
                    }
                }, { t: Throwable? ->
                    Timber.e(t, "Fetching leaderboard statistics failed")
                    progressLiveStatus.postValue(LOADING)
                }),
        )
    }

    override fun loadBefore(
        params: LoadParams<Int>,
        callback: LoadCallback<Int, LeaderboardList?>,
    ) = Unit

    override fun loadAfter(
        params: LoadParams<Int>,
        callback: LoadCallback<Int, LeaderboardList?>,
    ) {
        compositeDisposable.add(
            okHttpJsonApiClient
                .getLeaderboard(
                    userName ?: sessionManager.currentAccount?.name,
                    duration,
                    category,
                    limit.toString(),
                    params.key.toString(),
                ).doOnSubscribe { disposable: Disposable? ->
                    compositeDisposable.add(disposable!!)
                    progressLiveStatus.postValue(LOADING)
                }.subscribe({ response: LeaderboardResponse? ->
                    if (response != null && response.status == HttpURLConnection.HTTP_OK) {
                        progressLiveStatus.postValue(LOADED)
                        callback.onResult(response.leaderboardList!!, params.key + limit)
                    }
                }, { t: Throwable? ->
                    Timber.e(t, "Fetching leaderboard statistics failed")
                    progressLiveStatus.postValue(LOADING)
                }),
        )
    }
}
