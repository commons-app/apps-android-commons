package fr.free.nrw.commons.upload

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.paging.PagedList
import androidx.recyclerview.widget.LinearLayoutManager
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.Contribution.Companion.STATE_FAILED
import fr.free.nrw.commons.databinding.FragmentFailedUploadsBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import fr.free.nrw.commons.media.MediaClient
import fr.free.nrw.commons.profile.ProfileActivity
import fr.free.nrw.commons.utils.DialogUtil
import fr.free.nrw.commons.utils.NetworkUtils
import fr.free.nrw.commons.utils.ViewUtil
import org.apache.commons.lang3.StringUtils
import java.util.Locale
import javax.inject.Inject

/**
 * Fragment for displaying a list of failed uploads in Upload Progress Activity. This fragment provides
 * functionality for the user to retry or cancel failed uploads.
 */
class FailedUploadsFragment :
    CommonsDaggerSupportFragment(),
    PendingUploadsContract.View,
    FailedUploadsAdapter.Callback {
    @Inject
    lateinit var pendingUploadsPresenter: PendingUploadsPresenter

    @Inject
    lateinit var mediaClient: MediaClient

    @Inject
    lateinit var sessionManager: SessionManager

    private var userName: String? = null

    lateinit var binding: FragmentFailedUploadsBinding

    private lateinit var adapter: FailedUploadsAdapter

    private lateinit var uploadProgressActivity: UploadProgressActivity

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (context is UploadProgressActivity) {
            uploadProgressActivity = context
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Now that we are allowing this fragment to be started for
        // any userName- we expect it to be passed as an argument
        if (arguments != null) {
            userName = requireArguments().getString(ProfileActivity.KEY_USERNAME)
        }

        if (StringUtils.isEmpty(userName)) {
            userName = sessionManager.userName
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentFailedUploadsBinding.inflate(layoutInflater)
        pendingUploadsPresenter.onAttachView(this)
        initAdapter()
        return binding.root
    }

    fun initAdapter() {
        adapter = FailedUploadsAdapter(this)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        initRecyclerView()
    }

    /**
     * Initializes the recycler view.
     */
    fun initRecyclerView() {
        binding.failedUploadsRecyclerView.setLayoutManager(LinearLayoutManager(this.context))
        binding.failedUploadsRecyclerView.adapter = adapter
        pendingUploadsPresenter.getFailedContributions()
        pendingUploadsPresenter.failedContributionList.observe(
            viewLifecycleOwner,
        ) { list: PagedList<Contribution> ->
            adapter.submitList(list)
            if (list.size == 0) {
                uploadProgressActivity.setErrorIconsVisibility(false)
                binding.nofailedTextView.visibility = View.VISIBLE
                binding.failedUplaodsLl.visibility = View.GONE
            } else {
                uploadProgressActivity.setErrorIconsVisibility(true)
                binding.nofailedTextView.visibility = View.GONE
                binding.failedUplaodsLl.visibility = View.VISIBLE
                // No setAdapter here: the adapter is set once above. Setting it again on every
                // list update (any progress write of another upload) rebinds all rows and
                // reloads every thumbnail, which made them flicker.
            }
        }
    }

    /**
     * Restarts all the failed uploads.
     */
    fun restartUploads() {
        if (!canRetryUploads(context)) return
        ViewUtil.showShortToast(context, R.string.retrying_failed_uploads)
        val appContext = requireContext().applicationContext
        pendingUploadsPresenter.restartUploadsWithState(STATE_FAILED, appContext) {
            ViewUtil.showShortToast(appContext, R.string.retry_could_not_connect)
        }
    }

    /**
     * Restarts a specific upload.
     */
    override fun restartUpload(contribution: Contribution?) {
        contribution?.let {
            if (!canRetryUploads(context)) return
            ViewUtil.showShortToast(context, R.string.retrying_upload)
            val appContext = requireContext().applicationContext
            pendingUploadsPresenter.restartUpload(it, appContext) {
                ViewUtil.showShortToast(appContext, R.string.retry_could_not_connect)
            }
        }
    }

    /**
     * Deletes a specific upload after getting a confirmation from the user using Dialog.
     */
    override fun deleteUpload(contribution: Contribution?) {
        DialogUtil.showAlertDialog(
            requireActivity(),
            String.format(
                Locale.getDefault(),
                requireActivity().getString(R.string.cancelling_upload),
            ),
            String.format(
                Locale.getDefault(),
                requireActivity().getString(R.string.cancel_upload_dialog),
            ),
            String.format(Locale.getDefault(), requireActivity().getString(R.string.yes)),
            String.format(Locale.getDefault(), requireActivity().getString(R.string.no)),
            {
                ViewUtil.showShortToast(context, R.string.cancelling_upload)
                pendingUploadsPresenter.deleteUpload(
                    contribution,
                    requireContext().applicationContext,
                )
            },
            {},
        )
    }

    /**
     * Deletes all the uploads after getting a confirmation from the user using Dialog.
     */
    fun deleteUploads() {
        DialogUtil.showAlertDialog(
            requireActivity(),
            String.format(
                Locale.getDefault(),
                requireActivity().getString(R.string.cancelling_all_the_uploads),
            ),
            String.format(
                Locale.getDefault(),
                requireActivity().getString(R.string.are_you_sure_that_you_want_cancel_all_the_uploads),
            ),
            String.format(Locale.getDefault(), requireActivity().getString(R.string.yes)),
            String.format(Locale.getDefault(), requireActivity().getString(R.string.no)),
            {
                ViewUtil.showShortToast(context, R.string.cancelling_upload)
                uploadProgressActivity.hidePendingIcons()
                pendingUploadsPresenter.deleteUploads(listOf(STATE_FAILED))
            },
            {},
        )
    }
}

/**
 * A retry first asks Commons if the file is already there, so without a network it cannot start.
 * The user is told so at once, instead of seeing "Retrying" and nothing happening.
 */
private fun canRetryUploads(context: Context?): Boolean {
    if (NetworkUtils.isInternetConnectionEstablished(context)) return true
    ViewUtil.showShortToast(context, R.string.retry_could_not_connect)
    return false
}
