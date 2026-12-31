package fr.free.nrw.commons.explore.paging

import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Observer
import androidx.paging.PagedListAdapter
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import fr.free.nrw.commons.databinding.FragmentSearchPaginatedBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment

abstract class BasePagingFragment<T> private constructor(
    private val pagingView: PagingView<T>,
) : CommonsDaggerSupportFragment(),
    PagingContract.View<T> by pagingView {
    /** Retains the no-argument constructor used by paging fragments and Android recreation. */
    constructor() : this(PagingView())

    abstract val pagedListAdapter: PagedListAdapter<T, *>
    abstract val injectedPresenter: PagingContract.Presenter<T>
    abstract val errorTextId: Int
    private val loadingAdapter by lazy { FooterAdapter { listPresenter.retryFailedRequest() } }
    private val concatAdapter by lazy { ConcatAdapter(pagedListAdapter, loadingAdapter) }
    private val presenterHolder: PagingPresenterHolder by viewModels()

    /**
     * The presenter of this list. After a dark/light mode switch, this is still the presenter
     * from before, with the pictures it already loaded, not a new empty one.
     */
    @Suppress("UNCHECKED_CAST") // The holder belongs to this fragment, so it only has its own presenter
    internal val listPresenter: PagingContract.Presenter<T>
        get() =
            (presenterHolder.presenter ?: injectedPresenter.also { presenterHolder.presenter = it })
                as PagingContract.Presenter<T>

    protected lateinit var binding: FragmentSearchPaginatedBinding

    init {
        pagingView.bind(this) { binding }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        binding = FragmentSearchPaginatedBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        binding.paginatedSearchResultsList.apply {
            layoutManager = GridLayoutManager(context, if (isPortrait) 1 else 2)
            adapter = concatAdapter
        }
        listPresenter.listFooterData.observe(
            viewLifecycleOwner,
            Observer(loadingAdapter::submitList),
        )
        // Connect the presenter here, not in onAttach(). It shows its results in this fragment's
        // views, and those don't exist yet in onAttach()
        listPresenter.onAttachView(this)
    }

    /**
     * Called on configuration change, update the spanCount according to the orientation state.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Only change the number of columns. A new layout manager would start again at the top
        (binding.paginatedSearchResultsList.layoutManager as? GridLayoutManager)?.spanCount =
            if (isPortrait) 1 else 2
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Disconnect when the views are destroyed, so the presenter never updates views that are gone
        listPresenter.onDetachView()
    }

    fun onQueryUpdated(query: String) {
        listPresenter.onQueryUpdated(query)
    }

    abstract fun getEmptyText(query: String): String
}

private val Fragment.isPortrait get() = orientation == Configuration.ORIENTATION_PORTRAIT

private val Fragment.orientation get() = activity!!.resources.configuration.orientation
