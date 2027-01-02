package fr.free.nrw.commons.profile.leaderboard

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.Toast
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.databinding.FragmentLeaderboardBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import fr.free.nrw.commons.profile.ProfileActivity
import fr.free.nrw.commons.profile.leaderboard.LeaderboardConstants.LoadingStatus.LOADED
import fr.free.nrw.commons.profile.leaderboard.LeaderboardConstants.LoadingStatus.LOADING
import fr.free.nrw.commons.profile.leaderboard.LeaderboardConstants.PAGE_SIZE
import fr.free.nrw.commons.profile.leaderboard.LeaderboardConstants.START_OFFSET
import fr.free.nrw.commons.utils.ConfigUtils.isBetaFlavour
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.net.HttpURLConnection
import javax.inject.Inject

/**
 * This class extends the CommonsDaggerSupportFragment and creates leaderboard fragment
 */
class LeaderboardFragment : CommonsDaggerSupportFragment() {
    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var okHttpJsonApiClient: OkHttpJsonApiClient

    @Inject
    lateinit var viewModelFactory: ViewModelFactory

    private var viewModel: LeaderboardListViewModel? = null
    private var duration: String? = null
    private var category: String? = null
    private val limit: Int = PAGE_SIZE
    private val offset: Int = START_OFFSET
    private var userRank = 0
    private var scrollToRank = false
    private var userName: String? = null
    private var binding: FragmentLeaderboardBinding? = null
    private var viewController: LeaderboardViewController? = null

    companion object {
        private const val SCROLL_TO_TOP_THRESHOLD = 20
        private const val SMART_SCROLL_JUMP_THRESHOLD = 100
        private const val SCROLL_OFFSET = 0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { userName = it.getString(ProfileActivity.KEY_USERNAME) }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentLeaderboardBinding.inflate(inflater, container, false)
        viewController = LeaderboardViewController(binding!!)

        viewController?.hideLayouts()

        // Leaderboard currently unimplemented in Beta flavor. Skip all API calls and disable menu
        if (isBetaFlavour) {
            binding!!.progressBar.visibility = View.GONE
            binding!!.scroll.visibility = View.GONE
            return binding!!.root
        }

        binding!!.progressBar.visibility = View.VISIBLE
        viewController?.setSpinners()

        /*
         * This array is for the duration filter, we have three filters weekly, yearly and all-time
         * each filter have a key and value pair, the value represents the param of the API
         */
        val durationValues =
            requireContext()
                .resources
                .getStringArray(R.array.leaderboard_duration_values)
        duration = durationValues[0]

        /*
         * This array is for the category filter, we have three filters upload, used and nearby
         * each filter have a key and value pair, the value represents the param of the API
         */
        val categoryValues =
            requireContext()
                .resources
                .getStringArray(R.array.leaderboard_category_values)
        category = categoryValues[0]

        setLeaderboard(duration, category, limit, offset)

        with(binding!!) {
            durationSpinner.onItemSelectedListener =
                SelectionListener {
                    duration = durationValues[durationSpinner.selectedItemPosition].also { refreshLeaderboard() }
                }
            categorySpinner.onItemSelectedListener =
                SelectionListener {
                    category = categoryValues[categorySpinner.selectedItemPosition].also { refreshLeaderboard() }
                }

            scroll.setOnClickListener {
                val lm = leaderboardList.layoutManager as? LinearLayoutManager
                val firstVisible = lm?.findFirstVisibleItemPosition() ?: 0

                val shouldShowGoToTop =
                    firstVisible > SCROLL_TO_TOP_THRESHOLD && (userRank == 0 || firstVisible > userRank)

                if (shouldShowGoToTop) {
                    smartScrollTo(0)
                } else {
                    scrollToUserRank()
                }
            }

            leaderboardList.addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(
                        rv: RecyclerView,
                        dx: Int,
                        dy: Int,
                    ) = viewController?.updateScrollButtonState(
                        userRank,
                        SCROLL_TO_TOP_THRESHOLD,
                    ) ?: Unit
                },
            )

