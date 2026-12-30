package fr.free.nrw.commons.contributions

import androidx.paging.PagedList.BoundaryCallback
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.di.CommonsApplicationModule.Companion.IO_THREAD
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.media.MediaCollectionClient
import io.reactivex.Scheduler
import io.reactivex.Single
import io.reactivex.disposables.CompositeDisposable
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Named

/**
 * Class that extends PagedList.BoundaryCallback for contributions list It defines the action that
 * is triggered for various boundary conditions in the list
 */
class ContributionBoundaryCallback
    @Inject
    constructor(
        private val repository: ContributionsRepository,
        private val sessionManager: SessionManager,
        private val mediaCollectionClient: MediaCollectionClient,
        @param:Named(IO_THREAD) private val ioThreadScheduler: Scheduler,
        @param:Named("default_preferences") private val defaultKvStore: JsonKvStore,
    ) : BoundaryCallback<Contribution>() {
        private val compositeDisposable: CompositeDisposable = CompositeDisposable()
        var userName: String? = null
        private val loadingOlder = AtomicBoolean(false)
        private val olderLoadFailed = AtomicBoolean(false)
        private val checkingForNew = AtomicBoolean(false)

        /**
         * It is triggered when the list has no items User's Contributions are then fetched from the
         * network
         */
        override fun onZeroItemsLoaded() {
            // nothing is saved yet, so older pages continue after this first one
            refreshList(savePosition = true)
        }

        /**
         * It is triggered when the user scrolls to the top of the list
         * */
        override fun onItemAtFrontLoaded(itemAtFront: Contribution) = Unit

        /**
         * It is triggered when the user scrolls to the end of the list. User's Contributions are then
         * fetched from the network
         */
        override fun onItemAtEndLoaded(itemAtEnd: Contribution) = loadOlder()

        /**
         * Loads older contributions again if the last try failed. Paging asks only once when the end
         * of the list is reached, so after one failed request nothing older would ever load (#5926)
         */
        fun retryLoadingOlder() {
            if (olderLoadFailed.compareAndSet(true, false)) loadOlder()
        }

        private fun loadOlder() {
            val userName = userName ?: return
            // Paging can call this again while a page is still loading
            if (!loadingOlder.compareAndSet(false, true)) return
            // continue after the last saved page, also after the app was restarted (#5926)
            // saved as the API returned it, empty once every page is saved
            defaultKvStore.getJson<Map<String, String>>(CONTINUATION_KEY + userName)?.let {
                mediaCollectionClient.restoreUserNameContinuation(userName, it.ifEmpty { null })
            }
            fetchContributions(savePosition = true, onFailure = { olderLoadFailed.set(true) }) {
                loadingOlder.set(false)
            }
        }

        /**
         * Fetch list from network and save it to local DB.
         *
         * @param onRefreshFinish callback to invoke when operations finishes
         * with either error or success.
         */
        fun refreshList(
            savePosition: Boolean = false,
            onRefreshFinish: () -> Unit = {},
        ) {
            if (sessionManager.userName != null) {
                mediaCollectionClient.resetUserNameContinuation(sessionManager.userName!!)
            }
            fetchContributions(savePosition, onRefreshFinish = onRefreshFinish)
        }

        /**
         * Checks in the background whether Commons has a newer upload than what is stored locally,
         * and refreshes only when the latest remote page ID is not already saved locally.
         *
         * @param onNewContributionsLoaded invoked when new contributions were fetched and saved.
         */
        fun checkForNewContributions(onNewContributionsLoaded: () -> Unit = {}) {
            val currentUser = userName
            if (sessionManager.userName == null ||
                currentUser.isNullOrEmpty() ||
                !checkingForNew.compareAndSet(false, true)
            ) {
                return
            }
            compositeDisposable.add(
                repository
                    .hasContributionsWithStates(
                        listOf(Contribution.STATE_COMPLETED, Contribution.STATE_DELETED),
                    ).flatMap { hasLocal ->
                        val hasSavedPosition =
                            defaultKvStore.getJson<Map<String, String>>(CONTINUATION_KEY + currentUser) != null
                        if (!hasLocal && !hasSavedPosition) {
                            Single.just(RefreshAction.SKIP)
                        } else {
                            mediaCollectionClient
                                .getLatestMediaPageIdForUser(currentUser)
                                .flatMap { latestPageId ->
                                    repository
                                        .hasContribution(latestPageId, Contribution.STATE_COMPLETED)
                                        .map { alreadySaved ->
                                            when {
                                                alreadySaved -> RefreshAction.SKIP
                                                hasLocal -> RefreshAction.REFRESH_KEEP_POSITION
                                                else -> RefreshAction.REFRESH_SAVE_POSITION
                                            }
                                        }.toMaybe()
                                }.switchIfEmpty(Single.just(RefreshAction.SKIP))
                        }
                    }.subscribeOn(ioThreadScheduler)
                    .subscribe({ action ->
                        if (action == RefreshAction.SKIP) {
                            checkingForNew.set(false)
                        } else {
                            var refreshFailed = false
                            mediaCollectionClient.resetUserNameContinuation(currentUser)
                            fetchContributions(
                                savePosition = action == RefreshAction.REFRESH_SAVE_POSITION,
                                onFailure = { refreshFailed = true },
                                onRefreshFinish = {
                                    checkingForNew.set(false)
                                    if (!refreshFailed) {
                                        onNewContributionsLoaded()
                                    }
                                },
                            )
                        }
                    }, { error ->
                        checkingForNew.set(false)
                        Timber.e(error, "Failed to check for new contributions")
                    }),
            )
        }

        /**
         * Fetches contributions using the MediaWiki API
         *
         *   @param onFailure callback to invoke when the contributions could not be fetched
         *   @param onRefreshFinish callback to invoke when operations finishes
         *   with either error or success.
         */
        private fun fetchContributions(
            savePosition: Boolean,
            onFailure: () -> Unit = {},
            onRefreshFinish: () -> Unit = {},
        ) {
            if (sessionManager.userName != null) {
                userName
                    ?.let { userName ->
                        mediaCollectionClient
                            .getMediaListForUser(userName)
                            .map { mediaList ->
                                val next = mediaCollectionClient.userNameContinuation(userName)
                                mediaList.map { media ->
                                    Contribution(media = media, state = Contribution.STATE_COMPLETED)
                                } to next
                            }.subscribeOn(ioThreadScheduler)
                            .subscribe({ (list, next) ->
                                saveContributionsToDB(
                                    list,
                                    onSuccess = {
                                        // only after the page is saved, so a crash can't skip a page
                                        if (savePosition) {
                                            defaultKvStore.putJson(CONTINUATION_KEY + userName, next ?: emptyMap())
                                        }
                                        onRefreshFinish()
                                    },
                                    onError = {
                                        onFailure()
                                        onRefreshFinish()
                                    },
                                )
                            }, { error ->
                                onFailure()
                                onRefreshFinish()
                                Timber.e(
                                    "Failed to fetch contributions: %s",
                                    error.message,
                                )
                            })
                    }?.let {
                        compositeDisposable.add(
                            it,
                        )
                    }
            } else {
                compositeDisposable.clear()
                onRefreshFinish()
            }
        }

        /**
         * Saves the contributions the the local DB
         *
         * @param onRefreshFinish callback to invoke when successfully saved to DB.
         */
        private fun saveContributionsToDB(
            contributions: List<Contribution>,
            onSuccess: () -> Unit,
            onError: () -> Unit,
        ) {
            compositeDisposable.add(
                repository
                    .save(contributions)
                    .subscribeOn(ioThreadScheduler)
                    .subscribe(
                        {
                            onSuccess()
                            repository["last_fetch_timestamp"] = System.currentTimeMillis()
                        },
                        { error ->
                            onError()
                            Timber.e(error, "Failed to save contributions")
                        },
                    ),
            )
        }

        /**
         * Clean up
         */
        fun dispose() {
            compositeDisposable.dispose()
        }

        private enum class RefreshAction {
            SKIP,
            REFRESH_KEEP_POSITION,
            REFRESH_SAVE_POSITION,
        }

        private companion object {
            const val CONTINUATION_KEY = "contributions_continuation_"
        }
    }
