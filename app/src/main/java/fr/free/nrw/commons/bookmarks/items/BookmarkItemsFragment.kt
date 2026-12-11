package fr.free.nrw.commons.bookmarks.items

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import dagger.android.support.DaggerFragment
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentBookmarksItemsBinding
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

/**
 * Tab fragment to show list of bookmarked Wikidata Items
 */
class BookmarkItemsFragment : DaggerFragment() {
    private val compositeDisposable = CompositeDisposable()

    private var binding: FragmentBookmarksItemsBinding? = null

    @JvmField
    @Inject
    var controller: BookmarkItemsController? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentBookmarksItemsBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        initList(requireContext())
    }

    override fun onResume() {
        super.onResume()
        initList(requireContext())
    }

    /**
     * Get list of DepictedItem and sets to the adapter
     * @param context context
     */
    private fun initList(context: Context) {
        compositeDisposable.add(
            controller!!
                .loadFavoritesItems()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ depictItems ->
                    binding!!.recyclerView.apply {
                        layoutManager = androidx.recyclerview.widget.LinearLayoutManager(context)
                        adapter = BookmarkItemsAdapter(depictItems, context)
                    }
                    binding!!.loadingImagesProgressBar.visibility = View.GONE
                    if (depictItems.isEmpty()) {
                        binding!!.statusMessage.setText(R.string.bookmark_empty)
                        binding!!.statusMessage.visibility = View.VISIBLE
                    } else {
                        binding!!.statusMessage.visibility = View.GONE
                    }
                }, Timber::e),
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        compositeDisposable.clear()
        binding = null
    }
}