            return root
        }
    }

    override fun setMenuVisibility(visible: Boolean) {
        super.setMenuVisibility(visible)

        // Whenever this fragment is revealed in a menu,
        // notify Beta users the page data is unavailable
        if (isBetaFlavour && visible) {
            val ctx: Context? =
                if (context != null) {
                    context
                } else if (view != null && requireView().context != null) {
                    requireView().context
                } else {
                    null
                }

            ctx?.let {
                Toast.makeText(it, R.string.leaderboard_unavailable_beta, Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * Refreshes the leaderboard list
     */
    private fun refreshLeaderboard() {
        scrollToRank = false
        viewModel?.let {
            it.refresh(duration, category, limit, offset)
            setLeaderboard(duration, category, limit, offset)
        }
    }

    /**
     * Performs Auto Scroll to the User's Rank
     * We use userRank+1 to load one extra user and prevent overlapping of my rank button
     * If you are viewing the leaderboard below userRank, it scrolls to the user rank at the top
     */
    private fun smartScrollTo(targetPosition: Int) {
        val binding = binding ?: return
        val layoutManager = binding.leaderboardList.layoutManager as? LinearLayoutManager ?: return
        val currentPosition = layoutManager.findFirstVisibleItemPosition()

        if (Math.abs(currentPosition - targetPosition) > SMART_SCROLL_JUMP_THRESHOLD) {
            // jump instantly close to the target to skip processing thousands of layouts
            val offsetPosition =
                if (targetPosition > currentPosition) {
                    targetPosition - SCROLL_TO_TOP_THRESHOLD
                } else {
                    targetPosition + SCROLL_TO_TOP_THRESHOLD
                }
            layoutManager.scrollToPositionWithOffset(offsetPosition, SCROLL_OFFSET)

            binding.leaderboardList.post {
                binding.leaderboardList.smoothScrollToPosition(targetPosition)
                viewController?.updateScrollButtonState(userRank, SCROLL_TO_TOP_THRESHOLD)
            }
        } else {
            binding.leaderboardList.smoothScrollToPosition(targetPosition)
        }
    }

    private fun scrollToUserRank() {
        if (userRank == 0) {
            context?.let { ctx ->
                val message =
                    if (!userName.isNullOrBlank() && userName != sessionManager.userName) {
                        ctx.getString(R.string.no_achievements_yet, userName)
                    } else {
                        ctx.getString(R.string.you_have_no_achievements_yet)
                    }
                Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
            }
        } else {
            if (binding == null) {
                return
            }
            val itemCount = binding?.leaderboardList?.adapter?.itemCount ?: 0
            val targetPos = userRank + 1
            if (itemCount > targetPos) {
                smartScrollTo(targetPos)
            } else {
                viewModel?.let {
                    it.refresh(duration, category, targetPos, 0)
                    setLeaderboard(duration, category, targetPos, 0)
                    scrollToRank = true
                }
            }
        }
    }

    /**
     * To call the API to get results
     * and set up the leaderboard adapter and view model observation
     */
    private fun setLeaderboard(
        duration: String?,
        category: String?,
        limit: Int,
        offset: Int,
    ) {
        if (checkAccount()) {
            val userName = userName ?: return
            compositeDisposable.add(
                okHttpJsonApiClient
                    .getLeaderboard(
                        userName,
                        duration,
                        category,
                        null,
                        null,
                    ).subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(
                        { response: LeaderboardResponse? ->
                            if (response != null && response.status == HttpURLConnection.HTTP_OK) {
                                userRank = response.rank!!
                                viewModel =
                                    ViewModelProvider(this, viewModelFactory).get(
                                        LeaderboardListViewModel::class.java,
                                    )
                                viewModel!!.setUserName(userName)
                                viewModel!!.setParams(duration, category, limit, offset)
                                val leaderboardListAdapter = LeaderboardListAdapter()
                                val userDetailAdapter = UserDetailAdapter(response)
                                val concatAdapter = ConcatAdapter(userDetailAdapter, leaderboardListAdapter)
                                val linearLayoutManager = LinearLayoutManager(context)
                                binding!!.leaderboardList.layoutManager = linearLayoutManager
                                binding!!.leaderboardList.adapter = concatAdapter
                                viewModel!!.listLiveData.observe(viewLifecycleOwner, leaderboardListAdapter::submitList)

                                viewModel!!.progressLoadStatus.observe(viewLifecycleOwner) { status ->
                                    when (status) {
                                        LOADING -> {
                                            viewController?.showProgressBar()
                                        }
                                        LOADED -> {
                                            viewController?.hideProgressBar()
                                            if (scrollToRank) {
                                                scrollToRank = false
                                                smartScrollTo(userRank + 1)
                                            } else {
                                                viewController?.updateScrollButtonState(
                                                    userRank,
                                                    SCROLL_TO_TOP_THRESHOLD,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        { t: Throwable? ->
                            Timber.e(t, "Fetching leaderboard statistics failed")
                            onError()
                        },
                    ),
            )
        }
    }

    /**
     * check to ensure that user is logged in
     */
    private fun checkAccount(): Boolean =
        when {
            !userName.isNullOrBlank() && userName != sessionManager.userName -> true
            sessionManager.currentAccount != null -> true
            else -> {
                Timber.d("Current account is null")
                showLongToast(requireActivity(), resources.getString(R.string.user_not_logged_in))
                sessionManager.forceLogin(requireActivity())
                false
            }
        }

    /**
     * Shows a generic error toast when error occurs while loading leaderboard
     */
    private fun onError() {
        showLongToast(requireActivity(), resources.getString(R.string.error_occurred))
        binding?.let { it.progressBar.visibility = View.GONE }
    }

    override fun onDestroy() {
        super.onDestroy()
        compositeDisposable.clear()
        viewController = null
        binding = null
    }
}

private class SelectionListener(
    private val handler: () -> Unit,
) : AdapterView.OnItemSelectedListener {
    override fun onItemSelected(
        adapterView: AdapterView<*>?,
        view: View?,
        i: Int,
        l: Long,
    ) = handler()

    override fun onNothingSelected(p0: AdapterView<*>?) = Unit
}
